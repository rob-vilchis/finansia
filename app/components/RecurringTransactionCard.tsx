"use client";

import { Pause, Play } from "lucide-react";
import { formatMovement } from "@/lib/format";
import { CategorySwatch } from "./SpendingList";
import { FREQUENCY_LABELS, type Frequency } from "@/lib/db/schema/recurringTransactions";

export interface RecurringTransaction {
  id: string;
  description: string;
  amount: string;
  type: string;
  frequency: string;
  startDate: string;
  endDate: string | null;
  nextRunDate: string;
  isActive: boolean;
  categoryName: string | null;
  sourceAccountName: string | null;
  targetAccountName: string | null;
}

interface RecurringTransactionCardProps extends RecurringTransaction {
  onOpen: () => void;
  onToggle: (id: string, currentActive: boolean) => void;
}

function formatDate(dateStr: string) {
  const date = new Date(dateStr + "T00:00:00");
  return date.toLocaleDateString("es-MX", {
    day: "numeric",
    month: "short",
    year: "numeric",
  });
}

export default function RecurringTransactionCard({
  id,
  description,
  amount,
  type,
  frequency,
  nextRunDate,
  endDate,
  isActive,
  categoryName,
  sourceAccountName,
  targetAccountName,
  onOpen,
  onToggle,
}: RecurringTransactionCardProps) {
  const account =
    type === "income"
      ? targetAccountName
      : type === "transfer"
        ? [sourceAccountName, targetAccountName].filter(Boolean).join(" a ")
        : sourceAccountName;

  const tone = !isActive
    ? "text-ink-subtle"
    : type === "income"
      ? "text-income"
      : "text-ink";

  return (
    <div className="flex items-center border-b border-edge-soft hover:bg-surface transition-colors">
      <button
        type="button"
        onClick={onOpen}
        className="flex-1 min-w-0 grid grid-cols-[minmax(0,1fr)_auto] md:grid-cols-[minmax(0,1.3fr)_minmax(0,1fr)_minmax(0,1.4fr)_8rem]
          items-center gap-x-4 gap-y-0.5 py-3 text-left cursor-pointer"
      >
        <span className={`font-medium truncate ${isActive ? "" : "text-ink-subtle"}`}>
          {description}
        </span>
        <span className="order-3 md:order-none min-w-0 flex items-center gap-2 text-sm md:text-[15px] text-ink-muted">
          {categoryName && (
            <>
              <CategorySwatch name={categoryName} />
              <span className="truncate">{categoryName}</span>
            </>
          )}
        </span>
        <span className="order-4 md:order-none col-span-2 md:col-span-1 text-sm md:text-[15px] text-ink-subtle">
          {FREQUENCY_LABELS[frequency as Frequency] ?? frequency}
          {isActive ? (
            <>, próximo {formatDate(nextRunDate)}</>
          ) : (
            <span className="text-warn">, en pausa</span>
          )}
          {endDate && <>, hasta {formatDate(endDate)}</>}
          {account && <span className="block">{account}</span>}
        </span>
        <span className={`text-right font-semibold tabular-nums ${tone}`}>
          {formatMovement(amount, type)}
        </span>
      </button>
      <button
        type="button"
        onClick={() => onToggle(id, isActive)}
        aria-label={`${isActive ? "Pausar" : "Activar"} ${description}`}
        title={isActive ? "Pausar" : "Activar"}
        className="shrink-0 w-11 h-11 ml-2 flex items-center justify-center rounded-lg text-ink-muted
          hover:text-ink hover:bg-surface-strong transition-colors cursor-pointer"
      >
        {isActive ? <Pause size={18} /> : <Play size={18} />}
      </button>
    </div>
  );
}
