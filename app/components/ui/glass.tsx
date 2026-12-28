"use client";

/**
 * Shared controls. The "Glass" names are from the first design and stayed to
 * keep imports stable; the surfaces are solid now.
 */

import { ChevronDown } from "lucide-react";
import {
  forwardRef,
  InputHTMLAttributes,
  SelectHTMLAttributes,
  ButtonHTMLAttributes,
  ReactNode,
} from "react";

const fieldStyles = `bg-app border border-edge rounded-lg text-base md:text-[15px] text-ink
  placeholder:text-ink-faint hover:border-edge-strong
  focus:outline-none focus:border-accent focus:ring-1 focus:ring-accent
  disabled:cursor-not-allowed transition-colors`;

type InputProps = InputHTMLAttributes<HTMLInputElement> & {
  leadingIcon?: ReactNode;
};

export const GlassInput = forwardRef<HTMLInputElement, InputProps>(
  ({ leadingIcon, className = "", ...props }, ref) => (
    <div className="relative">
      {leadingIcon && (
        <div className="absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none text-ink-faint z-10">
          {leadingIcon}
        </div>
      )}
      <input
        ref={ref}
        {...props}
        className={`w-full h-11 ${leadingIcon ? "pl-10" : "pl-3"} pr-3
          ${fieldStyles} scheme-dark ${className}`}
      />
    </div>
  ),
);
GlassInput.displayName = "GlassInput";

type TextareaProps = React.TextareaHTMLAttributes<HTMLTextAreaElement>;
export const GlassTextarea = forwardRef<HTMLTextAreaElement, TextareaProps>(
  ({ className = "", ...props }, ref) => (
    <textarea
      ref={ref}
      {...props}
      className={`w-full px-3 py-2 ${fieldStyles} resize-none ${className}`}
    />
  ),
);
GlassTextarea.displayName = "GlassTextarea";

type SelectProps = SelectHTMLAttributes<HTMLSelectElement> & {
  leadingIcon?: ReactNode;
};

export const GlassSelect = forwardRef<HTMLSelectElement, SelectProps>(
  ({ children, leadingIcon, className = "", ...props }, ref) => (
    <div className="relative">
      {leadingIcon && (
        <div className="absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none text-ink-faint z-10">
          {leadingIcon}
        </div>
      )}
      <select
        ref={ref}
        {...props}
        className={`w-full h-11 appearance-none cursor-pointer truncate
          ${leadingIcon ? "pl-10" : "pl-3"} pr-9
          ${fieldStyles} scheme-dark ${className}`}
      >
        {children}
      </select>
      <ChevronDown
        size={16}
        aria-hidden="true"
        className="absolute right-3 top-1/2 -translate-y-1/2 text-ink-subtle pointer-events-none"
      />
    </div>
  ),
);
GlassSelect.displayName = "GlassSelect";

type ButtonVariant = "primary" | "secondary" | "danger" | "ghost";

type GlassButtonProps = ButtonHTMLAttributes<HTMLButtonElement> & {
  variant?: ButtonVariant;
};

const variantStyles: Record<ButtonVariant, string> = {
  primary:
    "bg-accent border-accent text-on-accent hover:bg-accent/85 active:bg-accent/75",
  secondary:
    "bg-transparent border-edge text-ink hover:bg-surface hover:border-edge-strong active:bg-surface-strong",
  danger:
    "bg-transparent border-expense-border text-expense hover:bg-expense-soft active:bg-expense/25",
  ghost:
    "bg-transparent border-transparent text-accent hover:bg-surface active:bg-surface-strong",
};

export function GlassButton({
  variant = "primary",
  className = "",
  children,
  ...props
}: GlassButtonProps) {
  return (
    <button
      {...props}
      className={`inline-flex items-center justify-center gap-2 min-h-11 min-w-11 px-4
        rounded-lg border text-[15px] font-semibold whitespace-nowrap
        transition-colors cursor-pointer
        disabled:opacity-45 disabled:cursor-not-allowed
        ${variantStyles[variant]} ${className}`}
    >
      {children}
    </button>
  );
}

interface SegmentedOption<T extends string> {
  value: T;
  label: string;
  icon?: ReactNode;
}

export function GlassSegmented<T extends string>({
  value,
  onChange,
  options,
  label,
  className = "",
}: {
  value: T;
  onChange: (v: T) => void;
  options: SegmentedOption<T>[];
  label?: string;
  className?: string;
}) {
  return (
    <div
      role="group"
      aria-label={label}
      className={`flex border border-edge rounded-lg p-1 ${className}`}
    >
      {options.map((opt) => (
        <button
          key={opt.value}
          type="button"
          aria-pressed={value === opt.value}
          onClick={() => onChange(opt.value)}
          className={`flex-auto flex items-center justify-center gap-1.5 h-11 md:h-9 px-2 sm:px-3 rounded-[5px]
            text-sm transition-colors cursor-pointer ${
              value === opt.value
                ? "bg-ink text-app font-semibold"
                : "text-ink-muted hover:text-ink hover:bg-surface"
            }`}
        >
          {opt.icon}
          {opt.label}
        </button>
      ))}
    </div>
  );
}

/** Sections of one page. Pair with Radix `Tabs.Content`. */
export function UnderlineTabs<T extends string>({
  value,
  onChange,
  options,
}: {
  value: T;
  onChange: (v: T) => void;
  options: { value: T; label: string }[];
}) {
  return (
    <div role="tablist" className="flex gap-7 border-b border-edge">
      {options.map((opt) => (
        <button
          key={opt.value}
          type="button"
          role="tab"
          aria-selected={value === opt.value}
          onClick={() => onChange(opt.value)}
          className={`-mb-px h-11 border-b-[3px] transition-colors cursor-pointer ${
            value === opt.value
              ? "border-accent text-ink font-semibold"
              : "border-transparent text-ink-muted hover:text-ink"
          }`}
        >
          {opt.label}
        </button>
      ))}
    </div>
  );
}

export function GlassSwitch({
  checked,
  onChange,
  label,
}: {
  checked: boolean;
  onChange: (checked: boolean) => void;
  label: string;
}) {
  return (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      aria-label={label}
      onClick={() => onChange(!checked)}
      className="shrink-0 h-11 flex items-center cursor-pointer"
    >
      <span
        className={`flex items-center w-11 h-6 px-0.5 rounded-full border transition-colors ${
          checked ? "bg-accent border-accent" : "bg-surface border-edge-strong"
        }`}
      >
        <span
          className={`w-4.5 h-4.5 rounded-full transition-transform ${
            checked ? "translate-x-5 bg-on-accent" : "bg-ink-muted"
          }`}
        />
      </span>
    </button>
  );
}

const meterTones = {
  accent: "bg-accent",
  warn: "bg-warn",
  over: "bg-expense",
};

/** How much of a goal or a budget is filled. */
export function Meter({
  value,
  max,
  label,
  tone = "accent",
}: {
  value: number;
  max: number;
  label: string;
  tone?: keyof typeof meterTones;
}) {
  const pct = max > 0 ? Math.min(Math.max((value / max) * 100, 0), 100) : 0;
  return (
    <div
      role="meter"
      aria-label={label}
      aria-valuemin={0}
      aria-valuemax={100}
      aria-valuenow={Math.round(pct)}
      className="h-2.5 w-full rounded-[3px] border border-edge p-px"
    >
      <div
        className={`h-full rounded-[1px] transition-[width] duration-300 ease-out ${meterTones[tone]}`}
        style={{ width: `${pct}%` }}
      />
    </div>
  );
}

export function FieldLabel({ children }: { children: ReactNode }) {
  return (
    <label className="text-sm font-medium text-ink-muted mb-1.5 block">
      {children}
    </label>
  );
}

export function FieldError({ message }: { message?: string }) {
  if (!message) return null;
  return (
    <p role="alert" className="text-sm text-expense mt-1">
      {message}
    </p>
  );
}

export function GlassDialogShell({
  title,
  subtitle,
  children,
}: {
  title: string;
  subtitle?: string;
  children: ReactNode;
}) {
  return (
    <div className="p-5 sm:p-6">
      <div className="mb-5">
        <h2 className="text-xl font-bold text-ink leading-tight">{title}</h2>
        {subtitle && <p className="text-sm text-ink-subtle mt-1">{subtitle}</p>}
      </div>
      {children}
    </div>
  );
}

export const glassDialogContent =
  "z-40! p-0! rounded-xl! bg-app-elevated! border! border-edge! shadow-none!";

/** A flat panel for one block of settings. Not for lists, and never nested. */
export function GlassCard({
  className = "",
  children,
  ...props
}: React.HTMLAttributes<HTMLDivElement>) {
  return (
    <div {...props} className={`bg-surface rounded-xl ${className}`}>
      {children}
    </div>
  );
}

export function SectionHeading({ children }: { children: ReactNode }) {
  return (
    <h2 className="text-lg font-bold text-ink leading-snug">{children}</h2>
  );
}
