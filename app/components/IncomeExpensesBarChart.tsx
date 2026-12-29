import { capitalize, formatMXN } from "@/lib/format";

export interface MonthlySummaryItem {
  month: string; // "YYYY-MM"
  income: number;
  expenses: number;
}

function monthName(key: string) {
  const [year, month] = key.split("-").map(Number);
  return capitalize(
    new Date(year, month - 1, 1).toLocaleDateString("es-MX", { month: "long" }),
  );
}

/**
 * One line per month, newest first, drawn like the month strip: the outline is
 * what came in, the fill is what went out, and red is what went out on top.
 */
export default function IncomeExpensesBarChart({
  data,
}: {
  data: MonthlySummaryItem[];
}) {
  if (data.every((d) => d.income === 0 && d.expenses === 0)) {
    return (
      <p className="py-3 text-ink-subtle">
        Tus ingresos y gastos aparecerán aquí.
      </p>
    );
  }

  const top = Math.max(...data.map((d) => Math.max(d.income, d.expenses)));
  const share = (value: number) => `${(value / top) * 100}%`;
  const months = [...data].reverse();

  const columns =
    "md:grid md:grid-cols-[6.5rem_minmax(0,1fr)_6rem_6rem_9rem] md:gap-x-4 md:items-center";

  return (
    <div role="table" aria-label="Últimos seis meses" className="tabular-nums">
      <div
        role="row"
        className={`${columns} hidden pt-1.5 pb-1 text-sm text-ink-subtle`}
      >
        <span role="columnheader">Mes</span>
        <span role="columnheader">Gastado de lo que entró</span>
        <span role="columnheader" className="text-right">Entró</span>
        <span role="columnheader" className="text-right">Salió</span>
        <span role="columnheader" className="text-right">Al cierre</span>
      </div>

      {months.map((d, index) => {
        const isCurrent = index === 0;
        const left = d.income - d.expenses;
        const isEmpty = d.income === 0 && d.expenses === 0;
        const within = d.income > 0 ? Math.min(d.income, d.expenses) : d.expenses;
        const over = d.income > 0 ? Math.max(-left, 0) : 0;

        return (
          <div
            role="row"
            key={d.month}
            className={`${columns} grid grid-cols-[1fr_auto] gap-y-2 py-3 md:py-2.5 border-b border-edge-soft`}
          >
            <span role="cell" className={isCurrent ? "font-semibold" : ""}>
              {monthName(d.month)}
            </span>
            <span
              role="cell"
              className="order-3 md:order-none col-span-2 md:col-span-1 flex h-4.5"
            >
              <span className="sr-only">
                {d.income > 0
                  ? `${Math.round((d.expenses / d.income) * 100)}%`
                  : "Sin ingresos"}
              </span>
              <span
                aria-hidden="true"
                className={`h-full rounded-[3px] shrink-0 ${d.income > 0 ? "border border-edge-strong" : ""}`}
                style={{ width: share(Math.max(d.income, within)) }}
              >
                <span
                  className={`block h-full rounded-[2px] ${isCurrent ? "bg-accent" : "bg-accent/40"}`}
                  style={{
                    width: `${within > 0 ? (within / Math.max(d.income, within)) * 100 : 0}%`,
                  }}
                />
              </span>
              {over > 0 && (
                <span
                  aria-hidden="true"
                  className="h-full ml-[3px] rounded-[3px] bg-expense min-w-[3px]"
                  style={{ width: `calc(${share(over)} - 3px)` }}
                />
              )}
            </span>
            <span
              role="cell"
              className="order-4 md:order-none text-sm md:text-base text-ink-muted md:text-right"
            >
              <span className="md:hidden">Entró </span>
              {formatMXN(d.income)}
            </span>
            <span
              role="cell"
              className="order-5 md:order-none text-sm md:text-base text-ink-muted text-right"
            >
              <span className="md:hidden">Salió </span>
              {formatMXN(d.expenses)}
            </span>
            <span
              role="cell"
              className={`order-2 md:order-none text-right font-medium ${left < 0 ? "text-expense" : ""}`}
            >
              {isEmpty
                ? "Sin movimientos"
                : left < 0
                  ? `Faltaron ${formatMXN(-left)}`
                  : `${isCurrent ? "Quedan" : "Sobraron"} ${formatMXN(left)}`}
            </span>
          </div>
        );
      })}
    </div>
  );
}
