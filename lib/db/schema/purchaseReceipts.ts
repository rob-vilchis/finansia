import { nanoid } from "@/lib/utils";
import {
  decimal,
  index,
  jsonb,
  pgTable,
  text,
  timestamp,
  uniqueIndex,
  varchar,
} from "drizzle-orm/pg-core";
import { categories } from "./categories";
import { transactions } from "./transactions";
import { users } from "./user";

export type ReceiptSource = "rappi" | "amazon";

export type ReceiptStatus =
  | "pending" // parsed, waiting for the matching bank charge
  | "matched" // linked to a transaction, which was renamed and categorized
  | "cancelled" // the order was cancelled: never matched
  | "ignored" // not a purchase receipt (promo, shipping update, …)
  | "error";

export type ReceiptItem = { name: string; quantity: number | null; price: number | null };

/**
 * One order confirmation email (Rappi, Amazon) sent by the Gmail Apps Script.
 * Only what's needed to rename and categorize the bank charge is kept: never
 * the raw email, the delivery address or the courier's name.
 */
export const purchaseReceipts = pgTable(
  "purchase_receipts",
  {
    id: varchar("id", { length: 191 })
      .primaryKey()
      .$defaultFn(() => nanoid()),
    userId: varchar("user_id", { length: 191 })
      .notNull()
      .references(() => users.id, { onDelete: "cascade" }),
    source: text("source").$type<ReceiptSource>().notNull(),
    /** Gmail message id: the same email posted twice is ignored. */
    messageId: varchar("message_id", { length: 191 }).notNull(),
    /** Order number shown in the email, when there is one. */
    orderId: varchar("order_id", { length: 191 }),
    status: text("status").$type<ReceiptStatus>().notNull(),
    reason: text("reason"),
    /** Store or seller, e.g. "Cruasan Bakery - Norte". */
    merchant: text("merchant"),
    items: jsonb("items").$type<ReceiptItem[]>(),
    total: decimal("total", { precision: 12, scale: 2 }),
    /** When the card was charged (or the order was placed, if not shown). */
    chargedAt: timestamp("charged_at", { withTimezone: true }),
    cardLast4: varchar("card_last4", { length: 4 }),
    /** Short name for the purchase, e.g. "Cruasan Bakery" or "Audífonos Sony". */
    shortDescription: text("short_description"),
    /** Expense category chosen from the store and the items. */
    categoryId: varchar("category_id", { length: 191 }).references(() => categories.id, {
      onDelete: "set null",
    }),
    /** One receipt per transaction. */
    transactionId: varchar("transaction_id", { length: 191 })
      .unique()
      .references(() => transactions.id, { onDelete: "set null" }),
    matchedAt: timestamp("matched_at", { withTimezone: true }),
    receivedAt: timestamp("received_at", { withTimezone: true })
      .notNull()
      .defaultNow(),
  },
  (table) => [
    uniqueIndex("uq_purchase_receipts_user_message").on(table.userId, table.messageId),
    index("idx_purchase_receipts_user_status_charged").on(
      table.userId,
      table.status,
      table.chargedAt,
    ),
    index("idx_purchase_receipts_user_received").on(table.userId, table.receivedAt),
  ],
);
