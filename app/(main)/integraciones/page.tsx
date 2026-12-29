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
    <div className="w-full max-w-3xl mx-auto px-5 md:px-10 pt-6 md:pt-9 pb-32 min-h-screen">
      <div className="space-y-9">
        <header>
          <h1 className="text-[1.75rem] md:text-[2rem] font-bold tracking-[-0.02em] leading-tight">Integraciones</h1>
          <p className="mt-2 text-ink-muted text-pretty">
            Conecta Finansia con tus otras apps para registrar y ordenar tus movimientos sin escribirlos.
          </p>
        </header>

        <ul className="border-t border-edge-soft">
          {integrations.map(({ href, title, description, icon: Icon, status, active }) => (
            <li key={href} className="border-b border-edge-soft">
              <Link
                href={href}
                className="py-4 flex items-center gap-4 transition-colors hover:bg-surface -mx-3 px-3 rounded-lg"
              >
                <Icon size={20} strokeWidth={1.75} className="shrink-0 text-ink-muted" />
                <div className="min-w-0 flex-1">
                  <p className="font-semibold text-ink">{title}</p>
                  <p className="text-sm text-ink-subtle text-pretty">{description}</p>
                  <p className={cn("mt-1 text-sm", active ? "text-income" : "text-ink-subtle")}>{status}</p>
                </div>
                <ChevronRight size={18} strokeWidth={1.75} className="shrink-0 text-ink-subtle" />
              </Link>
            </li>
          ))}
        </ul>
      </div>
    </div>
  );
}
