"use client";

import { Plus } from "lucide-react";
import { GlassButton } from "./ui/glass";

export const AddButton = ({
  onClick,
  label,
  compact = false,
}: {
  onClick: () => void;
  label: string;
  /** Only the icon on phones, for headers that are already full. */
  compact?: boolean;
}) => (
  <GlassButton onClick={onClick}>
    <Plus size={18} strokeWidth={2.25} />
    <span className={compact ? "sr-only sm:not-sr-only" : undefined}>{label}</span>
  </GlassButton>
);
