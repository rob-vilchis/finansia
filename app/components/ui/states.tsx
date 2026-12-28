"use client";

import { AlertTriangle, RotateCw } from "lucide-react";
import { ReactNode } from "react";
import { GlassButton } from "./glass";

interface EmptyStateProps {
  icon: ReactNode;
  title: string;
  description?: string;
  action?: ReactNode;
  compact?: boolean;
  className?: string;
}

export function EmptyState({
  icon,
  title,
  description,
  action,
  compact = false,
  className = "",
}: EmptyStateProps) {
  return (
    <div
      className={`${compact ? "py-4" : "py-14 text-center flex flex-col items-center"} ${className}`}
    >
      {!compact && <div className="mb-3 text-ink-faint">{icon}</div>}
      <p className={`font-semibold text-ink ${compact ? "" : "text-lg"}`}>
        {title}
      </p>
      {description && (
        <p className="text-[15px] text-ink-subtle mt-1 max-w-sm text-pretty">
          {description}
        </p>
      )}
      {action && <div className={compact ? "mt-3" : "mt-5"}>{action}</div>}
    </div>
  );
}

interface ErrorStateProps {
  title?: string;
  message?: string;
  onRetry?: () => void;
  compact?: boolean;
  className?: string;
}

export function ErrorState({
  title = "Algo salió mal",
  message = "No se pudo cargar la información. Intenta de nuevo.",
  onRetry,
  compact = false,
  className = "",
}: ErrorStateProps) {
  if (compact) {
    return (
      <div
        role="alert"
        className={`flex flex-wrap items-center gap-3 py-2 ${className}`}
      >
        <AlertTriangle size={18} className="text-expense shrink-0" />
        <p className="text-[15px] text-ink-muted flex-1 min-w-40">{message}</p>
        {onRetry && (
          <GlassButton variant="secondary" onClick={onRetry}>
            <RotateCw size={15} />
            Reintentar
          </GlassButton>
        )}
      </div>
    );
  }

  return (
    <div
      role="alert"
      className={`py-14 flex flex-col items-center text-center ${className}`}
    >
      <AlertTriangle size={24} className="text-expense mb-3" />
      <p className="text-lg font-semibold text-ink">{title}</p>
      <p className="text-[15px] text-ink-subtle mt-1 max-w-sm text-pretty">
        {message}
      </p>
      {onRetry && (
        <GlassButton variant="secondary" onClick={onRetry} className="mt-5">
          <RotateCw size={15} />
          Reintentar
        </GlassButton>
      )}
    </div>
  );
}
