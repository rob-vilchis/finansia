"use client";

import { AlertTriangle, CheckCircle2, CircleX, Info } from "lucide-react";
import { Toast } from "radix-ui";
import {
  createContext,
  useContext,
  useState,
  useCallback,
  ReactNode,
} from "react";

type ToastVariant = "error" | "success" | "info" | "warning";

const VARIANTS = {
  error: { icon: CircleX, tone: "text-expense" },
  success: { icon: CheckCircle2, tone: "text-income" },
  warning: { icon: AlertTriangle, tone: "text-warn" },
  info: { icon: Info, tone: "text-accent" },
} satisfies Record<ToastVariant, unknown>;

interface ToastContextType {
  showToast: (options: {
    title: string;
    message: string;
    variant?: ToastVariant;
  }) => void;
}

const ToastContext = createContext<ToastContextType | undefined>(undefined);

export function useToast() {
  const context = useContext(ToastContext);
  if (!context) {
    throw new Error("useToast must be used within ToastProvider");
  }
  return context;
}

export function ToastProvider({ children }: { children: ReactNode }) {
  const [open, setOpen] = useState(false);
  const [title, setTitle] = useState("");
  const [message, setMessage] = useState("");
  const [variant, setVariant] = useState<ToastVariant>("info");

  const showToast = useCallback(
    ({
      title,
      message,
      variant = "info",
    }: {
      title: string;
      message: string;
      variant?: ToastVariant;
    }) => {
      setTitle(title);
      setMessage(message);
      setVariant(variant);
      setOpen(true);
    },
    [],
  );

  const { icon: Icon, tone } = VARIANTS[variant];

  return (
    <ToastContext.Provider value={{ showToast }}>
      <Toast.Provider swipeDirection="right">
        {children}
        <Toast.Root
          className="pointer-events-auto flex items-start gap-3 px-4 py-3.5 w-full rounded-lg
            bg-surface-strong border border-edge animate-slideIn"
          open={open}
          onOpenChange={setOpen}
        >
          <Icon size={20} aria-hidden="true" className={`shrink-0 mt-0.5 ${tone}`} />
          <div className="min-w-0">
            <Toast.Title className="font-semibold text-ink">{title}</Toast.Title>
            {message && (
              <Toast.Description className="mt-0.5 text-[15px] text-ink-muted">
                {message}
              </Toast.Description>
            )}
          </div>
        </Toast.Root>
        <Toast.Viewport className="pointer-events-none fixed bottom-20 right-0 z-2147483647 m-0 flex w-full sm:w-[400px] max-w-[100vw] list-none flex-col gap-2.5 p-4 md:px-8 outline-none" />
      </Toast.Provider>
    </ToastContext.Provider>
  );
}

// Backward compatibility - keep the old component but make it simpler
export const GenericToastProvider = ({
  open,
  setOpen,
  title,
  classNames,
  description,
  children,
}: {
  open: boolean;
  setOpen: (open: boolean) => void;
  title: string;
  classNames: string;
  description: string;
  children: React.ReactNode;
}) => {
  return (
    <Toast.Provider swipeDirection="right">
      {children}
      <Toast.Root
        className={`w-30 h-20 rounded-md animate-slide-in-right-right animate-duration-300 animate-ease-in-out ${classNames}`}
        open={open}
        onOpenChange={setOpen}
      >
        <Toast.Title className="ToastTitle">{title}</Toast.Title>
        <Toast.Description asChild>
          <span>{description}</span>
        </Toast.Description>
      </Toast.Root>
      <Toast.Viewport className="ToastViewport" />
    </Toast.Provider>
  );
};
