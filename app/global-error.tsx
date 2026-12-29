"use client";

import * as Sentry from "@sentry/nextjs";
import { useEffect } from "react";
import { AlertTriangle, RotateCw } from "lucide-react";
import "./globals.css";

export default function GlobalError({
  error,
  reset,
}: {
  error: Error & { digest?: string };
  reset: () => void;
}) {
  useEffect(() => {
    Sentry.captureException(error);
  }, [error]);

  return (
    <html lang="es">
      <body className="bg-app">
        <div
          role="alert"
          className="min-h-screen flex flex-col items-center justify-center text-center px-6"
        >
          <AlertTriangle size={24} className="text-expense mb-3" />
          <p className="text-lg font-semibold text-ink">Algo salió mal</p>
          <p className="mt-1 max-w-sm text-ink-subtle text-pretty">
            Ocurrió un error inesperado. Si el problema persiste, vuelve a
            intentarlo más tarde.
          </p>
          <button
            onClick={reset}
            className="inline-flex items-center gap-2 min-h-11 mt-5 px-4 rounded-lg font-semibold cursor-pointer
              border border-edge text-ink hover:bg-surface hover:border-edge-strong transition-colors"
          >
            <RotateCw size={16} />
            Reintentar
          </button>
        </div>
      </body>
    </html>
  );
}
