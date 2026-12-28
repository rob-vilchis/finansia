"use client";

import { deleteGoal, Goal } from "@/lib/services/goals";
import { useState } from "react";
import { Plus, Target } from "lucide-react";
import { useToast } from "./GenericToast";
import GoalCard from "./GoalCard";
import GoalDialog from "./GoalDialog";
import NewGoalDialog from "./NewGoalDialog";
import { GlassButton } from "./ui/glass";
import { EmptyState } from "./ui/states";

export default function GoalsList({
  goals,
  isCreating,
  onCreatingChange,
}: {
  goals: Goal[];
  isCreating: boolean;
  onCreatingChange: (open: boolean) => void;
}) {
  const [editingGoal, setEditingGoal] = useState<Goal | null>(null);
  const { showToast } = useToast();

  const handleDelete = async (id: string) => {
    try {
      await deleteGoal(id);
      showToast({
        title: "Meta eliminada con éxito",
        message: "",
        variant: "success",
      });
    } catch (err) {
      console.error("Failed to delete goal:", err);
      // You might want to show an error message to the user here
      showToast({
        title: "Ocurrió un error",
        message: "",
        variant: "error",
      });
    }
  };

  return (
    <div className="max-w-2xl">
      <div>
        {goals.length > 0 ? (
          <div className="space-y-2">
            {goals.map((goal, i) => (
              <GoalCard key={i} goal={goal} onEdit={setEditingGoal} />
            ))}
          </div>
        ) : (
          <EmptyState
            icon={<Target size={24} />}
            title="Aún no tienes metas"
            description="Registra tus metas financieras a corto, mediano y largo plazo. Cada meta tiene una cuenta asociada."
            action={
              <GlassButton
                onClick={() => onCreatingChange(true)}
              >
                <Plus size={16} />
                Crear meta
              </GlassButton>
            }
          />
        )}
        {editingGoal && (
          <GoalDialog
            open={!!editingGoal}
            onOpenChange={(open) => !open && setEditingGoal(null)}
            goal={editingGoal}
            onDelete={handleDelete}
            onGoalUpdated={() =>
              showToast({
                title: "Meta actualizada con éxito",
                message: "",
                variant: "info",
              })
            } // TODO: refech
          />
        )}
      </div>

      <NewGoalDialog
        open={isCreating}
        onOpenChange={onCreatingChange}
        onGoalAdded={() =>
          showToast({
            title: "Meta agregada con éxito",
            message: "",
            variant: "success",
          })
        } // TODO: refetch
      />
    </div>
  );
}
