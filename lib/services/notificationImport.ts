import { db } from "@/lib/db";
import { accounts } from "@/lib/db/schema/account";
import { categories } from "@/lib/db/schema/categories";
import {
  notificationEvents,
  notificationTokens,
  type NotificationEventStatus,
} from "@/lib/db/schema/notifications";
import { transactions } from "@/lib/db/schema/transactions";
import { getLinkByUserId } from "@/lib/services/telegram";
import { applyPendingReceipt } from "@/lib/services/receiptImport";
import { createTransaction } from "@/lib/services/transactions";
import { callTelegram } from "@/lib/telegram/api";
import { generateObject } from "ai";
import { and, desc, eq, gte, lte, or, sql } from "drizzle-orm";
import { createHash, randomBytes } from "crypto";
import { revalidatePath } from "next/cache";
import z from "zod";

export const NOTIFICATION_PARSER_MODEL = "anthropic/claude-sonnet-4.5";

/** MacroDroid can fire more than once for the same notification. */
const REPEAT_WINDOW_MS = 10 * 60 * 1000;
/** An existing transaction this close in time is treated as the same one. */
const DUPLICATE_WINDOW_MS = 24 * 60 * 60 * 1000;
/** Statements post a few days after the purchase notification. */
const RECONCILE_WINDOW_DAYS = 4;

const MAX_FIELD_LENGTH = 2000;

// ---------------------------------------------------------------------------
// Tokens
// ---------------------------------------------------------------------------

const TOKEN_PREFIX = "fin_";

function hashToken(token: string) {
  return createHash("sha256").update(token).digest("hex");
}

/** Creates (or replaces) the user's token. The plain token is returned once. */
export async function createNotificationToken(userId: string) {
  const token = TOKEN_PREFIX + randomBytes(24).toString("base64url");
  const tokenPrefix = token.slice(0, 10);
  await db.delete(notificationTokens).where(eq(notificationTokens.userId, userId));
  const [row] = await db
    .insert(notificationTokens)
    .values({ userId, tokenHash: hashToken(token), tokenPrefix })
    .returning();
  return { token, tokenPrefix, createdAt: row.createdAt };
}

export async function getNotificationToken(userId: string) {
  const [row] = await db
    .select({
      tokenPrefix: notificationTokens.tokenPrefix,
      createdAt: notificationTokens.createdAt,
      lastUsedAt: notificationTokens.lastUsedAt,
    })
    .from(notificationTokens)
    .where(eq(notificationTokens.userId, userId));
  return row ?? null;
}

export async function revokeNotificationToken(userId: string) {
  const deleted = await db
    .delete(notificationTokens)
    .where(eq(notificationTokens.userId, userId))
    .returning();
  return deleted.length > 0;
}

/** Returns the token's user id, or null. Also records when it was last used. */
export async function authenticateNotificationToken(
  token: string | null | undefined,
): Promise<string | null> {
  if (!token || !token.startsWith(TOKEN_PREFIX) || token.length > 128) {
    return null;
  }
  const [row] = await db
    .update(notificationTokens)
    .set({ lastUsedAt: new Date() })
    .where(eq(notificationTokens.tokenHash, hashToken(token)))
    .returning({ userId: notificationTokens.userId });
  return row?.userId ?? null;
}

// ---------------------------------------------------------------------------
// Ingest
// ---------------------------------------------------------------------------

export type NotificationPayload = {
  /** App name or package, e.g. "BBVA México" or "com.bancomer.mbanking". */
  app?: string | null;
  title?: string | null;
  text: string;
  /** Optional account name to book against, overriding the model's choice. */
  account?: string | null;
};

export type NotificationIngestResult = {
  status: NotificationEventStatus | "repeat";
  reason?: string;
  transactionId?: string;
};

function clean(value: string | null | undefined) {
  const trimmed = (value ?? "").replace(/\s+/g, " ").trim();
  return trimmed.slice(0, MAX_FIELD_LENGTH);
}

// A notification without anything that looks like money can't be a
// transaction, so it never reaches the model (and is never stored).
const MONEY_PATTERN = /\$\s?\d|\d[\d,]*\.\d{2}\b|\bMXN\b|\bpesos?\b|\bmonto\b|\bimporte\b/i;

function looksLikeMoney(text: string) {
  return MONEY_PATTERN.test(text);
}

const createPrompt = (
  notification: { app: string; title: string; text: string },
  accountNames: string[],
  forcedAccount: string | null,
) => `You read a push notification from a Mexican bank or card app and decide whether it reports a money movement that should be recorded in a personal finance app.

RULES:
- isTransaction is true only for completed purchases, charges, withdrawals, transfers sent or received, deposits, refunds and similar movements.
- isTransaction is false for: promotions, OTP / verification codes, NIP or password messages, login alerts, balance-only messages, payment reminders, declined or rejected transactions ("rechazada", "declinada", "no autorizada"), pending authorizations that say they were not charged, and payments to your own credit card ("pago a tu tarjeta", "pago recibido" on a credit card).
- type: "expense" for money leaving the account (purchase, charge, withdrawal, transfer sent). "income" for money arriving (deposit, transfer received, refund, cashback).
- amount: positive number in MXN as shown. If the amount is in another currency and no MXN amount is shown, still use the number shown and set needsVerification to true.
- description: short Spanish description, ideally the merchant or counterparty ("Oxxo", "Uber", "Transferencia de Juan Pérez"). No card numbers.
- accountName: ${
  forcedAccount
    ? `always "${forcedAccount}".`
    : "the user's account this movement belongs to. Use the app name, the bank name and any card ending (\"terminación 1234\") to choose. Null if you can't tell."
}
- categoryName: choose only a category whose type matches the transaction type. Null if unsure.
- needsVerification: true if anything is ambiguous (account, category, amount or whether it really happened).

USER ACCOUNTS: ${accountNames.length ? accountNames.join(", ") : "(none)"}

NOTIFICATION
App: ${notification.app || "(unknown)"}
Title: ${notification.title || "(none)"}
Text: ${notification.text}
`;

async function logEvent(
  userId: string,
  fingerprint: string,
  app: string,
  status: NotificationEventStatus,
  fields: Partial<typeof notificationEvents.$inferInsert> = {},
) {
  const [row] = await db
    .insert(notificationEvents)
    .values({ userId, fingerprint, app: app || null, status, ...fields })
    .returning({ id: notificationEvents.id });
  return row.id;
}

async function updateEvent(
  id: string,
  fields: Partial<typeof notificationEvents.$inferInsert>,
) {
  await db.update(notificationEvents).set(fields).where(eq(notificationEvents.id, id));
}

/**
 * Turns one phone notification into a transaction when it reports a money
 * movement. Never throws for parse/model failures: they're logged as "error".
 */
export async function ingestNotification(
  userId: string,
  payload: NotificationPayload,
): Promise<NotificationIngestResult> {
  const app = clean(payload.app);
  const title = clean(payload.title);
  const text = clean(payload.text);
  const fingerprint = createHash("sha256")
    .update(`${app}\u0000${title}\u0000${text}`)
    .digest("hex");

  // Same notification delivered again within a few minutes.
  const [recent] = await db
    .select({ id: notificationEvents.id })
    .from(notificationEvents)
    .where(
      and(
        eq(notificationEvents.userId, userId),
        eq(notificationEvents.fingerprint, fingerprint),
        gte(notificationEvents.receivedAt, new Date(Date.now() - REPEAT_WINDOW_MS)),
      ),
    )
    .limit(1);
  if (recent) return { status: "repeat" };

  if (!looksLikeMoney(`${title} ${text}`)) {
    await logEvent(userId, fingerprint, app, "ignored", {
      reason: "Sin monto",
    });
    return { status: "ignored", reason: "Sin monto" };
  }

  const eventId = await logEvent(userId, fingerprint, app, "processing");

  try {
    const [userAccounts, categoryRows] = await Promise.all([
      db
        .select({ id: accounts.id, name: accounts.name })
        .from(accounts)
        .where(eq(accounts.userId, userId)),
      db
        .select({ id: categories.id, name: categories.name, type: categories.type })
        .from(categories)
        .where(eq(categories.userId, userId)),
    ]);
    // A name saved with a stray space ("Comida ") never equals the clean
    // one the model answers with, so compare clean names on both sides.
    const userCategories = categoryRows.map((c) => ({
      ...c,
      name: clean(c.name),
    }));

    const forcedAccount = payload.account
      ? (userAccounts.find(
          (a) => a.name.toLowerCase() === clean(payload.account).toLowerCase(),
        ) ?? null)
      : null;

    const accountNames = userAccounts.map((a) => a.name);
    const categoryNames = [...new Set(userCategories.map((c) => c.name))];

    const { object: parsed } = await generateObject({
      model: NOTIFICATION_PARSER_MODEL,
      prompt: createPrompt(
        { app, title, text },
        accountNames,
        forcedAccount?.name ?? null,
      ),
      schema: z.object({
        isTransaction: z.boolean(),
        reason: z
          .string()
          .describe("Short Spanish reason, mainly when isTransaction is false"),
        type: z.enum(["expense", "income"]).nullable(),
        amount: z.number().nullable(),
        description: z.string().nullable(),
        accountName: (accountNames.length
          ? z.enum(accountNames as [string, ...string[]])
          : z.string()
        ).nullable(),
        // An unknown category becomes null, which sends the movement to review;
        // failing here would reject the whole notification.
        categoryName: z
          .preprocess(
            (value) => {
              if (typeof value !== "string") return value;
              const name = clean(value);
              return categoryNames.includes(name) ? name : null;
            },
            (categoryNames.length
              ? z.enum(categoryNames as [string, ...string[]])
              : z.string()
            ).nullable(),
          )
          .describe(
            "Expense categories for expenses, income categories for income",
          ),
        needsVerification: z.boolean(),
      }),
    });

    if (
      !parsed.isTransaction ||
      !parsed.type ||
      !parsed.amount ||
      parsed.amount <= 0
    ) {
      const reason = parsed.reason || "No es un movimiento";
      await updateEvent(eventId, { status: "ignored", reason });
      return { status: "ignored", reason };
    }

    const type = parsed.type;
    const amount = Math.abs(parsed.amount).toFixed(2);
    const account =
      forcedAccount ??
      userAccounts.find((a) => a.name === parsed.accountName) ??
      null;
    const category =
      userCategories.find(
        (c) => c.name === parsed.categoryName && c.type === type,
      ) ?? null;
    const needsVerification =
      parsed.needsVerification || !account || !category;

    // Already recorded (e.g. by hand in the chat, or a repeat with a
    // slightly different text)?
    const now = new Date();
    const [existing] = await db
      .select({ id: transactions.id })
      .from(transactions)
      .where(
        and(
          eq(transactions.userId, userId),
          eq(transactions.type, type),
          sql`abs(${transactions.amount}) = ${amount}::numeric`,
          gte(transactions.date, new Date(now.getTime() - DUPLICATE_WINDOW_MS)),
          lte(transactions.date, new Date(now.getTime() + DUPLICATE_WINDOW_MS)),
          account
            ? or(
                eq(transactions.sourceAccountId, account.id),
                eq(transactions.targetAccountId, account.id),
              )
            : undefined,
        ),
      )
      .limit(1);
    if (existing) {
      const reason = "Ya existía un movimiento igual";
      await updateEvent(eventId, {
        status: "duplicate",
        reason,
        transactionId: existing.id,
      });
      return { status: "duplicate", reason, transactionId: existing.id };
    }

    let description = clean(parsed.description) || title || app || "Movimiento";
    const transaction = await createTransaction({
      userId,
      description,
      amount,
      type,
      date: now,
      categoryId: category?.id ?? null,
      ...(type === "expense"
        ? { sourceAccountId: account?.id }
        : { targetAccountId: account?.id }),
      needsVerification,
    });

    // A Rappi/Amazon receipt that arrived before the notification renames
    // and re-categorizes the expense right away.
    let categoryName = category?.name ?? null;
    if (type === "expense") {
      const enrichment = await applyPendingReceipt(userId, {
        id: transaction.id,
        amount,
        date: now,
        haystack: `${app} ${title} ${text} ${description}`,
      }).catch((error) => {
        console.error("Could not apply a pending receipt:", error);
        return null;
      });
      if (enrichment) {
        description = enrichment.description;
        categoryName = enrichment.categoryName ?? categoryName;
      }
    }

    await updateEvent(eventId, {
      status: "created",
      reason: null,
      transactionId: transaction.id,
      title: title || null,
      text,
    });

    try {
      revalidatePath("/data");
      revalidatePath("/home");
    } catch {
      // Outside a request scope; harmless.
    }

    await notifyTelegram(userId, {
      type,
      amount,
      description,
      accountName: account?.name ?? null,
      categoryName,
      needsVerification,
    });

    return { status: "created", transactionId: transaction.id };
  } catch (error) {
    console.error("Notification ingest failed:", error);
    await updateEvent(eventId, {
      status: "error",
      reason: error instanceof Error ? error.message.slice(0, 200) : "Error",
    }).catch(() => {});
    return { status: "error", reason: "No se pudo procesar la notificación" };
  }
}

const mxn = new Intl.NumberFormat("es-MX", { style: "currency", currency: "MXN" });

/** Tells the user in Telegram (when linked) so a wrong import is noticed. */
async function notifyTelegram(
  userId: string,
  tx: {
    type: "expense" | "income";
    amount: string;
    description: string;
    accountName: string | null;
    categoryName: string | null;
    needsVerification: boolean;
  },
) {
  if (!process.env.TELEGRAM_BOT_TOKEN) return;
  try {
    const link = await getLinkByUserId(userId);
    if (!link) return;
    const details = [tx.accountName, tx.categoryName].filter(Boolean).join(" · ");
    const lines = [
      `🔔 Registré ${tx.type === "expense" ? "un gasto" : "un ingreso"} de ${mxn.format(Number(tx.amount))}: ${tx.description}${details ? ` (${details})` : ""}.`,
      tx.needsVerification
        ? "Quedó en Revisar para que confirmes la cuenta o categoría."
        : "Si algo está mal, dímelo aquí y lo corrijo.",
    ];
    await callTelegram("sendMessage", {
      chat_id: link.chatId,
      text: lines.join("\n"),
    });
  } catch (error) {
    console.error("Could not send Telegram notice:", error);
  }
}

export async function getRecentNotificationEvents(userId: string, limit = 20) {
  return db
    .select({
      id: notificationEvents.id,
      app: notificationEvents.app,
      status: notificationEvents.status,
      reason: notificationEvents.reason,
      receivedAt: notificationEvents.receivedAt,
      description: transactions.description,
      amount: transactions.amount,
      type: transactions.type,
    })
    .from(notificationEvents)
    .leftJoin(transactions, eq(transactions.id, notificationEvents.transactionId))
    .where(eq(notificationEvents.userId, userId))
    .orderBy(desc(notificationEvents.receivedAt))
    .limit(limit);
}

// ---------------------------------------------------------------------------
// Statement reconciliation
// ---------------------------------------------------------------------------

/**
 * Called by the statement importer for each parsed row. If a transaction that
 * came from a notification matches it (same account, type and amount, a few
 * days apart), that notification is claimed and the row should be skipped.
 *
 * Each notification can only absorb one statement row, except that the same
 * row (same date, amount, type and account) matches again, so re-importing
 * a statement stays idempotent.
 */
export async function claimNotificationMatch({
  userId,
  accountId,
  type,
  amount,
  date,
}: {
  userId: string;
  accountId: string;
  type: "expense" | "income";
  amount: number | string;
  date: Date;
}): Promise<string | null> {
  if (Number.isNaN(date.getTime())) return null;
  const amountStr = Math.abs(Number(amount)).toFixed(2);
  const key = `${date.toISOString().slice(0, 10)}|${amountStr}|${type}|${accountId}`;
  const from = new Date(date.getTime() - RECONCILE_WINDOW_DAYS * 86_400_000);
  const to = new Date(date.getTime() + RECONCILE_WINDOW_DAYS * 86_400_000);

  // The outer `reconciled_at IS NULL OR …` re-check makes the claim atomic:
  // under concurrent imports only one UPDATE wins each event.
  const result = await db.execute<{ transaction_id: string }>(sql`
    UPDATE ${notificationEvents}
    SET reconciled_at = now(), reconciled_key = ${key}
    WHERE id = (
      SELECT ne.id
      FROM ${notificationEvents} ne
      JOIN ${transactions} t ON t.id = ne.transaction_id
      WHERE ne.user_id = ${userId}
        AND ne.status = 'created'
        AND (ne.reconciled_at IS NULL OR ne.reconciled_key = ${key})
        AND t.type = ${type}
        AND abs(t.amount) = ${amountStr}::numeric
        AND (t.source_account_id = ${accountId} OR t.target_account_id = ${accountId})
        AND t.date BETWEEN ${from.toISOString()}::timestamptz AND ${to.toISOString()}::timestamptz
      ORDER BY (ne.reconciled_key = ${key}) DESC NULLS LAST,
               abs(extract(epoch FROM (t.date - ${date.toISOString()}::timestamptz)))
      LIMIT 1
    )
    AND (reconciled_at IS NULL OR reconciled_key = ${key})
    RETURNING transaction_id
  `);
  return result.rows[0]?.transaction_id ?? null;
}
