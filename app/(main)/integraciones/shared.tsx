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
      <p className="text-sm text-ink-subtle">{label}</p>
      <div className="flex gap-2">
        <code className="flex-1 min-w-0 truncate px-3 py-2 rounded-lg bg-app border border-edge text-sm text-ink select-all leading-6">
          {value}
        </code>
        <GlassButton variant="secondary" onClick={() => onCopy(value)} className="shrink-0">
          <Copy size={16} />
          Copiar
        </GlassButton>
      </div>
    </div>
  );
}

/** Page layout for every integration, with a link back to the section. */
export function IntegrationPage({
  title,
  intro,
  children,
}: {
  title: string;
  intro: ReactNode;
  children: ReactNode;
}) {
  return (
    <div className="w-full max-w-3xl mx-auto px-5 md:px-10 pt-6 md:pt-9 pb-32 min-h-screen">
      <div className="space-y-9">
        <header>
          <Link
            href="/integraciones"
            className="-ml-1 inline-flex h-11 items-center gap-1 text-accent hover:underline"
          >
            <ChevronLeft size={18} strokeWidth={1.75} />
            Integraciones
          </Link>
          <h1 className="text-[1.75rem] md:text-[2rem] font-bold tracking-[-0.02em] leading-tight">{title}</h1>
          <p className="mt-2 text-ink-muted text-pretty">{intro}</p>
        </header>
        {children}
      </div>
    </div>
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
        <div>
          <p className="font-semibold text-ink">{token ? "Token activo" : "Sin token"}</p>
          <p className="text-sm text-ink-subtle">
            {token
              ? `${token.tokenPrefix}… · ${
                  token.lastUsedAt ? `último uso ${formatDateTime(token.lastUsedAt)}` : "aún sin usar"
                }`
              : "Genera un token para conectar tu teléfono o tu Gmail."}
          </p>
        </div>
        <div className="flex gap-2">
          {token && (
            <GlassButton variant="danger" onClick={handleRevoke} disabled={busy}>
              <Trash2 size={16} />
              Revocar
            </GlassButton>
          )}
          <GlassButton onClick={handleGenerate} disabled={busy}>
            <KeyRound size={16} />
            {token ? "Generar otro" : "Generar token"}
          </GlassButton>
        </div>
      </div>

      <p className="text-sm text-ink-subtle text-pretty">
        Es el mismo token para MacroDroid y para el script de Gmail. Si generas otro, el anterior deja de funcionar y
        tienes que actualizarlo en los dos.
      </p>

      {plainToken && (
        <div className="space-y-3 pt-4 border-t border-edge-soft">
          <p className="text-sm text-warn">Copia el token ahora: por seguridad no se vuelve a mostrar.</p>
          <CopyField label="Encabezado Authorization" value={`Bearer ${plainToken}`} onCopy={copy} />
        </div>
      )}
      <CopyField label="URL" value={endpoint} onCopy={copy} />
    </GlassCard>
  );
}
