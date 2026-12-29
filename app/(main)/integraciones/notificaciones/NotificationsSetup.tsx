"use client";

import { getNotificationEventsAction } from "@/app/actions/notifications";
import { GlassButton, SectionHeading } from "@/app/components/ui/glass";
import { cn } from "@/lib/utils";
import { RefreshCw } from "lucide-react";
import { useState } from "react";
import { formatDateTime, IntegrationPage, TokenCard, type TokenInfo } from "../shared";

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
  created: { label: "Registrado", className: "text-income" },
  duplicate: { label: "Duplicado", className: "text-ink-muted" },
  ignored: { label: "Ignorado", className: "text-ink-subtle" },
  processing: { label: "Procesando", className: "text-accent" },
  error: { label: "Error", className: "text-expense" },
};

export default function NotificationsSetup({
  endpoint,
  initialToken,
  initialEvents,
}: {
  endpoint: string;
  initialToken: TokenInfo | null;
  initialEvents: EventRow[];
}) {
  const [events, setEvents] = useState<EventRow[]>(initialEvents);

  const refreshEvents = async () => {
    const result = await getNotificationEventsAction();
    if (result.success) setEvents(result.data);
  };

  return (
    <IntegrationPage
      title="Notificaciones"
      intro="Registra tus compras automáticamente con las notificaciones de tus apps de banco en Android, usando MacroDroid."
    >
        <TokenCard initialToken={initialToken} endpoint={endpoint} copyMessage="Pégalo en MacroDroid." />

        <section className="space-y-3">
          <SectionHeading>Configura MacroDroid</SectionHeading>
          <div>
            <ol className="space-y-3 max-w-[70ch] text-ink-muted list-decimal pl-6 marker:text-ink marker:font-semibold">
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
            <p className="mt-5 max-w-[70ch] text-sm text-ink-subtle text-pretty">
              Las variables se insertan con el botón «…» de cada campo; si el nombre no coincide en tu versión, elige
              «Título de la notificación», «Texto de la notificación» y «Nombre de la app». Solo se guardan las
              notificaciones que resultan en un movimiento; promociones y códigos de verificación se descartan. Si
              tienes Telegram conectado, el bot te avisa de cada movimiento registrado. Al importar después el estado
              de cuenta, los movimientos que ya llegaron por notificación no se duplican.
            </p>
          </div>
        </section>

        <section className="space-y-3">
          <div className="flex items-center justify-between">
            <SectionHeading>Actividad reciente</SectionHeading>
            <GlassButton variant="ghost" onClick={refreshEvents}>
              <RefreshCw size={16} />
              Actualizar
            </GlassButton>
          </div>
          {events.length === 0 ? (
            <p className="py-3 text-ink-subtle">Todavía no llega ninguna notificación.</p>
          ) : (
            <ul className="border-t border-edge-soft">
              {events.map((e) => {
                const style = statusStyles[e.status] ?? statusStyles.ignored;
                return (
                  <li key={e.id} className="py-3 flex items-start justify-between gap-4 border-b border-edge-soft">
                    <div className="min-w-0">
                      <p className="font-medium truncate">{e.description ?? e.app ?? "Notificación"}</p>
                      <p className="text-sm text-ink-subtle truncate">
                        {formatDateTime(e.receivedAt)}
                        {e.app ? ` · ${e.app}` : ""}
                        {e.reason ? ` · ${e.reason}` : ""}
                      </p>
                    </div>
                    <div className="flex flex-col items-end gap-1 shrink-0">
                      {e.amount && (
                        <span className={cn("font-semibold tabular-nums", e.type === "income" ? "text-income" : "text-ink")}>
                          {e.type === "income" ? "+" : "−"}
                          {mxn.format(Math.abs(Number(e.amount)))}
                        </span>
                      )}
                      <span className={cn("text-sm", style.className)}>
                        {style.label}
                      </span>
                    </div>
                  </li>
                );
              })}
            </ul>
          )}
        </section>
    </IntegrationPage>
  );
}
