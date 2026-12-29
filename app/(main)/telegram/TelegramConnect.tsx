"use client";

import {
  createTelegramLinkAction,
  getTelegramStatusAction,
  unlinkTelegramAction,
} from "@/app/actions/telegram";
import { useToast } from "@/app/components/GenericToast";
import { GlassButton, GlassCard, SectionHeading } from "@/app/components/ui/glass";
import {
  Camera,
  CheckCircle2,
  Copy,
  ExternalLink,
  MessageCircle,
  Send,
  Unlink,
  Zap,
} from "lucide-react";
import { useCallback, useEffect, useRef, useState } from "react";

interface LinkInfo {
  telegramUsername: string | null;
  linkedAt: string;
}

interface PendingLink {
  url: string;
  code: string;
  displayCode: string;
  botUsername: string;
  expiresAt: string;
}

const POLL_INTERVAL_MS = 3000;

const examples = [
  { icon: MessageCircle, text: "“Gasté 180 en el súper con la tarjeta”" },
  { icon: Zap, text: "“Uber 95 y café 60”" },
  { icon: Camera, text: "Foto del ticket o captura de tu app del banco" },
  { icon: MessageCircle, text: "“¿Cuánto llevo en restaurantes este mes?”" },
];

export default function TelegramConnect({
  initialLink,
  botConfigured,
}: {
  initialLink: LinkInfo | null;
  botConfigured: boolean;
}) {
  const { showToast } = useToast();
  const [link, setLink] = useState<LinkInfo | null>(initialLink);
  const [pending, setPending] = useState<PendingLink | null>(null);
  const [busy, setBusy] = useState(false);
  const pollRef = useRef<ReturnType<typeof setInterval> | null>(null);

  const stopPolling = useCallback(() => {
    if (pollRef.current) clearInterval(pollRef.current);
    pollRef.current = null;
  }, []);

  useEffect(() => stopPolling, [stopPolling]);

  // While a link is pending, poll until the bot reports the chat as linked.
  useEffect(() => {
    if (!pending) return;
    stopPolling();
    pollRef.current = setInterval(async () => {
      if (new Date(pending.expiresAt) < new Date()) {
        stopPolling();
        setPending(null);
        return;
      }
      const status = await getTelegramStatusAction();
      if (status.success && status.data?.linked) {
        stopPolling();
        setPending(null);
        setLink({
          telegramUsername: status.data.telegramUsername,
          linkedAt: status.data.linkedAt,
        });
        showToast({
          title: "Telegram conectado",
          message: "Ya puedes registrar gastos desde Telegram.",
          variant: "success",
        });
      }
    }, POLL_INTERVAL_MS);
    return stopPolling;
  }, [pending, showToast, stopPolling]);

  const handleConnect = async () => {
    setBusy(true);
    const result = await createTelegramLinkAction();
    setBusy(false);
    if (!result.success || !result.data) {
      showToast({
        title: "No se pudo conectar",
        message: result.message,
        variant: "error",
      });
      return;
    }
    setPending(result.data);
  };

  const handleUnlink = async () => {
    setBusy(true);
    const result = await unlinkTelegramAction();
    setBusy(false);
    if (result.success) setLink(null);
    showToast({
      title: result.success ? "Telegram desconectado" : "Error",
      message: result.message,
      variant: result.success ? "success" : "error",
    });
  };

  const copyCode = async () => {
    if (!pending) return;
    try {
      await navigator.clipboard.writeText(pending.code);
      showToast({
        title: "Código copiado",
        message: `Pégalo en el chat con @${pending.botUsername}`,
        variant: "info",
      });
    } catch {
      showToast({
        title: "No se pudo copiar",
        message: `Escribe ${pending.displayCode} en el chat con @${pending.botUsername}`,
        variant: "warning",
      });
    }
  };

  return (
    <div className="w-full max-w-3xl mx-auto px-5 md:px-10 pt-6 md:pt-9 pb-32 min-h-screen">
      <div className="space-y-7">
        <header>
          <h1 className="text-[1.75rem] md:text-[2rem] font-bold tracking-[-0.02em] leading-tight">
            Telegram
          </h1>
          <p className="mt-2 text-ink-muted text-pretty">
            Registra tus gastos en segundos mandando un mensaje, sin abrir la app.
          </p>
        </header>

        <GlassCard className="p-5">
          {link ? (
            <div className="flex flex-col sm:flex-row sm:items-center gap-4 justify-between">
              <div className="flex items-center gap-3">
                <CheckCircle2 size={22} className="shrink-0 text-income" />
                <div>
                  <p className="font-semibold text-ink">Conectado</p>
                  <p className="text-sm text-ink-subtle">
                    {link.telegramUsername ? `@${link.telegramUsername} · ` : ""}
                    desde{" "}
                    {new Date(link.linkedAt).toLocaleDateString("es-MX", {
                      day: "numeric",
                      month: "long",
                      year: "numeric",
                    })}
                  </p>
                </div>
              </div>
              <GlassButton
                variant="danger"
                onClick={handleUnlink}
                disabled={busy}
              >
                <Unlink size={16} />
                Desconectar
              </GlassButton>
            </div>
          ) : pending ? (
            <div className="space-y-5">
              <div className="flex items-center gap-3">
                <div className="h-2 w-2 rounded-full bg-accent animate-pulse" />
                <p className="text-sm text-ink">Esperando la conexión…</p>
              </div>

              <ol className="space-y-4 text-ink-muted">
                <li className="flex gap-3">
                  <span className="text-ink font-semibold">1.</span>
                  <div className="space-y-2">
                    <p>
                      Abre el chat con{" "}
                      <span className="text-ink">@{pending.botUsername}</span>{" "}
                      y toca <b className="text-ink">Iniciar</b>.
                    </p>
                    <a
                      href={pending.url}
                      target="_blank"
                      rel="noreferrer"
                      className="inline-flex items-center gap-2 min-h-11 px-4 rounded-lg text-[15px] font-semibold bg-accent text-on-accent hover:bg-accent/85 transition-colors"
                    >
                      <ExternalLink size={16} />
                      Abrir Telegram
                    </a>
                  </div>
                </li>
                <li className="flex gap-3">
                  <span className="text-ink font-semibold">2.</span>
                  <div className="space-y-2 w-full">
                    <p>
                      Si el bot no te confirma la conexión, envíale este código:
                    </p>
                    <div className="flex flex-wrap items-center gap-2">
                      <code className="px-4 py-2 rounded-lg bg-app border border-edge text-xl font-semibold tracking-[0.2em] text-ink select-all">
                        {pending.displayCode}
                      </code>
                      <GlassButton
                        variant="secondary"
                        onClick={copyCode}
                      >
                        <Copy size={16} />
                        Copiar
                      </GlassButton>
                    </div>
                  </div>
                </li>
              </ol>

              <div className="flex items-center justify-between gap-3 pt-3 border-t border-edge-soft">
                <p className="text-sm text-ink-subtle">
                  El código expira en 15 minutos.
                </p>
                <GlassButton
                  variant="ghost"
                  onClick={() => {
                    stopPolling();
                    setPending(null);
                  }}
                >
                  Cancelar
                </GlassButton>
              </div>
            </div>
          ) : (
            <div className="flex flex-col sm:flex-row sm:items-center gap-4 justify-between">
              <div className="flex items-center gap-3">
                <div>
                  <p className="font-semibold text-ink">No conectado</p>
                  <p className="text-sm text-ink-subtle">
                    {botConfigured
                      ? "Conecta tu cuenta en un toque."
                      : "El bot aún no está configurado en el servidor."}
                  </p>
                </div>
              </div>
              <GlassButton
                onClick={handleConnect}
                disabled={busy || !botConfigured}
              >
                <Send size={16} />
                {busy ? "Generando…" : "Conectar Telegram"}
              </GlassButton>
            </div>
          )}
        </GlassCard>

        <section className="space-y-3">
          <SectionHeading>Qué le puedes decir</SectionHeading>
          <ul className="border-t border-edge-soft">
            {examples.map(({ icon: Icon, text }) => (
              <li
                key={text}
                className="flex items-center gap-3 py-3 border-b border-edge-soft"
              >
                <Icon size={18} className="text-ink-subtle shrink-0" />
                {text}
              </li>
            ))}
          </ul>
          <p className="text-sm text-ink-subtle text-pretty">
            El bot tiene las mismas capacidades que el chat de la app: crear,
            consultar, corregir y borrar movimientos, cuentas, metas, categorías
            y recurrentes. Comandos: /nuevo, /ayuda, /desvincular.
          </p>
        </section>
      </div>
    </div>
  );
}
