import { categoryColor } from "@/lib/categoryColors";
import { formatMXN } from "@/lib/format";

export interface CategoryTotal {
  name: string;
  value: number;
}

/** Shows a name only when its piece is wide enough to hold it. */
function labelClass(name: string) {
  if (name.length <= 8) return "hidden @min-[5.75rem]:block";
  if (name.length <= 12) return "hidden @min-[8rem]:block";
  return "hidden @min-[11rem]:block";
}

/**
 * The month as one strip: its full width is the money that came in, each piece
 * is a category, and the hollow end is what is left. When more went out than
 * came in, the line underneath shows how much of the strip was overspent.
 */
export default function MonthStrip({
  categories,
  income,
}: {
  categories: CategoryTotal[];
  income: number;
}) {
  const spent = categories.reduce((sum, c) => sum + c.value, 0);
  const left = income - spent;
  const overspent = income > 0 && left < 0;

  const summary = [
    ...categories.map((c) => `${c.name} ${formatMXN(c.value)}`),
    income > 0 &&
      (left >= 0
        ? `te quedan ${formatMXN(left)}`
        : `gastaste ${formatMXN(-left)} de más`),
  ]
    .filter(Boolean)
    .join(", ");

  return (
    <div role="img" aria-label={summary}>
      <div className="flex gap-[3px] h-13 md:h-16 rounded-lg overflow-hidden">
        {categories.map((c) => (
          <div
            key={c.name}
            title={`${c.name}: ${formatMXN(c.value)}`}
            className="@container min-w-[3px] basis-0 rounded-[2px] flex items-center overflow-hidden
              transition-[flex-grow] duration-300 ease-out"
            style={{ flexGrow: c.value, backgroundColor: categoryColor(c.name) }}
          >
            <span
              className={`${labelClass(c.name)} px-3 text-sm md:text-[15px] font-semibold text-on-accent whitespace-nowrap`}
            >
              {c.name}
            </span>
          </div>
        ))}
        {left > 0 && (
          <div
            className="@container min-w-[3px] basis-0 rounded-l-[2px] rounded-r-lg border-2 border-accent
              flex items-center overflow-hidden transition-[flex-grow] duration-300 ease-out"
            style={{ flexGrow: left }}
          >
            <span className="hidden @min-[6.5rem]:block px-3 text-sm md:text-[15px] font-semibold text-accent whitespace-nowrap">
              Te quedan
            </span>
          </div>
        )}
      </div>
      {overspent && (
        <div className="flex gap-[3px] h-1.5 mt-1.5">
          <div
            className="rounded-[2px] bg-edge basis-0"
            style={{ flexGrow: income }}
          />
          <div
            className="rounded-[2px] bg-expense basis-0"
            style={{ flexGrow: -left }}
          />
        </div>
      )}
    </div>
  );
}
