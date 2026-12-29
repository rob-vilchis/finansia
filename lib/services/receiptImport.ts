import { db } from "@/lib/db";
import { categories } from "@/lib/db/schema/categories";
import {
  purchaseReceipts,
  type ReceiptItem,
  type ReceiptSource,
  type ReceiptStatus,
} from "@/lib/db/schema/purchaseReceipts";
import { transactions } from "@/lib/db/schema/transactions";
import { getLinkByUserId } from "@/lib/services/telegram";
import { callTelegram } from "@/lib/telegram/api";
import { generateObject } from "ai";
import { and, desc, eq, sql } from "drizzle-orm";
import { revalidatePath } from "next/cache";
import z from "zod";

export const RECEIPT_PARSER_MODEL = "anthropic/claude-sonnet-4.5";

/** Plain-text bodies past this are cut before reaching the model. */
const MAX_TEXT_LENGTH = 15_000;

/** How far a bank charge can be from the receipt's time, per source. */
const MATCH_WINDOW: Record<ReceiptSource, { beforeMs: number; afterMs: number }> = {
  // The charge and the receipt arrive within minutes; the wide window covers
  // receipts without a charge time (we fall back to the email's date).
  rappi: { beforeMs: 12 * 3_600_000, afterMs: 12 * 3_600_000 },
  // Amazon charges when each package ships, often days after the order.
  amazon: { beforeMs: 1 * 86_400_000, afterMs: 10 * 86_400_000 },
};

/**
 * Words that identify the platform in a bank notification or description.
 * Kept lowercase; matched with ILIKE / includes.
 */
const SOURCE_KEYWORDS: Record<ReceiptSource, string[]> = {
  rappi: ["rappi"],
  amazon: ["amazon", "amzn"],
};

const SOURCE_LABEL: Record<ReceiptSource, string> = {
  rappi: "Rappi",
  amazon: "Amazon",
};

/**
 * The charge can differ a little from the receipt (e.g. a Rappi order
 * "entregado con cambios" was authorized for the original amount). An exact
 * amount always wins over a close one.
 */
const AMOUNT_TOLERANCE = 0.1;

const MONEY_PATTERN = /\$\s?\d|\d[\d,]*\.\d{2}\b|\bMXN\b/i;

export type ReceiptPayload = {
  /** Gmail message id, used to ignore the same email posted twice. */
  messageId: string;
  from?: string | null;
  subject?: string | null;
  /** When the email arrived (ISO 8601). */
  date?: string | null;
  /** Plain-text body. */
  text: string;
  /** Optional hint; otherwise detected from the sender. */
  source?: string | null;
};

export type ReceiptIngestResult = {
  status: ReceiptStatus | "repeat";
  reason?: string;
  receiptId?: string;
  transactionId?: string;
};

type Enrichment = {
  receiptId: string;
  transactionId: string;
  description: string;
  categoryId: string | null;
  categoryName: string | null;
};

function detectSource(payload: ReceiptPayload): ReceiptSource | null {
  const hint = (payload.source ?? "").toLowerCase();
  if (hint === "rappi" || hint === "amazon") return hint;
  const from = (payload.from ?? "").toLowerCase();
  if (from.includes("rappi")) return "rappi";
  if (from.includes("amazon")) return "amazon";
  return null;
}

function parseDate(value: string | null | undefined): Date | null {
  if (!value) return null;
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? null : date;
}

function buildDescription(source: ReceiptSource, shortDescription: string | null, merchant: string | null) {
  const name = (shortDescription || merchant || "").replace(/\s+/g, " ").trim().slice(0, 60);
  return name ? `${SOURCE_LABEL[source]} · ${name}` : SOURCE_LABEL[source];
}

const createPrompt = (
  source: ReceiptSource,
  email: { from: string; subject: string; date: string; text: string },
  categoryList: string,
) => `You read an order email from ${SOURCE_LABEL[source]} (Mexico) and extract what a personal finance app needs to rename and categorize the matching card charge.

RULES:
- isReceipt is true only for an email that confirms a purchase with an amount: a delivered or placed order, an order summary or an invoice. False for promotions, account or security notices, shipping or tracking updates without an amount, surveys and refunds.
- cancelled is true when the email says the order was cancelled.
- total: the final amount charged in MXN ("Total pagado", "Cargo neto", "Total del pedido"). Null if not shown.
- chargedAt: when the card was charged, as ISO 8601 with offset. If no charge time is shown, use the order or delivery time. Times in the email are Mexico City local time (UTC-06:00) unless they say otherwise. Null if no time at all.
- cardLast4: last 4 digits of the card if shown, else null.
- orderId: the order number if shown.
- merchant: the store, restaurant or seller ("Cruasan Bakery - Norte"). For Amazon, the seller if shown, else null.
- shortDescription: a short Spanish name for the purchase, at most 40 characters, used as the transaction name. For restaurants and stores, the store name without branch codes ("Cruasan Bakery", "7-Eleven"). For Amazon, the main product in a few words, plus "y N más" when there are other products ("Audífonos Sony y 2 más").
- items: the products bought, with quantity and unit price when shown. At most 20.
- categoryName: the user's expense category that best fits the store and the products. Null if none fits.
- Never put a delivery address, a person's name, a phone number or a card number in any field.

USER EXPENSE CATEGORIES:
${categoryList || "(none)"}

EMAIL
From: ${email.from || "(unknown)"}
Subject: ${email.subject || "(none)"}
Date: ${email.date || "(unknown)"}
Body:
${email.text}
`;

/**
 * Parses one order email, stores the useful bits and, when the matching bank
 * charge is already recorded, renames and re-categorizes it. Never throws for
 * parse/model failures: they're stored as "error".
 */
export async function ingestReceipt(
  userId: string,
  payload: ReceiptPayload,
): Promise<ReceiptIngestResult> {
  const messageId = payload.messageId.trim().slice(0, 191);
  const source = detectSource(payload);

  const [already] = await db
    .select({ id: purchaseReceipts.id, status: purchaseReceipts.status })
    .from(purchaseReceipts)
    .where(and(eq(purchaseReceipts.userId, userId), eq(purchaseReceipts.messageId, messageId)))
    .limit(1);
  if (already?.status === "error") {
    // The script retries emails that failed (it only labels successes).
    await db.delete(purchaseReceipts).where(eq(purchaseReceipts.id, already.id));
  } else if (already) {
    return { status: "repeat", receiptId: already.id };
  }

  const store = async (
    status: ReceiptStatus,
    fields: Partial<typeof purchaseReceipts.$inferInsert> = {},
  ) => {
    const [row] = await db
      .insert(purchaseReceipts)
      .values({ userId, messageId, source: source ?? "rappi", status, ...fields })
      .onConflictDoNothing()
      .returning({ id: purchaseReceipts.id });
    return row?.id ?? null;
  };

  if (!source) {
    return { status: "ignored", reason: "Remitente no reconocido" };
  }

  const text = payload.text.slice(0, MAX_TEXT_LENGTH);
  if (!MONEY_PATTERN.test(`${payload.subject ?? ""} ${text}`)) {
    const receiptId = await store("ignored", { reason: "Sin monto" });
    return receiptId ? { status: "ignored", reason: "Sin monto", receiptId } : { status: "repeat" };
  }

  const emailDate = parseDate(payload.date) ?? new Date();

  try {
    const userCategories = await db
      .select({
        id: categories.id,
        name: categories.name,
        description: categories.description,
      })
      .from(categories)
      .where(and(eq(categories.userId, userId), eq(categories.type, "expense")));
    const categoryNames = [...new Set(userCategories.map((c) => c.name))];
    const categoryList = userCategories
      .map((c) => `- ${c.name}${c.description ? `: ${c.description}` : ""}`)
      .join("\n");

    const { object: parsed } = await generateObject({
      model: RECEIPT_PARSER_MODEL,
      prompt: createPrompt(
        source,
        {
          from: payload.from ?? "",
          subject: payload.subject ?? "",
          date: emailDate.toISOString(),
          text,
        },
        categoryList,
      ),
      schema: z.object({
        isReceipt: z.boolean(),
        cancelled: z.boolean(),
        reason: z.string().describe("Short Spanish reason, mainly when isReceipt is false"),
        total: z.number().nullable(),
        chargedAt: z.string().nullable(),
        cardLast4: z.string().nullable(),
        orderId: z.string().nullable(),
        merchant: z.string().nullable(),
        shortDescription: z.string().nullable(),
        items: z
          .array(
            z.object({
              name: z.string(),
              quantity: z.number().nullable(),
              price: z.number().nullable(),
            }),
          )
          .nullable(),
        // An unknown category becomes null (the charge keeps its category)
        // instead of rejecting the whole receipt.
        categoryName: z.preprocess(
          (value) => {
            if (typeof value !== "string") return value;
            if (categoryNames.includes(value)) return value;
            const trimmed = value.replace(/\s+/g, " ").trim();
            return categoryNames.find((n) => n.replace(/\s+/g, " ").trim() === trimmed) ?? null;
          },
          (categoryNames.length
            ? z.enum(categoryNames as [string, ...string[]])
            : z.string()
          ).nullable(),
        ),
      }),
    });

    const orderId = parsed.orderId?.replace(/[^\w-]/g, "").slice(0, 191) || null;

    if (parsed.cancelled) {
      // A cancelled order is never charged: drop any receipt still waiting.
      if (orderId) {
        await db
          .update(purchaseReceipts)
          .set({ status: "cancelled", reason: "Pedido cancelado" })
          .where(
            and(
              eq(purchaseReceipts.userId, userId),
              eq(purchaseReceipts.source, source),
              eq(purchaseReceipts.orderId, orderId),
              eq(purchaseReceipts.status, "pending"),
            ),
          );
      }
      const receiptId = await store("cancelled", {
        reason: "Pedido cancelado",
        orderId,
        merchant: parsed.merchant?.slice(0, 200) || null,
        chargedAt: parseDate(parsed.chargedAt) ?? emailDate,
      });
      return { status: "cancelled", reason: "Pedido cancelado", receiptId: receiptId ?? undefined };
    }

    if (!parsed.isReceipt || !parsed.total || parsed.total <= 0) {
      const reason = parsed.reason || "No es un recibo de compra";
      const receiptId = await store("ignored", { reason });
      return { status: "ignored", reason, receiptId: receiptId ?? undefined };
    }

    if (orderId) {
      const [sameOrder] = await db
        .select({ id: purchaseReceipts.id })
        .from(purchaseReceipts)
        .where(
          and(
            eq(purchaseReceipts.userId, userId),
            eq(purchaseReceipts.source, source),
            eq(purchaseReceipts.orderId, orderId),
            sql`${purchaseReceipts.status} IN ('pending', 'matched')`,
          ),
        )
        .limit(1);
      if (sameOrder) {
        const reason = "Otro correo del mismo pedido";
        const receiptId = await store("ignored", { reason, orderId });
        return { status: "ignored", reason, receiptId: receiptId ?? undefined };
      }
    }

    const category = userCategories.find((c) => c.name === parsed.categoryName) ?? null;
    const items: ReceiptItem[] = (parsed.items ?? []).slice(0, 20).map((i) => ({
      name: i.name.slice(0, 200),
      quantity: i.quantity,
      price: i.price,
    }));
    const cardLast4 = /^\d{4}$/.test(parsed.cardLast4 ?? "") ? parsed.cardLast4 : null;

    const receiptId = await store("pending", {
      orderId,
      merchant: parsed.merchant?.slice(0, 200) || null,
      shortDescription: parsed.shortDescription?.slice(0, 80) || null,
      items,
      total: parsed.total.toFixed(2),
      chargedAt: parseDate(parsed.chargedAt) ?? emailDate,
      cardLast4,
      categoryId: category?.id ?? null,
    });
    if (!receiptId) return { status: "repeat" };

    const enrichment = await matchReceipt(userId, receiptId);
    if (!enrichment) return { status: "pending", receiptId };

    revalidate();
    await notifyTelegram(userId, enrichment, parsed.total);
    return { status: "matched", receiptId, transactionId: enrichment.transactionId };
  } catch (error) {
    console.error("Receipt ingest failed:", error);
    const reason = error instanceof Error ? error.message.slice(0, 200) : "Error";
    await store("error", { reason }).catch(() => {});
    return { status: "error", reason: "No se pudo procesar el recibo" };
  }
}

/**
 * Looks for the bank charge of a pending receipt (same platform in the
 * description or notification, same amount, close in time, not linked to
 * another receipt) and applies the receipt to it.
 */
async function matchReceipt(userId: string, receiptId: string): Promise<Enrichment | null> {
  const [receipt] = await db
    .select()
    .from(purchaseReceipts)
    .where(and(eq(purchaseReceipts.id, receiptId), eq(purchaseReceipts.status, "pending")));
  if (!receipt?.total || !receipt.chargedAt) return null;

  const window = MATCH_WINDOW[receipt.source];
  const from = new Date(receipt.chargedAt.getTime() - window.beforeMs);
  const to = new Date(receipt.chargedAt.getTime() + window.afterMs);
  const total = Number(receipt.total);
  const patterns = SOURCE_KEYWORDS[receipt.source].map((k) => `%${k}%`);
  const keywordMatch = sql.join(
    patterns.map(
      (p) => sql`(t.description ILIKE ${p} OR ne.text ILIKE ${p} OR ne.title ILIKE ${p} OR ne.app ILIKE ${p})`,
    ),
    sql` OR `,
  );

  const result = await db.execute<{ id: string }>(sql`
    SELECT t.id
    FROM ${transactions} t
    LEFT JOIN notification_events ne ON ne.transaction_id = t.id
    WHERE t.user_id = ${userId}
      AND t.type = 'expense'
      AND t.date BETWEEN ${from.toISOString()}::timestamptz AND ${to.toISOString()}::timestamptz
      AND abs(t.amount) BETWEEN ${(total * (1 - AMOUNT_TOLERANCE)).toFixed(2)}::numeric
                            AND ${(total * (1 + AMOUNT_TOLERANCE)).toFixed(2)}::numeric
      AND (${keywordMatch})
      AND NOT EXISTS (
        SELECT 1 FROM ${purchaseReceipts} r WHERE r.transaction_id = t.id
      )
    ORDER BY (abs(t.amount) = ${receipt.total}::numeric) DESC,
             abs(extract(epoch FROM (t.date - ${receipt.chargedAt.toISOString()}::timestamptz)))
    LIMIT 1
  `);
  const transactionId = result.rows[0]?.id;
  if (!transactionId) return null;

  return applyReceipt(receipt, transactionId);
}

/**
 * Called right after a notification creates an expense: if a pending receipt
 * for it already arrived, the transaction is renamed and re-categorized and
 * the new name/category are returned so the Telegram notice shows them.
 */
export async function applyPendingReceipt(
  userId: string,
  transaction: { id: string; amount: string; date: Date; haystack: string },
): Promise<Enrichment | null> {
  const haystack = transaction.haystack.toLowerCase();
  const sources = (Object.keys(SOURCE_KEYWORDS) as ReceiptSource[]).filter((s) =>
    SOURCE_KEYWORDS[s].some((k) => haystack.includes(k)),
  );
  if (sources.length === 0) return null;

  const amount = Math.abs(Number(transaction.amount));
  for (const source of sources) {
    const window = MATCH_WINDOW[source];
    // The receipt's time must be within the window around the charge, so
    // the bounds are mirrored: a charge can come up to `afterMs` after it.
    const from = new Date(transaction.date.getTime() - window.afterMs);
    const to = new Date(transaction.date.getTime() + window.beforeMs);

    const [receipt] = await db
      .select()
      .from(purchaseReceipts)
      .where(
        and(
          eq(purchaseReceipts.userId, userId),
          eq(purchaseReceipts.source, source),
          eq(purchaseReceipts.status, "pending"),
          sql`${purchaseReceipts.chargedAt} BETWEEN ${from.toISOString()}::timestamptz AND ${to.toISOString()}::timestamptz`,
          sql`${purchaseReceipts.total} BETWEEN ${(amount / (1 + AMOUNT_TOLERANCE)).toFixed(2)}::numeric
                                           AND ${(amount / (1 - AMOUNT_TOLERANCE)).toFixed(2)}::numeric`,
        ),
      )
      .orderBy(
        sql`(${purchaseReceipts.total} = ${amount.toFixed(2)}::numeric) DESC`,
        sql`abs(extract(epoch FROM (${purchaseReceipts.chargedAt} - ${transaction.date.toISOString()}::timestamptz)))`,
      )
      .limit(1);
    if (!receipt) continue;

    const enrichment = await applyReceipt(receipt, transaction.id);
    if (enrichment) return enrichment;
  }
  return null;
}

/**
 * Links the receipt to the transaction (atomically: a receipt or a
 * transaction can only be linked once) and renames/re-categorizes it.
 */
async function applyReceipt(
  receipt: typeof purchaseReceipts.$inferSelect,
  transactionId: string,
): Promise<Enrichment | null> {
  let claimed: { id: string }[] = [];
  try {
    claimed = await db
      .update(purchaseReceipts)
      .set({ status: "matched", transactionId, matchedAt: new Date(), reason: null })
      .where(and(eq(purchaseReceipts.id, receipt.id), eq(purchaseReceipts.status, "pending")))
      .returning({ id: purchaseReceipts.id });
  } catch (error) {
    // Unique violation: another receipt claimed this transaction first.
    console.warn("Receipt could not claim transaction:", error);
    return null;
  }
  if (claimed.length === 0) return null;

  const description = buildDescription(receipt.source, receipt.shortDescription, receipt.merchant);
  await db
    .update(transactions)
    .set({
      description,
      ...(receipt.categoryId ? { category: receipt.categoryId } : {}),
    })
    .where(eq(transactions.id, transactionId));

  let categoryName: string | null = null;
  if (receipt.categoryId) {
    const [category] = await db
      .select({ name: categories.name })
      .from(categories)
      .where(eq(categories.id, receipt.categoryId));
    categoryName = category?.name ?? null;
  }

  return {
    receiptId: receipt.id,
    transactionId,
    description,
    categoryId: receipt.categoryId,
    categoryName,
  };
}

function revalidate() {
  try {
    revalidatePath("/data");
    revalidatePath("/home");
  } catch {
    // Outside a request scope; harmless.
  }
}

const mxn = new Intl.NumberFormat("es-MX", { style: "currency", currency: "MXN" });

async function notifyTelegram(userId: string, enrichment: Enrichment, total: number) {
  if (!process.env.TELEGRAM_BOT_TOKEN) return;
  try {
    const link = await getLinkByUserId(userId);
    if (!link) return;
    await callTelegram("sendMessage", {
      chat_id: link.chatId,
      text: `🧾 Con el recibo, tu gasto de ${mxn.format(total)} ahora se llama «${enrichment.description}»${
        enrichment.categoryName ? ` (${enrichment.categoryName})` : ""
      }.`,
    });
  } catch (error) {
    console.error("Could not send Telegram notice:", error);
  }
}

export async function getRecentReceipts(userId: string, limit = 20) {
  return db
    .select({
      id: purchaseReceipts.id,
      source: purchaseReceipts.source,
      status: purchaseReceipts.status,
      reason: purchaseReceipts.reason,
      merchant: purchaseReceipts.merchant,
      shortDescription: purchaseReceipts.shortDescription,
      total: purchaseReceipts.total,
      chargedAt: purchaseReceipts.chargedAt,
      receivedAt: purchaseReceipts.receivedAt,
      transactionDescription: transactions.description,
    })
    .from(purchaseReceipts)
    .leftJoin(transactions, eq(transactions.id, purchaseReceipts.transactionId))
    .where(eq(purchaseReceipts.userId, userId))
    .orderBy(desc(purchaseReceipts.receivedAt))
    .limit(limit);
}
