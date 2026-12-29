"use client";

import { ChevronLeft, ChevronRight } from "lucide-react";

const buttonStyles = `flex items-center justify-center w-11 h-11 rounded-lg text-ink-muted
  hover:text-ink hover:bg-surface transition-colors cursor-pointer
  disabled:opacity-35 disabled:cursor-not-allowed disabled:hover:bg-transparent`;

export default function MonthSwitcher({
  onPrevious,
  onNext,
  isCurrent,
}: {
  onPrevious: () => void;
  onNext: () => void;
  isCurrent: boolean;
}) {
  return (
    <div className="flex">
      <button
        type="button"
        onClick={onPrevious}
        aria-label="Mes anterior"
        className={buttonStyles}
      >
        <ChevronLeft size={22} />
      </button>
      <button
        type="button"
        onClick={onNext}
        disabled={isCurrent}
        aria-label="Mes siguiente"
        className={buttonStyles}
      >
        <ChevronRight size={22} />
      </button>
    </div>
  );
}
