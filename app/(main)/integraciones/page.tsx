import { GlassCard } from "@/app/components/ui/glass";
import { getNotificationToken } from "@/lib/services/notificationImport";
import { getRecentReceipts } from "@/lib/services/receiptImport";
import { getLinkByUserId } from "@/lib/services/telegram";
import { cn } from "@/lib/utils";
import { currentUser } from "@clerk/nextjs/server";
import { BellRing, ChevronRight, ReceiptText, Send, type LucideIcon } from "lucide-react";
import Link from "next/link";
import { redirect } from "next/navigation";

type Integration = {
  href: string;
  title: string;
  description: string;
  icon: LucideIcon;
  status: string;
  active: boolean;
};

export default async function IntegrationsPage() {
  const user = await currentUser();
  if (!user) redirect("/");

  const [telegramLink, token, receipts] = await Promise.all([
    getLinkByUserId(user.id),
    getNotificationToken(user.id),
    getRecentReceipts(user.id, 1),
  ]);

  const integrations: Integration[] = [
    {
      href: "/integraciones/telegram",
      title: "Telegram",
      description: "Registra gastos y pregunta por tus finanzas mandando un mensaje.",
      icon: Send,
      active: Boolean(telegramLink),
      status: telegramLink
        ? `Conectado${telegramLink.telegramUsername ? ` como @${telegramLink.telegramUsername}` : ""}`
        : "Sin conectar",
    },
    {
      href: "/integraciones/notificaciones",
      title: "Notificaciones",
      description: "Registra tus compras con las notificaciones de tus apps de banco en Android.",
      icon: BellRing,
      active: Boolean(token?.lastUsedAt),
      status: !token ? "Sin token" : token.lastUsedAt ? "Recibiendo notificaciones" : "Token listo, aún sin usar",
    },
    {
      href: "/integraciones/recibos",
      title: "Recibos de compras",
      description: "Usa los correos de Rappi y Amazon para nombrar y clasificar esos cargos.",
      icon: ReceiptText,
      active: receipts.length > 0,
      status: receipts.length > 0 ? "Recibiendo recibos" : "Sin conectar",
    },
  ];

  return (
    <div className="min-h-screen bg-app font-(family-name:--font-outfit) w-full px-5 md:px-10 py-8 pb-28">
      <div className="w-full max-w-2xl mx-auto space-y-6">
        <header>
          <h1 className="text-3xl md:text-4xl font-bold tracking-tight text-ink leading-none">Integraciones</h1>
          <p className="mt-3 text-sm text-ink-subtle">
            Conecta Finansia con tus otras apps para registrar y ordenar tus movimientos sin escribirlos.
          </p>
        </header>

        <GlassCard className="divide-y divide-edge-soft">
          {integrations.map(({ href, title, description, icon: Icon, status, active }) => (
            <Link
              key={href}
              href={href}
              className="p-4 flex items-center gap-4 hover:bg-surface-hover transition-colors first:rounded-t-xl last:rounded-b-xl"
            >
              <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-accent-soft border border-accent-border">
                <Icon size={16} className="text-accent" />
              </div>
              <div className="min-w-0 flex-1">
                <p className="text-sm font-medium text-ink">{title}</p>
                <p className="text-xs text-ink-subtle">{description}</p>
                <p className={cn("mt-1 text-[11px]", active ? "text-income" : "text-ink-faint")}>{status}</p>
              </div>
              <ChevronRight size={16} className="text-ink-faint shrink-0" />
            </Link>
          ))}
        </GlassCard>
      </div>
    </div>
  );
}
