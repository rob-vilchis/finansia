"use client";

import TransactionCard, {
  TransactionGroupHeading,
} from "@/app/components/TransactionCard";
import {
  Skeleton,
  TransactionListSkeleton,
} from "@/app/components/LoadingSkeleton";
import { CategorySwatch } from "@/app/components/SpendingList";
import { formatMXN } from "@/lib/format";
import TransactionDialog from "@/app/components/TransactionDialog";
import { useToast } from "@/app/components/GenericToast";
import { EmptyState, ErrorState } from "@/app/components/ui/states";
import {
  GlassButton,
  GlassInput,
  GlassSelect,
  GlassDialogShell,
  GlassSwitch,
  Meter,
  SectionHeading,
  glassDialogContent,
  FieldLabel,
  FieldError,
} from "@/app/components/ui/glass";
import { Transaction } from "@/app/(main)/data/DataDashboard";
import { zodResolver } from "@hookform/resolvers/zod";
import { Dialog, VisuallyHidden } from "@radix-ui/themes";
import {
  ArrowLeft,
  FolderX,
  Pencil,
  ReceiptText,
  Trash2,
  Plus,
  DollarSign,
  Merge,
} from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { use, useCallback, useEffect, useState } from "react";
import { Controller, useForm } from "react-hook-form";
import z from "zod";

interface Category {
  id: string;
  name: string;
  type: string;
  budget: string | null;
}

interface CategoryData {
  category: Category;
  transactions: Transaction[];
  summary: {
    totalAmount: number;
    transactionCount: number;
    averageAmount: number;
    lastTransactionDate: string | null;
  };
}

const editSchema = z.object({
  name: z.string().min(1, "El nombre de la categoría es requerido"),
});

const budgetSchema = z
  .object({
    budgeted: z.boolean(),
    budget: z
      .number({ invalid_type_error: "Ingresa un número válido" })
      .nullish(),
  })
  .superRefine((val, ctx) => {
    if (val.budgeted && (val.budget == null || val.budget <= 0)) {
      ctx.addIssue({
        path: ["budget"],
        code: z.ZodIssueCode.custom,
        message: "El presupuesto debe ser mayor a 0",
      });
    }
  });

export default function CategoryPage(props: {
  params: Promise<{ id: string }>;
}) {
  const params = use(props.params);
  const router = useRouter();
  const [categoryData, setCategoryData] = useState<CategoryData | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [notFound, setNotFound] = useState(false);
  const { showToast } = useToast();
  const [isRenaming, setIsRenaming] = useState(false);
  const [isDeleting, setIsDeleting] = useState(false);
  const [isSavingBudget, setIsSavingBudget] = useState(false);
  const [showRenameDialog, setShowRenameDialog] = useState(false);
  const [showDeleteDialog, setShowDeleteDialog] = useState(false);
  const [showBudgetDialog, setShowBudgetDialog] = useState(false);
  const [showMergeDialog, setShowMergeDialog] = useState(false);
  const [isMerging, setIsMerging] = useState(false);
  const [mergeTargetId, setMergeTargetId] = useState("");
  const [mergeCandidates, setMergeCandidates] = useState<Category[] | null>(
    null,
  );
  const [transactionDialogOpen, setTransactionDialogOpen] = useState(false);
  const [selectedTransaction, setSelectedTransaction] =
    useState<Transaction | null>(null);

  useEffect(() => {
    fetch("api/create-user");
  }, []);

  const {
    control,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(editSchema),
    defaultValues: {
      name: "",
    },
  });

  const {
    control: budgetControl,
    handleSubmit: handleBudgetSubmit,
    reset: resetBudget,
    watch: watchBudget,
    formState: { errors: budgetErrors },
  } = useForm({
    resolver: zodResolver(budgetSchema),
    defaultValues: {
      budgeted: false,
      budget: null as number | null | undefined,
    },
  });

  const fetchCategoryData = useCallback(async () => {
    try {
      setIsLoading(true);
      setError(null);
      setNotFound(false);
      const response = await fetch(`/api/categories/${params.id}`);
      if (!response.ok) {
        if (response.status === 404) {
          setNotFound(true);
        } else {
          throw new Error("Error al obtener datos de la categoría");
        }
        return;
      }
      const data = await response.json();
      setCategoryData(data);
      reset({
        name: data.category.name,
      });
    } catch (err: unknown) {
      if (err instanceof Error) {
        setError(err.message || "Error al obtener datos de la categoría");
      } else {
        setError("Error al obtener datos de la categoría");
      }
    } finally {
      setIsLoading(false);
    }
  }, [params.id, reset]);

  useEffect(() => {
    fetchCategoryData();
  }, [fetchCategoryData]);

  const handleRename = () => {
    setShowRenameDialog(true);
  };

  const handleEditBudget = () => {
    const current = categoryData?.category.budget
      ? Number(categoryData.category.budget)
      : null;
    resetBudget({
      budgeted: current !== null && current > 0,
      budget: current,
    });
    setShowBudgetDialog(true);
  };

  const handleMerge = async () => {
    setMergeTargetId("");
    setMergeCandidates(null);
    setShowMergeDialog(true);

    try {
      const response = await fetch("/api/categories");
      if (!response.ok) throw new Error("Error al cargar las categorías");
      const data: Category[] = await response.json();
      // Only categories of the same type can absorb these transactions.
      setMergeCandidates(
        data.filter(
          (c) => c.id !== params.id && c.type === categoryData?.category.type,
        ),
      );
    } catch (err: unknown) {
      console.error(err);
      setMergeCandidates([]);
      showToast({
        title: "No se pudieron cargar las categorías",
        message: "Intenta de nuevo.",
        variant: "error",
      });
    }
  };

  const confirmMerge = async () => {
    if (!mergeTargetId) return;
    try {
      setIsMerging(true);
      const response = await fetch(`/api/categories/${params.id}/merge`, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
        },
        body: JSON.stringify({ targetCategoryId: mergeTargetId }),
      });

      const result = await response.json();
      if (!response.ok) {
        throw new Error(result.error ?? "Error al fusionar la categoría");
      }

      setShowMergeDialog(false);
      showToast({
        title: "Categorías fusionadas",
        message: `${result.movedTransactions} ${
          result.movedTransactions === 1 ? "transacción se movió" : "transacciones se movieron"
        } a ${result.targetCategory.name}.`,
        variant: "info",
      });
      router.push(`/categories/${mergeTargetId}`);
    } catch (err: unknown) {
      console.error(err);
      showToast({
        title: "No se pudo fusionar la categoría",
        message: err instanceof Error ? err.message : "Intenta de nuevo.",
        variant: "error",
      });
    } finally {
      setIsMerging(false);
    }
  };

  const handleDelete = () => {
    setShowDeleteDialog(true);
  };

  const onSubmitRename = async (data: { name: string }) => {
    try {
      setIsRenaming(true);
      // The PATCH route treats a missing budget as null, so carry the existing
      // budget through to avoid wiping it on a name-only save.
      const currentBudget = categoryData?.category.budget
        ? Number(categoryData.category.budget)
        : null;
      const response = await fetch(`/api/categories/${params.id}`, {
        method: "PATCH",
        headers: {
          "Content-Type": "application/json",
        },
        body: JSON.stringify({
          name: data.name,
          type: categoryData?.category.type,
          budget: currentBudget,
        }),
      });

      if (!response.ok) {
        throw new Error("Error al renombrar la categoría");
      }

      setShowRenameDialog(false);
      fetchCategoryData(); // Refresh data
    } catch (err: unknown) {
      console.error(err);
      showToast({
        title: "No se pudo actualizar la categoría",
        message: "Intenta de nuevo.",
        variant: "error",
      });
    } finally {
      setIsRenaming(false);
    }
  };

  const onSubmitBudget = async (data: {
    budgeted: boolean;
    budget?: number | null;
  }) => {
    try {
      setIsSavingBudget(true);
      const response = await fetch(`/api/categories/${params.id}`, {
        method: "PATCH",
        headers: {
          "Content-Type": "application/json",
        },
        body: JSON.stringify({
          name: categoryData?.category.name,
          type: categoryData?.category.type,
          budget: data.budgeted ? data.budget : null,
        }),
      });

      if (!response.ok) {
        throw new Error("Error al actualizar el presupuesto");
      }

      setShowBudgetDialog(false);
      fetchCategoryData(); // Refresh data
    } catch (err: unknown) {
      console.error(err);
      showToast({
        title: "No se pudo actualizar el presupuesto",
        message: "Intenta de nuevo.",
        variant: "error",
      });
    } finally {
      setIsSavingBudget(false);
    }
  };

  const confirmDelete = async () => {
    try {
      setIsDeleting(true);
      const response = await fetch(`/api/categories/${params.id}`, {
        method: "DELETE",
      });

      if (!response.ok) {
        const errorData = await response.json();
        throw new Error(errorData.error || "Error al eliminar la categoría");
      }

      setShowDeleteDialog(false);
      router.push("/categories"); // Redirect to categories list
    } catch (err: unknown) {
      console.error(err);
      showToast({
        title: "No se pudo eliminar la categoría",
        message:
          err instanceof Error && err.message
            ? err.message
            : "Intenta de nuevo.",
        variant: "error",
      });
    } finally {
      setIsDeleting(false);
    }
  };

  const getTypeLabel = (type: string) => {
    switch (type) {
      case "expense":
        return "Gasto";
      case "income":
        return "Ingreso";
      case "transfer":
        return "Transferencia";
      default:
        return type;
    }
  };

  if (isLoading && !categoryData) {
    return (
      <div role="status" aria-label="Cargando" className="w-full max-w-4xl mx-auto px-5 md:px-10 pt-6 md:pt-9 pb-32 min-h-screen">
        <Skeleton width="w-56 max-w-full" height="h-8" className="mt-12" />
        <Skeleton height="h-2.5" className="mt-8" />
        <TransactionListSkeleton />
      </div>
    );
  }

  const backLink = (
    <Link
      href="/categories"
      className="inline-flex items-center gap-2 min-h-11 text-[15px] font-medium text-ink-muted hover:text-ink transition-colors"
    >
      <ArrowLeft size={18} />
      Volver a Categorías
    </Link>
  );

  if (error) {
    return (
      <div className="w-full max-w-4xl mx-auto px-5 md:px-10 pt-6 md:pt-9 pb-32 min-h-screen">
        {backLink}
        <ErrorState
          title="No se pudo cargar la categoría"
          message="Revisa tu conexión e intenta de nuevo."
          onRetry={fetchCategoryData}
        />
      </div>
    );
  }

  if (notFound || !categoryData) {
    return (
      <div className="w-full max-w-4xl mx-auto px-5 md:px-10 pt-6 md:pt-9 pb-32 min-h-screen">
        {backLink}
        <EmptyState
          icon={<FolderX size={24} />}
          title="Categoría no encontrada"
          description="Esta categoría no existe o fue eliminada."
        />
      </div>
    );
  }

  const groupTransactionsByMonth = (transactions: Transaction[]) => {
    return transactions.reduce(
      (groups, transaction) => {
        const date = new Date(transaction.date);
        let monthKey = date.toLocaleDateString("es-MX", {
          month: "long",
          year: "numeric",
        });

        monthKey = monthKey.charAt(0).toUpperCase() + monthKey.slice(1);

        if (!groups[monthKey]) {
          groups[monthKey] = [];
        }
        groups[monthKey].push(transaction);
        return groups;
      },
      {} as Record<string, Transaction[]>,
    );
  };

  const { category, summary } = categoryData;
  const isExpense = category.type === "expense";
  const budget = category.budget ? Number(category.budget) : null;
  const hasBudget = isExpense && budget !== null && budget > 0;

  // Budget is monthly, so compare it against the current calendar month's
  // spend (matches the `spent` figure shown on the categories list cards),
  // not the all-time total.
  const now = new Date();
  const monthlySpent = categoryData.transactions.reduce((sum, t) => {
    const d = new Date(t.date);
    return d.getMonth() === now.getMonth() &&
      d.getFullYear() === now.getFullYear()
      ? sum + Number(t.amount)
      : sum;
  }, 0);

  const rawPct = hasBudget ? (monthlySpent / budget!) * 100 : 0;
  const tone = rawPct > 100 ? "over" : rawPct >= 75 ? "warn" : "accent";
  const remaining = hasBudget ? budget! - monthlySpent : 0;

  const stats = [
    { label: "Total", value: formatMXN(summary.totalAmount) },
    { label: "Promedio", value: formatMXN(summary.averageAmount, true) },
    {
      label: "Última",
      value: summary.lastTransactionDate
        ? new Date(summary.lastTransactionDate).toLocaleDateString("es-MX", {
            day: "numeric",
            month: "short",
            year: "numeric",
          })
        : "Ninguna",
    },
  ];

  return (
    <div className="w-full max-w-4xl mx-auto px-5 md:px-10 pt-6 md:pt-9 pb-32 min-h-screen">
      {backLink}

      <header className="flex flex-wrap items-center justify-between gap-x-4 gap-y-3 mt-1">
        <div className="min-w-0">
          <div className="flex items-center gap-3">
            <CategorySwatch name={category.name} />
            <h1 className="min-w-0 truncate text-[1.75rem] md:text-[2rem] font-bold tracking-[-0.02em] leading-tight">
              {category.name}
            </h1>
            <button
              onClick={handleRename}
              aria-label="Editar nombre"
              className="shrink-0 w-11 h-11 flex items-center justify-center text-ink-muted hover:text-ink hover:bg-surface rounded-lg transition-colors cursor-pointer"
            >
              <Pencil size={18} />
            </button>
          </div>
          <p className="text-ink-muted">
            {getTypeLabel(category.type)}, {summary.transactionCount}{" "}
            {summary.transactionCount === 1 ? "transacción" : "transacciones"}
          </p>
        </div>
        <div className="flex items-center gap-2.5">
          <GlassButton variant="secondary" onClick={handleMerge}>
            <Merge size={18} />
            Fusionar
          </GlassButton>
          <GlassButton variant="danger" onClick={handleDelete}>
            <Trash2 size={18} />
            Eliminar
          </GlassButton>
        </div>
      </header>

      {hasBudget && (
        <section aria-label="Presupuesto mensual" className="mt-8 tabular-nums">
          <div className="flex items-end justify-between gap-4 mb-3">
            <p className="text-lg sm:text-[1.375rem] text-ink-muted">
              {remaining >= 0 ? "Te quedan" : "Te pasaste por"}{" "}
              <strong
                className={`text-3xl font-bold tracking-[-0.02em] ${
                  tone === "over"
                    ? "text-expense"
                    : tone === "warn"
                      ? "text-warn"
                      : "text-accent"
                }`}
              >
                {formatMXN(Math.abs(remaining))}
              </strong>{" "}
              {remaining >= 0 ? "de" : "de los"} {formatMXN(budget!)} este mes
            </p>
            <GlassButton
              variant="ghost"
              onClick={handleEditBudget}
              aria-label="Editar presupuesto"
              className="-mr-4"
            >
              Editar
            </GlassButton>
          </div>
          <Meter
            value={monthlySpent}
            max={budget!}
            tone={tone}
            label="Presupuesto usado este mes"
          />
          <p className="mt-2 text-[15px] text-ink-subtle">
            Gastado este mes: {formatMXN(monthlySpent)}, {Math.round(rawPct)}%
          </p>
        </section>
      )}

      {isExpense && !hasBudget && (
        <div className="mt-6 flex flex-wrap items-center justify-between gap-3">
          <p className="text-ink-muted">Sin presupuesto mensual</p>
          <GlassButton variant="secondary" onClick={handleEditBudget}>
            <Plus size={18} />
            Definir presupuesto
          </GlassButton>
        </div>
      )}

      <dl className="mt-8 flex flex-wrap gap-x-12 gap-y-4 tabular-nums">
        {stats.map((stat) => (
          <div key={stat.label}>
            <dt className="text-sm text-ink-subtle">{stat.label}</dt>
            <dd className="text-lg font-semibold">{stat.value}</dd>
          </div>
        ))}
      </dl>

      <section className="mt-10">
        <SectionHeading>Transacciones</SectionHeading>
        {categoryData.transactions.length > 0 ? (
          Object.entries(
            groupTransactionsByMonth(categoryData.transactions),
          ).map(([month, monthTransactions]) => (
            <div key={month}>
              <TransactionGroupHeading
                title={month}
                detail={formatMXN(
                  monthTransactions.reduce(
                    (sum, transaction) => sum + Number(transaction.amount),
                    0,
                  ),
                )}
              />
              {monthTransactions.map((transaction) => (
                <TransactionCard
                  key={transaction.id}
                  description={transaction.description}
                  date={transaction.date}
                  amount={transaction.amount}
                  showCategory={false}
                  showDate
                  categoryName={transaction.categoryName}
                  type={transaction.type}
                  sourceAccountName={transaction.sourceAccountName}
                  targetAccountName={transaction.targetAccountName}
                  onClick={() => {
                    setSelectedTransaction(transaction);
                    setTransactionDialogOpen(true);
                  }}
                />
              ))}
            </div>
          ))
        ) : (
          <EmptyState
            icon={<ReceiptText size={24} />}
            title="Sin transacciones"
            description="Aún no hay transacciones en esta categoría."
          />
        )}
      </section>

      {/* Edit Name Dialog */}
      <Dialog.Root open={showRenameDialog} onOpenChange={setShowRenameDialog}>
        <Dialog.Content maxWidth="420px" className={glassDialogContent}>
          <VisuallyHidden>
            <Dialog.Title>Editar nombre</Dialog.Title>
          </VisuallyHidden>
          <GlassDialogShell
            title="Editar nombre"
            subtitle="Cambia el nombre de la categoría."
          >
            <form onSubmit={handleSubmit(onSubmitRename)} className="space-y-4">
              <div>
                <FieldLabel>Nombre</FieldLabel>
                <Controller
                  name="name"
                  control={control}
                  render={({ field }) => (
                    <GlassInput
                      {...field}
                      placeholder="Nombre de la categoría"
                    />
                  )}
                />
                <FieldError message={errors.name?.message} />
              </div>
              <div className="flex justify-end gap-2 pt-3">
                <GlassButton
                  type="button"
                  variant="secondary"
                  onClick={() => setShowRenameDialog(false)}
                >
                  Cancelar
                </GlassButton>
                <GlassButton
                  type="submit"
                  variant="primary"
                  disabled={isRenaming}
                >
                  {isRenaming ? "Guardando..." : "Guardar"}
                </GlassButton>
              </div>
            </form>
          </GlassDialogShell>
        </Dialog.Content>
      </Dialog.Root>

      {/* Budget Dialog */}
      <Dialog.Root open={showBudgetDialog} onOpenChange={setShowBudgetDialog}>
        <Dialog.Content maxWidth="420px" className={glassDialogContent}>
          <VisuallyHidden>
            <Dialog.Title>Presupuesto mensual</Dialog.Title>
          </VisuallyHidden>
          <GlassDialogShell
            title="Presupuesto mensual"
            subtitle="Define o desactiva el presupuesto de esta categoría."
          >
            <form
              onSubmit={handleBudgetSubmit(onSubmitBudget)}
              className="space-y-4"
            >
              <div>
                <FieldLabel>Presupuesto mensual (MXN)</FieldLabel>
                <div className="flex items-center gap-3">
                  <Controller
                    name="budgeted"
                    control={budgetControl}
                    render={({ field }) => (
                      <GlassSwitch
                        label="Activar presupuesto"
                        checked={field.value}
                        onChange={field.onChange}
                      />
                    )}
                  />
                  <Controller
                    name="budget"
                    control={budgetControl}
                    render={({ field }) => (
                      <div
                        className={`flex-1 transition-opacity ${
                          watchBudget("budgeted") ? "" : "opacity-40"
                        }`}
                      >
                        <GlassInput
                          leadingIcon={<DollarSign size={16} />}
                          type="number"
                          min="0"
                          step="1"
                          placeholder="0"
                          disabled={!watchBudget("budgeted")}
                          className="tabular-nums"
                          value={field.value ?? ""}
                          onChange={(e) =>
                            field.onChange(
                              e.target.value === ""
                                ? null
                                : Number(e.target.value),
                            )
                          }
                        />
                      </div>
                    )}
                  />
                </div>
                <FieldError message={budgetErrors.budget?.message} />
                <p className="text-xs text-ink-faint mt-2">
                  Desactiva el interruptor para quitar el presupuesto de esta
                  categoría.
                </p>
              </div>
              <div className="flex justify-end gap-2 pt-3">
                <GlassButton
                  type="button"
                  variant="secondary"
                  onClick={() => setShowBudgetDialog(false)}
                >
                  Cancelar
                </GlassButton>
                <GlassButton
                  type="submit"
                  variant="primary"
                  disabled={isSavingBudget}
                >
                  {isSavingBudget ? "Guardando..." : "Guardar"}
                </GlassButton>
              </div>
            </form>
          </GlassDialogShell>
        </Dialog.Content>
      </Dialog.Root>

      {/* Delete Confirmation Dialog */}
      <Dialog.Root open={showDeleteDialog} onOpenChange={setShowDeleteDialog}>
        <Dialog.Content maxWidth="420px" className={glassDialogContent}>
          <VisuallyHidden>
            <Dialog.Title>Eliminar categoría</Dialog.Title>
          </VisuallyHidden>
          <GlassDialogShell
            title="Eliminar categoría"
            subtitle="Esta acción no se puede deshacer."
          >
            <div className="space-y-4">
              <p className="text-sm text-ink-muted">
                ¿Estás seguro de que deseas eliminar &quot;{category.name}
                &quot;?
              </p>
              {summary.transactionCount > 0 && (
                <div className="rounded-lg border border-expense-border bg-expense-soft px-3 py-2.5">
                  <p className="text-xs text-expense">
                    Esta categoría tiene {summary.transactionCount}{" "}
                    transacciones. No puedes eliminar una categoría con
                    transacciones existentes.
                  </p>
                </div>
              )}
              <div className="flex justify-end gap-2 pt-3">
                <GlassButton
                  type="button"
                  variant="secondary"
                  onClick={() => setShowDeleteDialog(false)}
                >
                  Cancelar
                </GlassButton>
                <GlassButton
                  variant="danger"
                  disabled={isDeleting || summary.transactionCount > 0}
                  onClick={confirmDelete}
                >
                  {isDeleting ? "Eliminando..." : "Eliminar"}
                </GlassButton>
              </div>
            </div>
          </GlassDialogShell>
        </Dialog.Content>
      </Dialog.Root>

      {/* Merge Category Dialog */}
      <Dialog.Root open={showMergeDialog} onOpenChange={setShowMergeDialog}>
        <Dialog.Content maxWidth="420px" className={glassDialogContent}>
          <VisuallyHidden>
            <Dialog.Title>Fusionar categoría</Dialog.Title>
          </VisuallyHidden>
          <GlassDialogShell
            title="Fusionar categoría"
            subtitle={`Mueve las transacciones de ${category.name} a otra categoría.`}
          >
            <div className="space-y-4">
              <div>
                <FieldLabel>Categoría destino</FieldLabel>
                <GlassSelect
                  aria-label="Categoría destino"
                  value={mergeTargetId}
                  onChange={(e) => setMergeTargetId(e.target.value)}
                  disabled={mergeCandidates === null || isMerging}
                >
                  <option value="">
                    {mergeCandidates === null
                      ? "Cargando categorías..."
                      : "Selecciona una categoría"}
                  </option>
                  {(mergeCandidates ?? []).map((c) => (
                    <option key={c.id} value={c.id}>
                      {c.name}
                    </option>
                  ))}
                </GlassSelect>
                {mergeCandidates !== null && mergeCandidates.length === 0 && (
                  <FieldError message="No hay otras categorías del mismo tipo para fusionar." />
                )}
              </div>

              <p className="text-xs text-ink-subtle">
                {summary.transactionCount}{" "}
                {summary.transactionCount === 1
                  ? "transacción se moverá"
                  : "transacciones se moverán"}{" "}
                a la categoría destino y <strong>{category.name}</strong> se
                eliminará. Esta acción no se puede deshacer.
              </p>

              <div className="flex justify-end gap-2 pt-3">
                <GlassButton
                  type="button"
                  variant="secondary"
                  onClick={() => setShowMergeDialog(false)}
                  disabled={isMerging}
                >
                  Cancelar
                </GlassButton>
                <GlassButton
                  variant="primary"
                  disabled={!mergeTargetId || isMerging}
                  onClick={confirmMerge}
                >
                  {isMerging ? "Fusionando..." : "Fusionar"}
                </GlassButton>
              </div>
            </div>
          </GlassDialogShell>
        </Dialog.Content>
      </Dialog.Root>

      {/* Edit Transaction Dialog */}
      {selectedTransaction && (
        <TransactionDialog
          open={transactionDialogOpen}
          onOpenChange={setTransactionDialogOpen}
          transaction={selectedTransaction}
          onUpdate={() => {
            setTransactionDialogOpen(false);
            fetchCategoryData();
          }}
          onDelete={() => {
            setTransactionDialogOpen(false);
            fetchCategoryData();
          }}
        />
      )}
    </div>
  );
}
