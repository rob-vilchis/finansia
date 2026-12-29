"use client";

import { useState, useCallback, useEffect } from "react";
import { useRouter } from "next/navigation";
import Link from "next/link";
import { ArrowLeft, CheckCircle2 } from "lucide-react";
import TransactionCard, {
  TransactionGroupHeading,
} from "@/app/components/TransactionCard";
import TransactionDialog from "@/app/components/TransactionDialog";
import { EmptyState } from "@/app/components/ui/states";
import { Transaction } from "../DataDashboard";

interface ReviewPageClientProps {
  initialTransactions: Transaction[];
}

export default function ReviewPageClient({
  initialTransactions,
}: ReviewPageClientProps) {
  const router = useRouter();
  const [transactionDialogOpen, setTransactionDialogOpen] = useState(false);
  const [selectedTransaction, setSelectedTransaction] =
    useState<Transaction | null>(null);
  const [transactions, setTransactions] =
    useState<Transaction[]>(initialTransactions);

  // Sync state with server data when props change (after router.refresh())
  useEffect(() => {
    setTransactions(initialTransactions);
  }, [initialTransactions]);

  const handleRefresh = useCallback(() => {
    // Refresh the page data by revalidating the server component
    // The server component will re-fetch and pass new data via props
    router.refresh();
  }, [router]);

  const groupTransactionsByDay = (transactions: Transaction[]) => {
    return transactions.reduce(
      (groups, transaction) => {
        const date = new Date(transaction.date);
        let dayKey = date.toLocaleDateString("es-MX", {
          weekday: "long",
          month: "long",
          day: "numeric",
          // Imported dates are UTC-anchored wall clock — see DataDashboard.
          timeZone: "UTC",
        });

        dayKey = dayKey.charAt(0).toUpperCase() + dayKey.slice(1);

        if (!groups[dayKey]) {
          groups[dayKey] = [];
        }
        groups[dayKey].push(transaction);
        return groups;
      },
      {} as Record<string, Transaction[]>,
    );
  };

  return (
    <div className="w-full max-w-6xl mx-auto px-5 md:px-10 lg:px-16 pt-6 md:pt-9 pb-32 min-h-screen">
      <main>
        <Link
          href="/data"
          className="inline-flex items-center gap-2 min-h-11 text-[15px] font-medium text-ink-muted hover:text-ink transition-colors"
        >
          <ArrowLeft size={18} />
          Volver a Datos
        </Link>
        <h1 className="text-[1.75rem] md:text-[2rem] font-bold tracking-[-0.02em] leading-tight mt-1">
          Revisar transacciones
        </h1>

        {transactions.length === 0 ? (
          <EmptyState
            icon={<CheckCircle2 size={24} />}
            title="No hay transacciones pendientes"
            description="Todas las transacciones han sido revisadas."
          />
        ) : (
          <>
            <p className="mt-2 max-w-[65ch] text-ink-muted text-pretty">
              {transactions.length === 1
                ? "Esta transacción no se pudo clasificar automáticamente. Ábrela para asignarle una categoría."
                : `Estas ${transactions.length} transacciones no se pudieron clasificar automáticamente. Ábrelas para asignarles una categoría.`}
            </p>
            {Object.entries(groupTransactionsByDay(transactions)).map(
              ([day, dayTransactions]) => (
                <section key={day}>
                  <TransactionGroupHeading title={day} />
                  {dayTransactions.map((transaction) => (
                    <TransactionCard
                      key={transaction.id}
                      description={transaction.description}
                      date={transaction.date}
                      showCategory={false}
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
              ),
            )}
          </>
        )}
      </main>

      {selectedTransaction && (
        <TransactionDialog
          open={transactionDialogOpen}
          onOpenChange={setTransactionDialogOpen}
          transaction={{
            id: selectedTransaction.id,
            description: selectedTransaction.description,
            date: selectedTransaction.date,
            type: selectedTransaction.type,
            amount: selectedTransaction.amount,
            categoryName: selectedTransaction.categoryName || null,
            sourceAccountId: selectedTransaction.sourceAccountId,
            targetAccountId: selectedTransaction.targetAccountId,
          }}
          onUpdate={() => {
            setTransactionDialogOpen(false);
            handleRefresh();
          }}
          onDelete={() => {
            setTransactionDialogOpen(false);
            handleRefresh();
          }}
        />
      )}
    </div>
  );
}
