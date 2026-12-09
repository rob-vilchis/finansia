import { nanoid } from "@/lib/utils";
import {
  index,
  pgTable,
  text,
  timestamp,
  varchar,
} from "drizzle-orm/pg-core";
import { transactions } from "./transactions";
import { users } from "./user";

/**
 * Personal API token used by a phone automation (MacroDroid) to post bank
 * notifications. Only the SHA-256 hash is stored; the token is shown once.
 */
export const notificationTokens = pgTable("notification_tokens", {
  id: varchar("id", { length: 191 })
    .primaryKey()
    .$defaultFn(() => nanoid()),
  userId: varchar("user_id", { length: 191 })
    .notNull()
    .unique()
    .references(() => users.id, { onDelete: "cascade" }),
  tokenHash: varchar("token_hash", { length: 64 }).notNull().unique(),
  /** First characters of the token, to recognise it in the UI. */
  tokenPrefix: varchar("token_prefix", { length: 16 }).notNull(),
  createdAt: timestamp("created_at", { withTimezone: true })
    .notNull()
    .defaultNow(),
  lastUsedAt: timestamp("last_used_at", { withTimezone: true }),
});

export type NotificationEventStatus =
  | "processing"
  | "created" // a transaction was created
  | "duplicate" // matched a transaction that already existed
  | "ignored" // not a transaction (promo, OTP, declined, …)
  | "error";

/**
 * One row per notification received. Used for idempotency (MacroDroid can
 * fire twice for the same notification), the activity log in the UI and to
 * reconcile notification transactions with a later statement import.
 */
export const notificationEvents = pgTable(
  "notification_events",
  {
    id: varchar("id", { length: 191 })
      .primaryKey()
      .$defaultFn(() => nanoid()),
    userId: varchar("user_id", { length: 191 })
      .notNull()
      .references(() => users.id, { onDelete: "cascade" }),
    /** sha256(app | title | text), for short-window idempotency. */
    fingerprint: varchar("fingerprint", { length: 64 }).notNull(),
    app: text("app"),
    /**
     * Raw title/text, kept only when the notification became a transaction
     * so OTP codes and other private notifications are never stored.
     */
    title: text("title"),
    text: text("text"),
    status: text("status").$type<NotificationEventStatus>().notNull(),
    reason: text("reason"),
    transactionId: varchar("transaction_id", { length: 191 }).references(
      () => transactions.id,
      { onDelete: "set null" },
    ),
    /** Set when a statement import matched this notification's transaction. */
    reconciledAt: timestamp("reconciled_at", { withTimezone: true }),
    /** date|amount|type|account of the statement row that matched, so re-importing the same statement still dedupes. */
    reconciledKey: text("reconciled_key"),
    receivedAt: timestamp("received_at", { withTimezone: true })
      .notNull()
      .defaultNow(),
  },
  (table) => [
    index("idx_notification_events_user_received").on(
      table.userId,
      table.receivedAt,
    ),
    index("idx_notification_events_user_fingerprint").on(
      table.userId,
      table.fingerprint,
    ),
    index("idx_notification_events_transaction").on(table.transactionId),
  ],
);
