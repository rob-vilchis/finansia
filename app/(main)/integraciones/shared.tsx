"use client";

import {
  createNotificationTokenAction,
  revokeNotificationTokenAction,
} from "@/app/actions/notifications";
import { useToast } from "@/app/components/GenericToast";
import { GlassButton, GlassCard } from "@/app/components/ui/glass";
import { ChevronLeft, Copy, KeyRound, Trash2 } from "lucide-react";
import Link from "next/link";
import { type ReactNode, useState } from "react";

export interface TokenInfo {
  tokenPrefix: string;
  createdAt: string;
  lastUsedAt: string | null;
}

export function formatDateTime(iso: string) {
  return new Date(iso).toLocaleString("es-MX", {
    day: "numeric",
    month: "short",
    hour: "2-digit",
    minute: "2-digit",
  });
}

export function useCopy(successMessage: string) {
  const { showToast } = useToast();
  return async (value: string) => {
    try {
      await navigator.clipboard.writeText(value);
      showToast({ title: "Copiado", message: successMessage, variant: "info" });
    } catch {
      showToast({ title: "No se pudo copiar", message: "Selecciónalo y cópialo a mano.", variant: "warning" });
    }
  };
}

export function CopyField({ label, value, onCopy }: { label: string; value: string; onCopy: (v: string) => void }) {
  return (
    <div className="space-y-1.5">
      <p className="text-xs text-ink-subtle">{label}</p>
      <div className="flex items-center gap-2">
        <code className="flex-1 min-w-0 truncate px-3 py-2 rounded-lg bg-surface-strong border border-edge-strong text-sm text-ink select-all">
          {value}
        </code>
        <GlassButton variant="secondary" onClick={() => onCopy(value)} className="flex items-center gap-2 shrink-0">
          <Copy size={14} />
          Copiar
        </GlassButton>
      </div>
    </div>
  );
}

/** Page header for every integration, with a link back to the section. */
export function IntegrationHeader({ title, children }: { title: string; children?: ReactNode }) {
  return (
    <header>
      <Link
        href="/integraciones"
        className="inline-flex items-center gap-1 text-[11px] font-medium uppercase tracking-[0.22em] text-accent-fg hover:text-accent transition-colors"
      >
        <ChevronLeft size={12} />
        Integraciones
      </Link>
      <h1 className="mt-1.5 text-3xl md:text-4xl font-bold tracking-tight text-ink leading-none">{title}</h1>
      {children && <p className="mt-3 text-sm text-ink-subtle">{children}</p>}
    </header>
  );
}

/**
 * The personal token shared by MacroDroid and the Gmail script. Only its
 * prefix is stored, so the plain token is shown once, right after generating.
 */
export function TokenCard({
  initialToken,
  endpoint,
  copyMessage,
  onPlainToken,
}: {
  initialToken: TokenInfo | null;
  endpoint: string;
  copyMessage: string;
  onPlainToken?: (token: string | null) => void;
}) {
  const { showToast } = useToast();
  const copy = useCopy(copyMessage);
  const [token, setToken] = useState<TokenInfo | null>(initialToken);
  const [plainToken, setPlainToken] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const updatePlain = (value: string | null) => {
    setPlainToken(value);
    onPlainToken?.(value);
  };

  const handleGenerate = async () => {
    setBusy(true);
    const result = await createNotificationTokenAction();
    setBusy(false);
    if (!result.success || !result.data) {
      showToast({ title: "Error", message: result.message, variant: "error" });
      return;
    }
    updatePlain(result.data.token);
    setToken({ tokenPrefix: result.data.tokenPrefix, createdAt: result.data.createdAt, lastUsedAt: null });
  };

  const handleRevoke = async () => {
    setBusy(true);
    const result = await revokeNotificationTokenAction();
    setBusy(false);
    if (result.success) {
      setToken(null);
      updatePlain(null);
    }
    showToast({
      title: result.success ? "Token revocado" : "Error",
      message: result.success ? "MacroDroid y el script de Gmail ya no podrán enviar datos." : result.message,
      variant: result.success ? "success" : "error",
    });
  };

  return (
    <GlassCard className="p-5 space-y-4">
      <div className="flex flex-col sm:flex-row sm:items-center gap-4 justify-between">
        <div className="flex items-center gap-3">
          <div className="flex h-10 w-10 items-center justify-center rounded-full bg-accent-soft border border-accent-border">
            <KeyRound size={16} className="text-accent" />
          </div>
          <div>
            <p className="text-sm font-medium text-ink">{token ? "Token activo" : "Sin token"}</p>
            <p className="text-xs text-ink-subtle">
              {token
                ? `${token.tokenPrefix}… · ${
                    token.lastUsedAt ? `último uso ${formatDateTime(token.lastUsedAt)}` : "aún sin usar"
                  }`
                : "Genera un token para conectar tu teléfono o tu Gmail."}
            </p>
          </div>
        </div>
        <div className="flex gap-2">
          {token && (
            <GlassButton variant="danger" onClick={handleRevoke} disabled={busy} className="flex items-center gap-2">
              <Trash2 size={14} />
              Revocar
            </GlassButton>
          )}
          <GlassButton onClick={handleGenerate} disabled={busy} className="flex items-center gap-2">
            <KeyRound size={14} />
            {token ? "Generar otro" : "Generar token"}
          </GlassButton>
        </div>
      </div>

      <p className="text-xs text-ink-faint">
        Es el mismo token para MacroDroid y para el script de Gmail. Si generas otro, el anterior deja de funcionar
        y tienes que actualizarlo en los dos.
      </p>

      {plainToken && (
        <div className="space-y-3 pt-4 border-t border-edge-soft">
          <p className="text-xs text-warn">Copia el token ahora: por seguridad no se vuelve a mostrar.</p>
          <CopyField label="Encabezado Authorization" value={`Bearer ${plainToken}`} onCopy={copy} />
        </div>
      )}
      <CopyField label="URL" value={endpoint} onCopy={copy} />
    </GlassCard>
  );
}
