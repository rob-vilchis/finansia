"use client";

import { useCallback, useEffect, useState } from "react";
import CategoryCard from "@/app/components/CategoryCard";
import CategoryDialog from "@/app/components/CategoryDialog";
import { AddButton } from "@/app/components/AddButton";
import {
  GlassButton,
  GlassInput,
  Meter,
  SectionHeading,
} from "@/app/components/ui/glass";
import { EmptyState, ErrorState } from "@/app/components/ui/states";
import { formatMXN } from "@/lib/format";
import { useToast } from "@/app/components/GenericToast";
import { Skeleton } from "@/app/components/LoadingSkeleton";
import { FolderOpen, Plus, Search, SearchX } from "lucide-react";

interface Category {
  id: string;
  name: string;
  type: string;
  budget: string | null;
  spent: number;
}

export default function CategoriesPage() {
  const [categories, setCategories] = useState<Category[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [searchTerm, setSearchTerm] = useState("");
  const [open, setOpen] = useState(false);
  const { showToast } = useToast();

  useEffect(() => {
    fetch("api/create-user");
  }, []);

  const fetchCategories = useCallback(async () => {
    try {
      setLoading(true);
      setError(null);
      const response = await fetch("/api/categories");
      if (!response.ok) throw new Error("Failed to fetch categories");
      const data = await response.json();
      const sortedData = data.sort(
        (a: { spent: string }, b: { spent: string }) =>
          Number(b.spent) - Number(a.spent),
      );
      setCategories(sortedData);
    } catch (err: unknown) {
      if (err instanceof Error) {
        setError(err.message || "Error al obtener categorías");
      } else {
        setError("Error al obtener categorías");
      }
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    fetchCategories();
  }, [fetchCategories]);

  // Filter categories based on search term
  const filteredCategories = categories.filter((cat) =>
    cat.name.toLowerCase().includes(searchTerm.toLowerCase()),
  );

  const expenseCategories = filteredCategories.filter(
    (cat) => cat.type === "expense",
  );
  const incomeCategories = filteredCategories.filter(
    (cat) => cat.type === "income",
  );

  // Summary stats — computed from all expense categories (unfiltered)
  const allExpense = categories.filter((c) => c.type === "expense");
  const budgeted = allExpense.filter((c) => c.budget && Number(c.budget) > 0);
  const totalSpent = allExpense.reduce((s, c) => s + Number(c.spent), 0);
  const totalBudget = budgeted.reduce((s, c) => s + Number(c.budget), 0);
  const overCategories = budgeted.filter(
    (c) => Number(c.spent) > Number(c.budget),
  );
  const warningCategories = budgeted.filter((c) => {
    const pct = Number(c.spent) / Number(c.budget);
    return pct >= 0.75 && pct <= 1;
  });
  const totalOverspent = overCategories.reduce(
    (s, c) => s + (Number(c.spent) - Number(c.budget)),
    0,
  );
  const hasBudgetData = budgeted.length > 0;

  const budgetSpent = budgeted.reduce((s, c) => s + Number(c.spent), 0);

  const onCategoryAdded = () => {
    setOpen(false);
    fetchCategories();
    showToast({
      title: "Categoría agregada",
      message: "",
      variant: "success",
    });
  };

  return (
    <div className="w-full max-w-6xl mx-auto px-5 md:px-10 lg:px-16 pt-6 md:pt-9 pb-32 min-h-screen">
      <header className="flex flex-wrap items-center justify-between gap-x-4 gap-y-3 mb-4">
        <h1 className="text-[1.75rem] md:text-[2rem] font-bold tracking-[-0.02em] leading-tight">
          Categorías
        </h1>
        <AddButton label="Nueva" onClick={() => setOpen(true)} />
      </header>

      {!loading && !error && hasBudgetData && (
        <section aria-label="Presupuesto del mes" className="mb-8 tabular-nums">
          <p className="text-lg sm:text-[1.375rem] text-ink-muted mb-3">
            Llevas{" "}
            <strong className="text-2xl sm:text-3xl font-bold tracking-[-0.02em] text-ink">
              {formatMXN(budgetSpent)}
            </strong>{" "}
            de los {formatMXN(totalBudget)} que presupuestaste
          </p>
          <Meter
            value={budgetSpent}
            max={totalBudget}
            tone={budgetSpent > totalBudget ? "over" : "accent"}
            label="Presupuesto usado este mes"
          />
          <p className="flex flex-wrap gap-x-6 gap-y-1 mt-3 text-[15px] text-ink-muted">
            <span>
              Gastado este mes, con y sin presupuesto: {formatMXN(totalSpent)}
            </span>
            {overCategories.length > 0 && (
              <span className="text-expense">
                {overCategories.length === 1
                  ? "1 categoría excedida"
                  : `${overCategories.length} categorías excedidas`}{" "}
                por {formatMXN(totalOverspent)}
              </span>
            )}
            {warningCategories.length > 0 && (
              <span className="text-warn">
                {warningCategories.length === 1
                  ? "1 cerca del límite"
                  : `${warningCategories.length} cerca del límite`}
              </span>
            )}
          </p>
        </section>
      )}

      <div className="max-w-md mb-8">
        <GlassInput
          type="search"
          aria-label="Buscar categoría"
          placeholder="Buscar categoría"
          value={searchTerm}
          onChange={(e) => setSearchTerm(e.target.value)}
          leadingIcon={<Search size={18} />}
        />
      </div>

      {loading && (
        <div className="grid md:grid-cols-2 gap-x-16 gap-y-7">
          {[1, 2, 3, 4, 5, 6].map((i) => (
            <Skeleton key={i} />
          ))}
        </div>
      )}
      {error && !loading && (
        <ErrorState
          title="No se pudieron cargar las categorías"
          message="Revisa tu conexión e intenta de nuevo."
          onRetry={fetchCategories}
        />
      )}
          {!loading && !error && (
            <>
              <section className="mb-10">
                <SectionHeading>Gastos</SectionHeading>
                {expenseCategories.length === 0 ? (
                  searchTerm ? (
                    <EmptyState
                      compact
                      icon={<SearchX size={18} />}
                      title="Sin coincidencias"
                      description="Ninguna categoría de gastos coincide con tu búsqueda."
                    />
                  ) : (
                    <EmptyState
                      compact
                      icon={<FolderOpen size={18} />}
                      title="No hay categorías de gastos"
                      description="Crea una categoría para organizar tus gastos."
                      action={
                        <GlassButton
                          variant="secondary"
                          onClick={() => setOpen(true)}
                        >
                          <Plus size={14} />
                          Crear categoría
                        </GlassButton>
                      }
                    />
                  )
                ) : (
                  <div className="grid md:grid-cols-2 gap-x-16 mt-1 content-start">
                    {expenseCategories.map((cat) => (
                      <CategoryCard key={cat.id} category={cat} />
                    ))}
                  </div>
                )}
              </section>
              <section>
                <SectionHeading>Ingresos</SectionHeading>
                {incomeCategories.length === 0 ? (
                  searchTerm ? (
                    <EmptyState
                      compact
                      icon={<SearchX size={18} />}
                      title="Sin coincidencias"
                      description="Ninguna categoría de ingresos coincide con tu búsqueda."
                    />
                  ) : (
                    <EmptyState
                      compact
                      icon={<FolderOpen size={18} />}
                      title="No hay categorías de ingresos"
                      description="Crea una categoría para clasificar tus ingresos."
                      action={
                        <GlassButton
                          variant="secondary"
                          onClick={() => setOpen(true)}
                        >
                          <Plus size={14} />
                          Crear categoría
                        </GlassButton>
                      }
                    />
                  )
                ) : (
                  <div className="grid md:grid-cols-2 gap-x-16 mt-1 content-start">
                    {incomeCategories.map((cat) => (
                      <CategoryCard key={cat.name} category={cat} />
                    ))}
                  </div>
                )}
              </section>
            </>
          )}
      <CategoryDialog
        open={open}
        onOpenChange={setOpen}
        onCategoryAdded={onCategoryAdded}
      />
    </div>
  );
}
