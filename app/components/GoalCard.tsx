"use client";

import { Goal } from "@/lib/services/goals";
import { formatMXN } from "@/lib/format";
import { Meter } from "./ui/glass";

interface GoalCardProps {
  goal: Goal;
  onEdit: (goal: Goal | null) => void;
}

function formatDate(date: Date | string): string {
  // Target dates are calendar days: read them in UTC so they don't shift.
  return new Date(date).toLocaleDateString("es-MX", {
    day: "numeric",
    month: "short",
    year: "numeric",
    timeZone: "UTC",
  });
}

export default function GoalCard({ goal, onEdit }: GoalCardProps) {
  const current = Number(goal.currentAmount);
  const target = Number(goal.targetAmount);

  return (
    <button
      type="button"
      onClick={() => onEdit(goal)}
      className="block w-full py-3 text-left rounded-lg hover:bg-surface transition-colors cursor-pointer"
    >
      <span className="flex flex-wrap items-baseline justify-between gap-x-4 mb-2">
        <span className="font-medium">{goal.name}</span>
        <span className="tabular-nums">
          {formatMXN(current)}{" "}
          <span className="text-ink-subtle">de {formatMXN(target)}</span>
        </span>
      </span>
      <Meter value={current} max={target} label={`Avance de ${goal.name}`} />
      {goal.targetDate && (
        <span className="block mt-1.5 text-sm text-ink-subtle">
          Para el {formatDate(goal.targetDate)}
        </span>
      )}
    </button>
  );
}
