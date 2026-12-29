"use client";

import { Tabs } from "@radix-ui/themes";
import {
  AlertCircle,
  Loader2,
  Plus,
  ReceiptText,
  SearchX,
  Upload,
  Wallet,
} from "lucide-react";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { useCallback, useEffect, useRef, useState } from "react";
import AccountsList from "@/app/components/AccountsList";
import { AddButton } from "@/app/components/AddButton";
import { useToast } from "@/app/components/GenericToast";
import GoalsList from "@/app/components/GoalsList";
import NewAccountDialog from "@/app/components/NewAccountDialog";
import NewTransactionDialog from "@/app/components/NewTransactionDialog";
import TransactionCard, {
  TransactionGroupHeading,
} from "@/app/components/TransactionCard";
import TransactionDialog from "@/app/components/TransactionDialog";
import TransactionFilters, {
  hasAnyFilter,
  type ActiveFilters,
} from "@/app/components/TransactionFilters";
import UploadStatementDialog from "@/app/components/UploadStatementDialog";
import { GlassButton, UnderlineTabs } from "@/app/components/ui/glass";
import { EmptyState } from "@/app/components/ui/states";
import { formatMXN } from "@/lib/format";
import { Goal } from "@/lib/services/goals";

export interface Transaction {
  id: string;
  description: string | null;
  date: Date;
  amount: string;
  categoryName: string | null;
  type: string;
  sourceAccountName: string | null;
  targetAccountName: string | null;
  sourceAccountId: string | null;
  targetAccountId?: string | null;
}

export interface Account {
  id: string;
  name: string;
  balance: number;
}

interface Statement {
  id: string;
  userId: string | null;
  originalFileName: string;
  extractedText: string | null;
  status: "uploaded" | "processing" | "ready" | "error" | null;
  createdAt: Date | null;
  updatedAt: Date | null;
}

export interface Category {
  id: string;
  name: string;
  type: string;
}

type TabValue = "transactions" | "goals" | "accounts";

const TAB_OPTIONS: { value: TabValue; label: string }[] = [
  { value: "transactions", label: "Transacciones" },
  { value: "goals", label: "Metas" },
  { value: "accounts", label: "Cuentas" },
];

export default function DataDashboard({
  transactions,
  accounts,
  goals,
  unverifiedTransactions,
  pendingStatements: pending,
  categories,
  currentPage,
  totalPages,
  totalCount,
  activeFilters,
}: {
  transactions: Transaction[];
  accounts: Account[];
  goals: Goal[];
  unverifiedTransactions: Transaction[];
  pendingStatements: Statement[];
  categories: Category[];
  currentPage: number;
  totalPages: number;
  totalCount: number;
  activeFilters: ActiveFilters;
}) {
  const router = useRouter();
  const searchParams = useSearchParams();

  const [dialogOpen, setNewTransactionDialogOpen] = useState(false);
  const [statementDialogOpen, setStatementDialogOpen] = useState(false);
  const [accountDialogOpen, setAccountDialogOpen] = useState(false);
  const [goalDialogOpen, setGoalDialogOpen] = useState(false);
  const [transactionDialogOpen, setTransactionDialogOpen] = useState(false);
  const [selectedTransaction, setSelectedTransaction] =
    useState<Transaction | null>(null);
  const [pendingStatements, setPendingStatements] =
    useState<Statement[]>(pending);
  const [processingStatement, setProcessingStatement] = useState(false);
  const pollErrorNotified = useRef(false);
  const { showToast } = useToast();

  const activeTab = (searchParams.get("tab") || "transactions") as TabValue;

  /* const summaryStats = useMemo(() => {
    const income = transactions
      .filter((t) => t.type === "income")
      .reduce((sum, t) => sum + Number(t.amount), 0);
    const expense = transactions
      .filter((t) => t.type === "expense")
      .reduce((sum, t) => sum + Number(t.amount), 0);
    return { income, expense };
  }, [transactions]); */

  const createQueryString = useCallback(
    (name: string, value: string) => {
      const params = new URLSearchParams(searchParams.toString());
      params.set(name, value);
      return params.toString();
    },
    [searchParams]
  );

  const fetchPendingStatements = useCallback(async () => {
    try {
      const response = await fetch("/api/pending-statements");
      if (!response.ok) throw new Error("Failed to pending statements");
      const data = await response.json();
      if (processingStatement && data.length == 0) {
        showToast({
          title: "Estado de cuenta procesado con éxito",
          message: "",
          variant: "success",
        });
        setProcessingStatement(false);
        router.refresh();
      }
      setPendingStatements(data);
      pollErrorNotified.current = false;
    } catch (error) {
      console.error("Error fetching pending statements:", error);
      if (processingStatement && !pollErrorNotified.current) {
        pollErrorNotified.current = true;
        showToast({
          title: "No se pudo verificar el estado de cuenta",
          message: "Seguiremos intentando en unos segundos.",
          variant: "warning",
        });
      }
    }
  }, [processingStatement, router, showToast]);

  useEffect(() => {
    // Keep polling while a statement is queued *or* while an upload we just
    // triggered hasn't shown up yet — otherwise a freshly uploaded statement
    // never refreshes the page on its own.
    if (pendingStatements.length === 0 && !processingStatement) return;
    const intervalId = setInterval(() => {
      fetchPendingStatements();
    }, 3000);
    return () => clearInterval(intervalId);
  }, [pendingStatements.length, processingStatement, fetchPendingStatements]);

  useEffect(() => {
    fetch("api/create-user");
  }, []);

  const handleAddTransaction = () => {
    setNewTransactionDialogOpen(false);
  };

  const groupTransactionsByDay = (transactions: Transaction[]) => {
    return transactions.reduce((groups, transaction) => {
      const date = new Date(transaction.date);
      // Dates are stored as the wall-clock date the user (or the statement
      // parser) entered, anchored to UTC. Formatting in the browser's timezone
      // would push anything before 06:00 into the previous day.
      let dayKey = date.toLocaleDateString("es-MX", {
        weekday: "long",
        month: "long",
        day: "numeric",
        timeZone: "UTC",
      });
      dayKey = dayKey.charAt(0).toUpperCase() + dayKey.slice(1);
      if (!groups[dayKey]) groups[dayKey] = [];
      groups[dayKey].push(transaction);
      return groups;
    }, {} as Record<string, Transaction[]>);
  };

  const closeAccountDialog = useCallback(() => {
    setAccountDialogOpen(false);
  }, []);

  // A day's total is only true when every movement of that day is on screen.
  const isWholeDay = (index: number, count: number) => {
    const sort = activeFilters.sort || "date_desc";
    if (hasAnyFilter(activeFilters) || !sort.startsWith("date")) return false;
    if (index === 0 && currentPage > 1) return false;
    if (index === count - 1 && currentPage < totalPages) return false;
    return true;
  };

  const spentLabel = (dayTransactions: Transaction[]) => {
    const spent = dayTransactions
      .filter((t) => t.type === "expense")
      .reduce((sum, t) => sum + Number(t.amount), 0);
    return spent > 0 ? `Gastaste ${formatMXN(spent, true)}` : undefined;
  };

  const goToPage = (page: number) => {
    const params = new URLSearchParams(searchParams.toString());
    params.set("page", String(page));
    router.push(`?${params.toString()}`);
  };

  return (
    <div className="w-full max-w-6xl mx-auto px-5 md:px-10 lg:px-16 pt-6 md:pt-9 pb-32 min-h-screen">
      <main>
        <div>
          <header className="flex flex-wrap items-center justify-between gap-x-4 gap-y-3 min-h-11 mb-3">
            <h1 className="text-[1.75rem] md:text-[2rem] font-bold tracking-[-0.02em] leading-tight">
              Datos
            </h1>
            <div className="flex flex-wrap gap-2.5">
              {activeTab === "transactions" && (
                <>
                  <GlassButton
                    variant="secondary"
                    onClick={() => setStatementDialogOpen(true)}
                  >
                    <Upload size={18} />
                    <span>
                      Subir estado
                      <span className="hidden sm:inline"> de cuenta</span>
                    </span>
                  </GlassButton>
                  <AddButton
                    label="Agregar"
                    onClick={() => setNewTransactionDialogOpen(true)}
                  />
                </>
              )}
              {activeTab === "goals" && (
                <AddButton
                  label="Nueva meta"
                  onClick={() => setGoalDialogOpen(true)}
                />
              )}
              {activeTab === "accounts" && (
                <AddButton
                  label="Nueva cuenta"
                  onClick={() => setAccountDialogOpen(true)}
                />
              )}
            </div>
          </header>

          <div className="mb-5">
            <UnderlineTabs
              value={activeTab}
              onChange={(v) => router.push(`?${createQueryString("tab", v)}`)}
              options={TAB_OPTIONS}
            />
          </div>

          {/* Tabs content — Radix used only for accessible panel semantics */}
          <Tabs.Root value={activeTab}>
            <Tabs.Content value="goals">
              <GoalsList
                goals={goals}
                isCreating={goalDialogOpen}
                onCreatingChange={setGoalDialogOpen}
              />
            </Tabs.Content>

            <Tabs.Content value="accounts">
              {accounts.length === 0 ? (
                <EmptyState
                  icon={<Wallet size={24} />}
                  title="No hay cuentas"
                  description="Agrega tu primera cuenta para registrar transacciones y saldos."
                />
              ) : (
                <AccountsList
                  accounts={accounts}
                  onAccountUpdated={closeAccountDialog}
                />
              )}
            </Tabs.Content>

            <Tabs.Content value="transactions">
              {pendingStatements.length > 0 && (
                <div
                  role="status"
                  className="flex items-center gap-3 min-h-12 bg-surface rounded-lg px-4 py-2.5 mb-3"
                >
                  <Loader2 size={20} className="text-accent animate-spin shrink-0" />
                  <span className="font-medium">
                    Procesando estado de cuenta
                  </span>
                </div>
              )}

              {unverifiedTransactions.length > 0 && (
                <Link
                  href="/data/review"
                  className="flex items-center gap-3 min-h-12 bg-surface rounded-lg px-4 py-2.5 mb-4 hover:bg-surface-strong transition-colors"
                >
                  <AlertCircle size={20} className="text-accent shrink-0" />
                  <span className="flex-1 min-w-0">
                    <span className="font-semibold">
                      {unverifiedTransactions.length}{" "}
                      {unverifiedTransactions.length !== 1
                        ? "transacciones"
                        : "transacción"}{" "}
                      sin clasificar
                    </span>{" "}
                    <span className="hidden sm:inline text-ink-muted">
                      de tus estados de cuenta
                    </span>
                  </span>
                  <span className="font-semibold text-accent">Revisar</span>
                </Link>
              )}

              <TransactionFilters
                categories={categories}
                accounts={accounts}
                activeFilters={activeFilters}
              />

              <div>
                {transactions.length === 0 ? (
                  hasAnyFilter(activeFilters) ? (
                    <EmptyState
                      icon={<SearchX size={24} />}
                      title="Sin resultados"
                      description="No se encontraron transacciones con los filtros seleccionados."
                      className="mt-3"
                      action={
                        <GlassButton
                          variant="secondary"
                          onClick={() => {
                            const params = new URLSearchParams();
                            const tab = searchParams.get("tab");
                            if (tab) params.set("tab", tab);
                            router.push(`?${params.toString()}`);
                          }}
                        >
                          Limpiar filtros
                        </GlassButton>
                      }
                    />
                  ) : (
                    <EmptyState
                      icon={<ReceiptText size={24} />}
                      title="Aún no hay transacciones"
                      description="Registra tu primera transacción o sube un estado de cuenta."
                      className="mt-3"
                      action={
                        <GlassButton
                          onClick={() => setNewTransactionDialogOpen(true)}
                        >
                          <Plus size={16} />
                          Nueva transacción
                        </GlassButton>
                      }
                    />
                  )
                ) : (
                  Object.entries(groupTransactionsByDay(transactions)).map(
                    ([day, dayTransactions], index, days) => (
                      <section key={day}>
                        <TransactionGroupHeading
                          title={day}
                          detail={
                            isWholeDay(index, days.length)
                              ? spentLabel(dayTransactions)
                              : undefined
                          }
                        />
                        {dayTransactions.map((transaction) => (
                          <TransactionCard
                            key={transaction.id}
                            description={transaction.description}
                            date={transaction.date}
                            amount={transaction.amount}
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
                      </section>
                    )
                  )
                )}
              </div>

              {/* Pagination */}
              {totalCount > 0 && (
                <nav
                  aria-label="Páginas"
                  className="mt-6 flex flex-wrap items-center justify-between gap-3"
                >
                  <p className="text-sm text-ink-subtle tabular-nums">
                    {transactions.length} de {totalCount} transacciones
                  </p>
                  {totalPages > 1 && (
                    <div className="flex items-center gap-3">
                      <GlassButton
                        variant="secondary"
                        disabled={currentPage <= 1}
                        onClick={() => goToPage(currentPage - 1)}
                      >
                        Anterior
                      </GlassButton>
                      <span className="text-sm text-ink-muted tabular-nums">
                        {currentPage} de {totalPages}
                      </span>
                      <GlassButton
                        variant="secondary"
                        disabled={currentPage >= totalPages}
                        onClick={() => goToPage(currentPage + 1)}
                      >
                        Siguiente
                      </GlassButton>
                    </div>
                  )}
                </nav>
              )}
            </Tabs.Content>
          </Tabs.Root>
        </div>
      </main>

      <NewTransactionDialog
        open={dialogOpen}
        onOpenChange={setNewTransactionDialogOpen}
        onAddTransaction={handleAddTransaction}
      />

      <NewAccountDialog
        open={accountDialogOpen}
        onOpenChange={setAccountDialogOpen}
        onAccountAdded={closeAccountDialog}
      />

      <UploadStatementDialog
        open={statementDialogOpen}
        onOpenChange={setStatementDialogOpen}
        onStatementUpload={() => {
          setProcessingStatement(true);
          fetchPendingStatements();
        }}
      />

      {selectedTransaction && (
        <TransactionDialog
          open={transactionDialogOpen}
          onOpenChange={setTransactionDialogOpen}
          transaction={selectedTransaction}
          onUpdate={() => setTransactionDialogOpen(false)}
          onDelete={() => setTransactionDialogOpen(false)}
        />
      )}
    </div>
  );
}
