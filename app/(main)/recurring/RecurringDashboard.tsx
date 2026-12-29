"use client";

import { Dialog, VisuallyHidden } from "@radix-ui/themes";
import { Repeat } from "lucide-react";
import { useState } from "react";
import { useRouter } from "next/navigation";
import {
  deleteRecurringTransactionAction,
  toggleRecurringTransactionAction,
} from "@/app/actions/recurringTransactions";
import { AddButton } from "@/app/components/AddButton";
import { useToast } from "@/app/components/GenericToast";
import RecurringTransactionCard from "@/app/components/RecurringTransactionCard";
import RecurringTransactionDialog from "@/app/components/RecurringTransactionDialog";
import {
  GlassButton,
  GlassDialogShell,
  glassDialogContent,
} from "@/app/components/ui/glass";
import { EmptyState } from "@/app/components/ui/states";

interface RecurringTransactionRow {
  id: string;
  description: string;
  amount: string;
  type: string;
  frequency: string;
  startDate: string;
  endDate: string | null;
  nextRunDate: string;
  isActive: boolean;
  categoryName: string | null;
  categoryId: string | null;
  sourceAccountId: string | null;
  targetAccountId: string | null;
  sourceAccountName: string | null;
  targetAccountName: string | null;
  createdAt: Date | null;
}

interface AccountOption {
  id: string;
  name: string;
  type: string | null;
}

interface CategoryOption {
  id: string;
  name: string;
  type: string;
}

export default function RecurringDashboard({
  recurringTransactions,
  accounts,
  categories,
}: {
  recurringTransactions: RecurringTransactionRow[];
  accounts: AccountOption[];
  categories: CategoryOption[];
}) {
  const [showCreateDialog, setShowCreateDialog] = useState(false);
  const [editingTransaction, setEditingTransaction] =
    useState<RecurringTransactionRow | null>(null);
  const [showDeleteConfirm, setShowDeleteConfirm] = useState<string | null>(
    null,
  );
  const router = useRouter();
  const { showToast } = useToast();

  const handleToggle = async (id: string, currentActive: boolean) => {
    const result = await toggleRecurringTransactionAction(id, !currentActive);
    if (result.success) {
      showToast({
        title: result.message,
        message: "",
        variant: "info",
      });
      router.refresh();
    } else {
      showToast({
        title: "Error",
        message: result.message,
        variant: "error",
      });
    }
  };

  const handleDelete = async (id: string) => {
    const result = await deleteRecurringTransactionAction(id);
    setShowDeleteConfirm(null);
    setEditingTransaction(null);
    if (result.success) {
      showToast({
        title: result.message,
        message: "",
        variant: "info",
      });
      router.refresh();
    } else {
      showToast({
        title: "Error",
        message: result.message,
        variant: "error",
      });
    }
  };

  return (
    <div className="w-full max-w-6xl mx-auto px-5 md:px-10 lg:px-16 pt-6 md:pt-9 pb-32 min-h-screen">
      <header className="flex flex-wrap items-center justify-between gap-x-4 gap-y-3 mb-1">
        <h1 className="text-[1.75rem] md:text-[2rem] font-bold tracking-[-0.02em] leading-tight">
          Recurrentes
        </h1>
        <AddButton label="Nueva" onClick={() => setShowCreateDialog(true)} />
      </header>
      <p className="text-ink-muted mb-5">
        Pagos y cobros que se registran solos en su fecha.
      </p>

      {recurringTransactions.length === 0 ? (
        <EmptyState
          icon={<Repeat size={24} />}
          title="No hay transacciones recurrentes"
          description="Crea la primera para automatizar tus pagos e ingresos."
        />
      ) : (
        <div className="border-t border-edge-soft">
          {recurringTransactions.map((rt) => (
            <RecurringTransactionCard
              key={rt.id}
              {...rt}
              onOpen={() => setEditingTransaction(rt)}
              onToggle={handleToggle}
            />
          ))}
        </div>
      )}

      {/* Create Dialog */}
      <RecurringTransactionDialog
        open={showCreateDialog}
        onOpenChange={setShowCreateDialog}
        accounts={accounts}
        categories={categories}
        onSuccess={() => {
          setShowCreateDialog(false);
          router.refresh();
        }}
      />

      {/* Edit Dialog */}
      {editingTransaction && (
        <RecurringTransactionDialog
          open={!!editingTransaction}
          onOpenChange={(open) => {
            if (!open) setEditingTransaction(null);
          }}
          accounts={accounts}
          categories={categories}
          editingTransaction={editingTransaction}
          onSuccess={() => {
            setEditingTransaction(null);
            router.refresh();
          }}
          deleteRecurringTransaction={setShowDeleteConfirm}
        />
      )}

      {/* Delete Confirmation */}
      <Dialog.Root
        open={!!showDeleteConfirm}
        onOpenChange={(open) => {
          if (!open) setShowDeleteConfirm(null);
        }}
      >
        <Dialog.Content maxWidth="420px" className={glassDialogContent}>
          <VisuallyHidden>
            <Dialog.Title>Eliminar transacción recurrente</Dialog.Title>
          </VisuallyHidden>
          <GlassDialogShell title="Eliminar transacción recurrente">
            <p className="text-ink-muted mb-6">
              Esta acción no se puede deshacer. Las transacciones ya creadas no
              se eliminarán.
            </p>
            <div className="flex justify-end gap-2">
              <GlassButton
                variant="secondary"
                onClick={() => setShowDeleteConfirm(null)}
              >
                Cancelar
              </GlassButton>
              <GlassButton
                variant="danger"
                onClick={() =>
                  showDeleteConfirm && handleDelete(showDeleteConfirm)
                }
              >
                Eliminar
              </GlassButton>
            </div>
          </GlassDialogShell>
        </Dialog.Content>
      </Dialog.Root>
    </div>
  );
}
