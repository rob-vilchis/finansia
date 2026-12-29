"use client";

import { useEffect, useState } from "react";
import { Skeleton } from "@/app/components/LoadingSkeleton";
import MonthStrip from "@/app/components/MonthStrip";
import SpendingList from "@/app/components/SpendingList";
import { GlassInput } from "@/app/components/ui/glass";
import { EmptyState, ErrorState } from "@/app/components/ui/states";
import { useSpending } from "@/app/hooks/useSpending";
import { ReceiptText } from "lucide-react";

function dayKey(date: Date) {
  const month = String(date.getMonth() + 1).padStart(2, "0");
  return `${date.getFullYear()}-${month}-${String(date.getDate()).padStart(2, "0")}`;
}

export default function Analysis() {
  // Read the clock after mount: the server's day can differ from the browser's.
  const [startDate, setStartDate] = useState("");
  const [endDate, setEndDate] = useState("");

  useEffect(() => {
    fetch("/api/create-user");
    const today = new Date();
    setStartDate(dayKey(new Date(today.getFullYear(), today.getMonth(), 1)));
    setEndDate(dayKey(today));
  }, []);

  const { categories, isLoading, hasError, reload } = useSpending(
    startDate || null,
    endDate || null,
    0,
  );

  return (
    <div className="w-full max-w-6xl mx-auto px-5 md:px-10 lg:px-16 pt-6 md:pt-9 pb-32 min-h-screen">
      <h1 className="text-[1.75rem] md:text-[2rem] font-bold tracking-[-0.02em] leading-tight mb-5">
        Gastos por categoría
      </h1>
      <div className="grid grid-cols-2 sm:max-w-sm gap-3 mb-6">
        <label>
          <span className="block text-sm text-ink-muted mb-1.5">Desde</span>
          <GlassInput
            type="date"
            value={startDate}
            max={endDate}
            onChange={(e) => setStartDate(e.target.value)}
          />
        </label>
        <label>
          <span className="block text-sm text-ink-muted mb-1.5">Hasta</span>
          <GlassInput
            type="date"
            value={endDate}
            min={startDate}
            onChange={(e) => setEndDate(e.target.value)}
          />
        </label>
      </div>

      {hasError ? (
        <ErrorState
          compact
          message="No se pudieron cargar los gastos."
          onRetry={reload}
        />
      ) : isLoading && categories.length === 0 ? (
        <Skeleton height="h-13 md:h-16" />
      ) : categories.length === 0 ? (
        <EmptyState
          compact
          icon={<ReceiptText size={24} />}
          title="Sin gastos en estas fechas"
          description="Prueba con un periodo más largo."
        />
      ) : (
        <>
          <MonthStrip categories={categories} income={0} />
          <div className="max-w-2xl mt-6">
            <SpendingList categories={categories} />
          </div>
        </>
      )}
    </div>
  );
}
