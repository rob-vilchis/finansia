"use client";

import { ArrowLeftRight } from "lucide-react";
import { Transaction } from "@/app/(main)/data/DataDashboard";
import { formatMovement } from "@/lib/format";
import { CategorySwatch } from "./SpendingList";

function accountLabel(
  type: string,
  source?: string | null,
  target?: string | null,
) {
  if (type === "income") return target;
  if (type === "expense") return source;
  return [source, target].filter(Boolean).join(" a ");
}

/** One line of a transaction list. Pressing it opens the transaction. */
export default function TransactionCard({
  description,
  date,
  amount,
  showCategory = true,
  showDate = false,
  categoryName,
  type,
  sourceAccountName,
  targetAccountName,
  onClick,
}: Omit<Transaction, "id" | "sourceAccountId"> & {
  showCategory?: boolean;
  showDate?: boolean;
  onClick: () => void;
}) {
  const tone =
    type === "income"
      ? "text-income"
      : type === "transfer"
        ? "text-ink-muted"
        : "text-ink";

  const formattedDate =
    showDate && date
      ? new Date(date).toLocaleDateString("es-MX", {
          day: "numeric",
          month: "short",
          // Dates are stored as UTC-anchored wall clock — see DataDashboard.
          timeZone: "UTC",
        })
      : null;

  const isTransfer = type === "transfer";
  const category = isTransfer
    ? "Transferencia"
    : showCategory
      ? categoryName?.trim()
      : null;
  const account = accountLabel(type, sourceAccountName, targetAccountName);

  return (
    <button
      type="button"
      onClick={onClick}
      className="w-full grid grid-cols-[minmax(0,1fr)_auto] md:grid-cols-[minmax(0,1.5fr)_minmax(0,1.5fr)_8rem]
        items-center gap-x-4 gap-y-0.5 min-h-11 py-2.5 text-left
        border-b border-edge-soft hover:bg-surface transition-colors cursor-pointer"
    >
      <span className="font-medium truncate">
        {description || "Sin descripción"}
      </span>
      <span
        className="order-3 md:order-none col-span-2 md:col-span-1 min-w-0 flex items-center gap-x-2
          text-sm md:text-[15px] text-ink-subtle"
      >
        {formattedDate && <span className="shrink-0">{formattedDate}</span>}
        {category && (
          <span className="md:w-1/2 min-w-0 flex items-center gap-2 text-ink-muted">
            {isTransfer ? (
              <ArrowLeftRight size={12} aria-hidden="true" className="shrink-0" />
            ) : (
              <CategorySwatch name={category} />
            )}
            <span className="truncate">{category}</span>
          </span>
        )}
        {account && <span className="min-w-0 truncate">{account}</span>}
      </span>
      <span
        className={`text-right font-semibold tabular-nums whitespace-nowrap ${tone}`}
      >
        {formatMovement(amount, type)}
      </span>
    </button>
  );
}

/** The day or month a group of transactions belongs to. */
export function TransactionGroupHeading({
  title,
  detail,
}: {
  title: string;
  detail?: string;
}) {
  return (
    <div className="flex items-baseline justify-between gap-4 pt-5 pb-2 border-b border-edge">
      <h3 className="min-w-0 font-bold">{title}</h3>
      {detail && (
        <span className="shrink-0 text-sm md:text-[15px] text-ink-subtle tabular-nums">
          {detail}
        </span>
      )}
    </div>
  );
}
