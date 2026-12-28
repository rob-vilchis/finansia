"use client";

import { Plus } from "lucide-react";
import { GlassButton } from "./ui/glass";

export const AddButton = ({
  onClick,
  label,
}: {
  onClick: () => void;
  label: string;
}) => (
  <GlassButton onClick={onClick}>
    <Plus size={18} strokeWidth={2.25} />
    {label}
  </GlassButton>
);
