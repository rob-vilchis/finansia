"use client";

import { useEffect, useState, type ReactNode } from "react";
import { useRouter } from "next/navigation";
import { AddButton } from "@/app/components/AddButton";
import DashboardGoalsList from "@/app/components/DashboardGoalsList";
import HomeAccountsList from "@/app/components/HomeAccountsList";
import IncomeExpensesBarChart, {
  type MonthlySummaryItem,
} from "@/app/components/IncomeExpensesBarChart";
import { Skeleton } from "@/app/components/LoadingSkeleton";
import MonthStrip from "@/app/components/MonthStrip";
import MonthSwitcher from "@/app/components/MonthSwitcher";
import NewTransactionDialog from "@/app/components/NewTransactionDialog";
import SpendingList from "@/app/components/SpendingList";
import TipsList from "@/app/components/TipsList";
import { SectionHeading } from "@/app/components/ui/glass";
import { EmptyState, ErrorState } from "@/app/components/ui/states";
import { useTransactions } from "@/app/contexts/TransactionsContext";
import { useSpending } from "@/app/hooks/useSpending";
import { capitalize, formatMXN } from "@/lib/format";
import { ReceiptText } from "lucide-react";

interface HomeShellProps {
  allMonths: MonthlySummaryItem[];
  lastSixMonths: MonthlySummaryItem[];
}

function monthKey(date: Date) {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, "0")}`;
}

function monthTitle(month: Date, now: Date) {
  return capitalize(
    month.toLocaleDateString("es-MX", {
      month: "long",
      // The year only matters once it isn't this one.
      ...(month.getFullYear() !== now.getFullYear() && { year: "numeric" }),
    }),
  );
}

/** The month in one sentence: what is left, or how far over it went. */
function Headline({
  income,
  spent,
  isCurrent,
}: {
  income: number;
  spent: number;
  isCurrent: boolean;
}) {
  const left = income - spent;
  const figure = (amount: number, tone: string) => (
    <strong
      className={`block sm:inline text-[2.5rem] sm:text-3xl leading-tight font-bold tracking-[-0.02em] ${tone}`}
    >
      {formatMXN(amount)}
    </strong>
  );

  let sentence: ReactNode;
  if (income <= 0) {
    sentence = <>Gastaste {figure(spent, "text-ink")}</>;
  } else if (left < 0) {
    sentence = (
      <>
        Gastaste {figure(-left, "text-expense")} más de los {formatMXN(income)}{" "}
        que entraron
      </>
    );
  } else {
    sentence = (
      <>
        Te {isCurrent ? "quedan" : "quedaron"} {figure(left, "text-accent")} de
        los {formatMXN(income)} que entraron
      </>
    );
  }

  return (
    <p className="text-lg sm:text-[1.375rem] text-ink-muted tabular-nums mb-4">
      {sentence}
    </p>
  );
}

export default function HomeShell({
  allMonths,
  lastSixMonths,
}: HomeShellProps) {
  const router = useRouter();
  const { transactionUpdateCount } = useTransactions();
  const [transactionDialogOpen, setTransactionDialogOpen] = useState(false);
  const [refreshTrigger, setRefreshTrigger] = useState(0);

  // Seed the viewed month from the CLIENT clock after mount. Computing it during
  // SSR would lock in the server's clock, which can differ from the browser's
  // month and leave the page stuck on the wrong month after hydration.
  const [now, setNow] = useState<Date | null>(null);
  const [monthsBack, setMonthsBack] = useState(0);
  useEffect(() => {
    setNow(new Date());
    fetch("api/create-user");
  }, []);

  const month =
    now && new Date(now.getFullYear(), now.getMonth() - monthsBack, 1);
  const key = month && monthKey(month);
  const lastDay =
    month && new Date(month.getFullYear(), month.getMonth() + 1, 0).getDate();

  const { categories, isLoading, hasError, reload } = useSpending(
    key && `${key}-01`,
    key && `${key}-${lastDay}`,
    refreshTrigger + transactionUpdateCount,
  );

  const income = allMonths.find((m) => m.month === key)?.income ?? 0;
  const spent = categories.reduce((sum, c) => sum + c.value, 0);
  const isCurrent = monthsBack === 0;
  const firstLoad = !month || (isLoading && categories.length === 0);
  const isEmpty = !firstLoad && !hasError && spent === 0 && income === 0;

  const handleAddTransaction = () => {
    setTransactionDialogOpen(false);
    setRefreshTrigger((v) => v + 1);
    router.refresh();
  };

  return (
    <div className="w-full max-w-6xl mx-auto px-5 md:px-10 lg:px-16 pt-6 md:pt-9 pb-32">
      <header className="flex flex-wrap items-center gap-x-3 gap-y-2 mb-4 md:mb-5">
        <h1 className="text-[1.75rem] md:text-[2rem] font-bold tracking-[-0.02em] leading-tight">
          {month && now ? monthTitle(month, now) : "Inicio"}
        </h1>
        <MonthSwitcher
          onPrevious={() => setMonthsBack((n) => n + 1)}
          onNext={() => setMonthsBack((n) => Math.max(0, n - 1))}
          isCurrent={isCurrent}
        />
        <div className="ml-auto">
          <AddButton
            compact
            label="Agregar"
            onClick={() => setTransactionDialogOpen(true)}
          />
        </div>
      </header>

      <section
        aria-label="Resumen del mes"
        aria-busy={isLoading}
        className={`transition-opacity ${isLoading && !firstLoad ? "opacity-60" : ""}`}
      >
        {firstLoad ? (
          <>
            <Skeleton width="w-72 max-w-full" height="h-8" className="mb-4" />
            <Skeleton height="h-13 md:h-16" />
          </>
        ) : hasError ? (
          <ErrorState
            compact
            message="No se pudieron cargar los gastos del mes."
            onRetry={reload}
          />
        ) : isEmpty ? (
          <EmptyState
            compact
            icon={<ReceiptText size={24} />}
            title="Sin movimientos este mes"
            description="Agrega uno, o sube tu estado de cuenta en Datos."
          />
        ) : (
          <>
            <Headline income={income} spent={spent} isCurrent={isCurrent} />
            <MonthStrip categories={categories} income={income} />
          </>
        )}
      </section>

      <div className="grid lg:grid-cols-[minmax(0,1.35fr)_minmax(0,1fr)] gap-x-18 gap-y-11 mt-11">
        <section
          className={`transition-opacity ${isLoading && !firstLoad ? "opacity-60" : ""}`}
        >
          <SectionHeading>En qué se fue</SectionHeading>
          <div className="mt-1">
            {firstLoad ? (
              <div className="space-y-6 pt-4">
                {[1, 2, 3, 4, 5].map((i) => (
                  <Skeleton key={i} />
                ))}
              </div>
            ) : categories.length > 0 ? (
              <SpendingList categories={categories} />
            ) : (
              <p className="py-3 text-ink-subtle">
                {hasError ? "Sin datos por ahora." : "Sin gastos en este mes."}
              </p>
            )}
          </div>
        </section>

        <div className="space-y-11">
          <section>
            <SectionHeading>Saldos</SectionHeading>
            <HomeAccountsList refreshKey={refreshTrigger} />
          </section>
          <DashboardGoalsList />
        </div>
      </div>

      <section className="mt-11">
        <SectionHeading>Últimos seis meses</SectionHeading>
        <IncomeExpensesBarChart data={lastSixMonths} />
      </section>

      <section className="mt-11">
        <TipsList />
      </section>

      <NewTransactionDialog
        open={transactionDialogOpen}
        onOpenChange={setTransactionDialogOpen}
        onAddTransaction={handleAddTransaction}
      />
    </div>
  );
}
