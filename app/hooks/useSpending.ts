"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import type { CategoryTotal } from "@/app/components/MonthStrip";

interface PieChartRow {
  categoryName: string | null;
  totalAmount: string;
}

/**
 * Spending per category between two calendar days, both included, largest
 * first. Dates are stored as UTC-anchored wall clock, so the range is UTC too.
 */
export function useSpending(
  startDay: string | null,
  endDay: string | null,
  refreshKey: number,
) {
  const [categories, setCategories] = useState<CategoryTotal[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [hasError, setHasError] = useState(false);
  // Only the newest request may write: months can be flipped faster than they load.
  const latest = useRef(0);

  const load = useCallback(async () => {
    if (!startDay || !endDay) return;
    const request = ++latest.current;
    try {
      setIsLoading(true);
      setHasError(false);
      const params = new URLSearchParams({
        startDate: startDay,
        endDate: `${endDay}T23:59:59.999Z`,
      });
      const response = await fetch(`/api/pie-chart?${params.toString()}`);
      if (!response.ok) throw new Error("Failed to fetch data");
      const rows: PieChartRow[] = await response.json();
      if (request !== latest.current) return;
      setCategories(
        rows
          .map((row) => ({
            name: row.categoryName?.trim() || "Sin categoría",
            value: parseFloat(row.totalAmount),
          }))
          .filter((row) => row.value > 0)
          .sort((a, b) => b.value - a.value),
      );
    } catch (error) {
      if (request !== latest.current) return;
      console.error("Error fetching spending by category:", error);
      setHasError(true);
    } finally {
      if (request === latest.current) setIsLoading(false);
    }
  }, [startDay, endDay]);

  useEffect(() => {
    load();
  }, [load, refreshKey]);

  return { categories, isLoading, hasError, reload: load };
}
