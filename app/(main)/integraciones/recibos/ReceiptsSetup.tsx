"use client";

import { getReceiptsAction, type ReceiptRow } from "@/app/actions/receipts";
import { GlassButton, GlassCard, SectionHeading } from "@/app/components/ui/glass";
import { cn } from "@/lib/utils";
import { Copy, ReceiptText, RefreshCw } from "lucide-react";
import { useState } from "react";
import { formatDateTime, IntegrationHeader, TokenCard, type TokenInfo, useCopy } from "../shared";

const mxn = new Intl.NumberFormat("es-MX", { style: "currency", currency: "MXN" });

const statusStyles: Record<string, { label: string; className: string }> = {
  matched: { label: "Aplicado", className: "text-income bg-income-soft border-income-border" },
  pending: { label: "Esperando cargo", className: "text-accent bg-accent-soft border-accent-border" },
  cancelled: { label: "Cancelado", className: "text-ink-muted bg-surface-strong border-edge" },
  ignored: { label: "Ignorado", className: "text-ink-subtle bg-surface border-edge-soft" },
  error: { label: "Error", className: "text-expense bg-expense-soft border-expense-border" },
};

const sourceLabel: Record<string, string> = { rappi: "Rappi", amazon: "Amazon" };

const TOKEN_PLACEHOLDER = "PEGA_AQUI_TU_TOKEN";

function buildScript(endpoint: string, token: string | null) {
  return `// Finansia: manda tus recibos de Rappi y Amazon para nombrar y clasificar tus gastos.
const FINANSIA_URL = "${endpoint}";
const FINANSIA_TOKEN = "${token ?? TOKEN_PLACEHOLDER}";
const BUSQUEDA = "(from:rappimail.com OR (from:amazon.com.mx subject:pedido)) newer_than:7d";
const ETIQUETA = "finansia-importado";

function importarRecibos() {
  const etiqueta = GmailApp.getUserLabelByName(ETIQUETA) || GmailApp.createLabel(ETIQUETA);
  const hilos = GmailApp.search(BUSQUEDA + " -label:" + ETIQUETA, 0, 20);
  for (const hilo of hilos) {
    let ok = true;
    for (const mensaje of hilo.getMessages()) {
      const respuesta = UrlFetchApp.fetch(FINANSIA_URL, {
        method: "post",
        contentType: "application/json",
        headers: { Authorization: "Bearer " + FINANSIA_TOKEN },
        payload: JSON.stringify({
          messageId: mensaje.getId(),
          from: mensaje.getFrom(),
          subject: mensaje.getSubject(),
          date: mensaje.getDate().toISOString(),
          text: mensaje.getPlainBody(),
        }),
        muteHttpExceptions: true,
      });
      console.log(mensaje.getSubject() + " -> " + respuesta.getResponseCode() + " " + respuesta.getContentText());
      if (respuesta.getResponseCode() >= 300) ok = false;
    }
    // Solo se etiqueta si todo salió bien; lo que falló se reintenta en la siguiente vuelta.
    if (ok) hilo.addLabel(etiqueta);
  }
}

// Ejecuta esta función una vez: programa la revisión cada 10 minutos y manda lo de la última semana.
function instalar() {
  ScriptApp.getProjectTriggers().forEach(function (t) { ScriptApp.deleteTrigger(t); });
  ScriptApp.newTrigger("importarRecibos").timeBased().everyMinutes(10).create();
  importarRecibos();
}
`;
}

export default function ReceiptsSetup({
  endpoint,
  initialToken,
  initialReceipts,
}: {
  endpoint: string;
  initialToken: TokenInfo | null;
  initialReceipts: ReceiptRow[];
}) {
  const [plainToken, setPlainToken] = useState<string | null>(null);
  const [receipts, setReceipts] = useState<ReceiptRow[]>(initialReceipts);
  const copy = useCopy("Pégalo en Apps Script.");
  const script = buildScript(endpoint, plainToken);

  const refresh = async () => {
    const result = await getReceiptsAction();
    if (result.success) setReceipts(result.data);
  };

  return (
    <div className="min-h-screen bg-app font-(family-name:--font-outfit) w-full px-5 md:px-10 py-8 pb-28">
      <div className="w-full max-w-2xl mx-auto space-y-6">
        <IntegrationHeader title="Recibos de compras">
          Usa los correos de Rappi y Amazon para ponerle nombre y categoría a esos cargos, por ejemplo «Rappi ·
          Cruasan Bakery» en lugar de «RAPPI».
        </IntegrationHeader>

        <TokenCard
          initialToken={initialToken}
          endpoint={endpoint}
          copyMessage="Pégalo en Apps Script."
          onPlainToken={setPlainToken}
        />

        <section className="space-y-3">
          <SectionHeading>Conecta tu Gmail</SectionHeading>
          <GlassCard className="p-5 space-y-4">
            <ol className="space-y-3 text-sm text-ink-muted list-decimal pl-5 marker:text-accent-fg">
              <li>
                Abre{" "}
                <a
                  href="https://script.google.com/home/projects/create"
                  target="_blank"
                  rel="noreferrer"
                  className="text-accent hover:underline"
                >
                  Google Apps Script
                </a>{" "}
                con la cuenta de Gmail donde te llegan los recibos. Se crea un proyecto nuevo.
              </li>
              <li>
                Borra lo que trae y pega el script de abajo.{" "}
                {plainToken ? (
                  <>Ya trae tu token nuevo.</>
                ) : (
                  <>
                    Cambia <code className="text-ink">{TOKEN_PLACEHOLDER}</code> por tu token, el mismo de MacroDroid
                    sin «Bearer», o genera uno aquí arriba y el script se actualiza solo.
                  </>
                )}
              </li>
              <li>
                Guarda, elige la función <code className="text-ink">instalar</code> y presiona{" "}
                <b className="text-ink">Ejecutar</b>. Google te pide permiso para leer tu Gmail, ponerle una etiqueta
                y conectarse a Finansia.
              </li>
              <li>
                Desde ahí revisa cada 10 minutos. Los correos que ya mandó quedan con la etiqueta{" "}
                <code className="text-ink">finansia-importado</code>.
              </li>
            </ol>

            <div className="relative">
              <pre className="max-h-72 overflow-auto rounded-lg bg-surface-strong border border-edge-strong p-3 text-xs text-ink-muted">
                <code>{script}</code>
              </pre>
              <GlassButton
                variant="secondary"
                onClick={() => copy(script)}
                className="absolute top-2 right-2 flex items-center gap-2"
              >
                <Copy size={14} />
                Copiar script
              </GlassButton>
            </div>

            <p className="text-xs text-ink-faint">
              Finansia no crea movimientos con los recibos: espera el cargo que llega por notificación o que ya
              registraste, con el mismo monto y cerca en tiempo, y lo renombra y clasifica. Solo guarda la tienda, los
              productos, el total y la hora; nunca tu dirección ni el nombre del repartidor. Para Amazon, los correos
              de tus pedidos tienen que llegar a este Gmail; Amazon cobra cuando envía cada paquete, así que un
              pedido dividido en varios envíos puede no empatar.
            </p>
          </GlassCard>
        </section>

        <section className="space-y-3">
          <div className="flex items-center justify-between">
            <SectionHeading>Recibos recientes</SectionHeading>
            <GlassButton variant="ghost" onClick={refresh} className="flex items-center gap-2">
              <RefreshCw size={14} />
              Actualizar
            </GlassButton>
          </div>
          {receipts.length === 0 ? (
            <GlassCard className="p-5 flex items-center gap-3">
              <ReceiptText size={16} className="text-ink-faint" />
              <p className="text-sm text-ink-subtle">Todavía no llega ningún recibo.</p>
            </GlassCard>
          ) : (
            <GlassCard className="divide-y divide-edge-soft">
              {receipts.map((r) => {
                const style = statusStyles[r.status] ?? statusStyles.ignored;
                const title =
                  r.transactionDescription ?? r.shortDescription ?? r.merchant ?? sourceLabel[r.source] ?? "Recibo";
                return (
                  <div key={r.id} className="p-4 flex items-start justify-between gap-3">
                    <div className="min-w-0">
                      <p className="text-sm text-ink truncate">{title}</p>
                      <p className="text-xs text-ink-subtle truncate">
                        {formatDateTime(r.chargedAt ?? r.receivedAt)}
                        {` · ${sourceLabel[r.source] ?? r.source}`}
                        {r.reason ? ` · ${r.reason}` : ""}
                      </p>
                    </div>
                    <div className="flex flex-col items-end gap-1 shrink-0">
                      {r.total && (
                        <span className="text-sm font-medium text-expense">
                          −{mxn.format(Math.abs(Number(r.total)))}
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
