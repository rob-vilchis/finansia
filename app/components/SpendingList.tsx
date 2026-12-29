import { categoryColor } from "@/lib/categoryColors";
import { formatMXN } from "@/lib/format";
import type { CategoryTotal } from "./MonthStrip";

export function CategorySwatch({ name }: { name: string | null }) {
  return (
    <span
      aria-hidden="true"
      className="inline-block w-3 h-3 rounded-[3px] shrink-0"
      style={{ backgroundColor: categoryColor(name) }}
    />
  );
}

export default function SpendingList({
  categories,
}: {
  categories: CategoryTotal[];
}) {
  const total = categories.reduce((sum, c) => sum + c.value, 0);

  return (
    <dl className="tabular-nums">
      {categories.map((c) => (
        <div
          key={c.name}
          className="flex items-center gap-3 py-2.5 border-b border-edge-soft"
        >
          <CategorySwatch name={c.name} />
          <dt className="flex-1 min-w-0 truncate">{c.name}</dt>
          <dd className="flex items-baseline">
            <span className="w-12 text-right text-sm text-ink-subtle">
              {Math.round((c.value / total) * 100)}%
            </span>
            <span className="min-w-24 text-right font-medium">
              {formatMXN(c.value)}
            </span>
          </dd>
        </div>
      ))}
      <div className="flex justify-between py-2.5 font-bold">
        <dt>Total gastado</dt>
        <dd>{formatMXN(total)}</dd>
      </div>
    </dl>
  );
}
