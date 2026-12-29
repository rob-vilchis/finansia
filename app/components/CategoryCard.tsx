"use client";

import Link from "next/link";
import { formatMXN } from "@/lib/format";
import { CategorySwatch } from "./SpendingList";
import { Meter } from "./ui/glass";

interface Category {
  id: string;
  name: string;
  type: string;
  budget: string | null;
  spent: number;
}

/** One category: what it has used, and how much of its budget that is. */
export default function CategoryCard({ category }: { category: Category }) {
  const budget = Number(category.budget ?? 0);
  const spent = Number(category.spent);
  const isExpense = category.type === "expense";
  const hasBudget = isExpense && budget > 0;
  const pct = hasBudget ? Math.round((spent / budget) * 100) : 0;
  const tone = pct > 100 ? "over" : pct >= 75 ? "warn" : "accent";

  return (
    <Link
      href={`/categories/${category.id}`}
      className="block py-3 border-b border-edge-soft hover:bg-surface transition-colors"
    >
      <span className="flex items-center gap-3">
        <CategorySwatch name={category.name} />
        <span className="flex-1 min-w-0 truncate font-medium">
          {category.name}
        </span>
        {isExpense && (
          <span className="tabular-nums">
            {formatMXN(spent)}
            {hasBudget && (
              <span className="text-ink-subtle"> de {formatMXN(budget)}</span>
            )}
          </span>
        )}
      </span>
      {hasBudget && (
        <span className="flex items-center gap-3 mt-2">
          <Meter
            value={spent}
            max={budget}
            tone={tone}
            label={`Presupuesto usado en ${category.name}`}
          />
          <span
            className={`shrink-0 w-12 text-right text-sm tabular-nums ${
              tone === "over"
                ? "text-expense font-semibold"
                : tone === "warn"
                  ? "text-warn"
                  : "text-ink-subtle"
            }`}
          >
            {pct}%
          </span>
        </span>
      )}
    </Link>
  );
}
