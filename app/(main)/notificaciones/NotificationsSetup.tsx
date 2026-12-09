"use client";

import {
  createNotificationTokenAction,
  getNotificationEventsAction,
  revokeNotificationTokenAction,
} from "@/app/actions/notifications";
import { useToast } from "@/app/components/GenericToast";
import { GlassButton, GlassCard, SectionHeading } from "@/app/components/ui/glass";
import { cn } from "@/lib/utils";
import { BellRing, Copy, KeyRound, RefreshCw, Trash2 } from "lucide-react";
import { useState } from "react";

interface TokenInfo {
  tokenPrefix: string;
  createdAt: string;
  lastUsedAt: string | null;
}

interface EventRow {
  id: string;
  app: string | null;
  status: string;
  reason: string | null;
  receivedAt: string;
  description: string | null;
  amount: string | null;
  type: string | null;
}

const mxn = new Intl.NumberFormat("es-MX", { style: "currency", currency: "MXN" });

const statusStyles: Record<string, { label: string; className: string }> = {
  created: { label: "Registrado", className: "text-income bg-income-soft border-income-border" },
  duplicate: { label: "Duplicado", className: "text-ink-muted bg-surface-strong border-edge" },
  ignored: { label: "Ignorado", className: "text-ink-subtle bg-surface border-edge-soft" },
  processing: { label: "Procesando", className: "text-accent bg-accent-soft border-accent-border" },
  error: { label: "Error", className: "text-expense bg-expense-soft border-expense-border" },
};

function formatDateTime(iso: string) {
  return new Date(iso).toLocaleString("es-MX", {
    day: "numeric",
    month: "short",
    hour: "2-digit",
    minute: "2-digit",
  });
}

function CopyField({ label, value, onCopy }: { label: string; value: string; onCopy: (v: string) => void }) {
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

export default function NotificationsSetup({
  endpoint,
  initialToken,
  initialEvents,
}: {
  endpoint: string;
  initialToken: TokenInfo | null;
  initialEvents: EventRow[];
}) {
  const { showToast } = useToast();
  const [token, setToken] = useState<TokenInfo | null>(initialToken);
  const [plainToken, setPlainToken] = useState<string | null>(null);
  const [events, setEvents] = useState<EventRow[]>(initialEvents);
  const [busy, setBusy] = useState(false);

  const copy = async (value: string) => {
    try {
      await navigator.clipboard.writeText(value);
      showToast({ title: "Copiado", message: "Pégalo en MacroDroid.", variant: "info" });
    } catch {
      showToast({ title: "No se pudo copiar", message: "Selecciónalo y cópialo a mano.", variant: "warning" });
    }
  };

  const handleGenerate = async () => {
    setBusy(true);
    const result = await createNotificationTokenAction();
    setBusy(false);
    if (!result.success || !result.data) {
      showToast({ title: "Error", message: result.message, variant: "error" });
      return;
    }
    setPlainToken(result.data.token);
    setToken({ tokenPrefix: result.data.tokenPrefix, createdAt: result.data.createdAt, lastUsedAt: null });
  };

  const handleRevoke = async () => {
    setBusy(true);
    const result = await revokeNotificationTokenAction();
    setBusy(false);
    if (result.success) {
      setToken(null);
      setPlainToken(null);
    }
    showToast({
      title: result.success ? "Token revocado" : "Error",
      message: result.success ? "Tu teléfono ya no podrá enviar notificaciones." : result.message,
      variant: result.success ? "success" : "error",
    });
  };

  const refreshEvents = async () => {
    const result = await getNotificationEventsAction();
    if (result.success) setEvents(result.data);
  };

  return (
    <div className="min-h-screen bg-app font-(family-name:--font-outfit) w-full px-5 md:px-10 py-8 pb-28">
      <div className="w-full max-w-2xl mx-auto space-y-6">
        <header>
          <p className="text-[11px] font-medium uppercase tracking-[0.22em] text-accent-fg">Integraciones</p>
          <h1 className="mt-1.5 text-3xl md:text-4xl font-bold tracking-tight text-ink leading-none">
            Notificaciones
          </h1>
          <p className="mt-3 text-sm text-ink-subtle">
            Registra tus compras automáticamente con las notificaciones de tus apps de banco en Android, usando
            MacroDroid.
          </p>
        </header>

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
                    : "Genera un token para conectar tu teléfono."}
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

          {plainToken && (
            <div className="space-y-3 pt-4 border-t border-edge-soft">
              <p className="text-xs text-warn">
                Copia el token ahora: por seguridad no se vuelve a mostrar. Si generas otro, el anterior deja de
                funcionar.
              </p>
              <CopyField label="Encabezado Authorization" value={`Bearer ${plainToken}`} onCopy={copy} />
            </div>
          )}
          <CopyField label="URL" value={endpoint} onCopy={copy} />
        </GlassCard>

        <section className="space-y-3">
          <SectionHeading>Configura MacroDroid</SectionHeading>
          <GlassCard className="p-5">
            <ol className="space-y-3 text-sm text-ink-muted list-decimal pl-5 marker:text-accent-fg">
              <li>
                Instala <b className="text-ink">MacroDroid</b> desde Google Play y dale acceso a las notificaciones
                cuando te lo pida.
              </li>
              <li>
                Crea una macro. <b className="text-ink">Disparador</b>: Notificación → Notificación recibida → elige
                tus apps de banco. Activa «Ignorar notificaciones en curso» y «Evitar disparos múltiples».
              </li>
              <li>
                <b className="text-ink">Acción</b>: Interacciones web → Solicitud HTTP. Método{" "}
                <code className="text-ink">POST</code> y la URL de arriba.
              </li>
              <li>
                En <b className="text-ink">Parámetros de consulta</b> agrega <code className="text-ink">app</code> ={" "}
                <code className="text-ink">{"{app_name}"}</code> y <code className="text-ink">title</code> ={" "}
                <code className="text-ink">{"{not_title}"}</code>. Opcional: <code className="text-ink">account</code>{" "}
                = el nombre exacto de tu cuenta en Finansia, si haces una macro por banco.
              </li>
              <li>
                En <b className="text-ink">Encabezados</b> agrega <code className="text-ink">Authorization</code> con
                el valor que copiaste (<code className="text-ink">Bearer fin_…</code>).
              </li>
              <li>
                En <b className="text-ink">Cuerpo</b> elige tipo <code className="text-ink">text/plain</code> y pon{" "}
                <code className="text-ink">{"{notification}"}</code> (el texto de la notificación).
              </li>
              <li>
                Quita la optimización de batería de MacroDroid para que no se detenga en segundo plano.
              </li>
            </ol>
            <p className="mt-4 text-xs text-ink-faint">
              Las variables se insertan con el botón «…» de cada campo; si el nombre no coincide en tu versión, elige
              «Título de la notificación», «Texto de la notificación» y «Nombre de la app». Solo se guardan las
              notificaciones que resultan en un movimiento; promociones y códigos de verificación se descartan. Si
              tienes Telegram conectado, el bot te avisa de cada movimiento registrado. Al importar después el estado
              de cuenta, los movimientos que ya llegaron por notificación no se duplican.
            </p>
          </GlassCard>
        </section>

        <section className="space-y-3">
          <div className="flex items-center justify-between">
            <SectionHeading>Actividad reciente</SectionHeading>
            <GlassButton variant="ghost" onClick={refreshEvents} className="flex items-center gap-2">
              <RefreshCw size={14} />
              Actualizar
            </GlassButton>
          </div>
          {events.length === 0 ? (
            <GlassCard className="p-5 flex items-center gap-3">
              <BellRing size={16} className="text-ink-faint" />
              <p className="text-sm text-ink-subtle">Todavía no llega ninguna notificación.</p>
            </GlassCard>
          ) : (
            <GlassCard className="divide-y divide-edge-soft">
              {events.map((e) => {
                const style = statusStyles[e.status] ?? statusStyles.ignored;
                return (
                  <div key={e.id} className="p-4 flex items-start justify-between gap-3">
                    <div className="min-w-0">
                      <p className="text-sm text-ink truncate">{e.description ?? e.app ?? "Notificación"}</p>
                      <p className="text-xs text-ink-subtle truncate">
                        {formatDateTime(e.receivedAt)}
                        {e.app ? ` · ${e.app}` : ""}
                        {e.reason ? ` · ${e.reason}` : ""}
                      </p>
                    </div>
                    <div className="flex flex-col items-end gap-1 shrink-0">
                      {e.amount && (
                        <span className={cn("text-sm font-medium", e.type === "income" ? "text-income" : "text-expense")}>
                          {e.type === "income" ? "+" : "−"}
                          {mxn.format(Math.abs(Number(e.amount)))}
                        </span>
                      )}
                      <span className={cn("text-[11px] px-2 py-0.5 rounded-full border", style.className)}>
                        {style.label}
                      </span>
                    </div>
                  </div>
                );
              })}
            </GlassCard>
          )}
        </section>
      </div>
    </div>
  );
}
