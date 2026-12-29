"use client";

import { UserButton } from "@clerk/nextjs";
import { Home, List, Tags, Repeat, Send, BellRing } from "lucide-react";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { useEffect, useState } from "react";

export const navLinks = [
  { href: "/home", label: "Inicio", icon: Home },
  { href: "/data", label: "Datos", icon: List },
  { href: "/recurring", label: "Recurrentes", icon: Repeat },
  { href: "/categories", label: "Categorías", icon: Tags },
  { href: "/telegram", label: "Telegram", icon: Send },
  { href: "/notificaciones", label: "Notificaciones", icon: BellRing },
  /*  { href: "/analysis", label: "Análisis", icon: BarChart3 }, */
];

export const Sidebar = () => {
  const [selectedPage, setSelectedPage] = useState<string>();
  const pathname = usePathname();
  const page = pathname.split("/")[1];

  useEffect(() => {
    setSelectedPage(page);
  }, [page]);

  return (
    <aside className="fixed top-0 left-0 flex flex-col bg-app-secondary h-screen w-56 px-4 py-8">
      {/* Logo */}
      <div className="px-3 pb-7">
        <span className="text-2xl font-extrabold text-ink tracking-[-0.03em]">
          finansia
        </span>
      </div>

      {/* Navigation */}
      <nav aria-label="Principal" className="flex-1 space-y-0.5">
        {navLinks.map(({ href, label, icon: Icon }) => {
          const isActive = href.slice(1) === selectedPage;
          return (
            <Link
              key={href}
              href={href}
              aria-current={isActive ? "page" : undefined}
              className={`w-full flex items-center gap-3 px-3 h-11 rounded-lg text-[15px] transition-colors
                ${
                  isActive
                    ? "bg-surface-strong text-ink font-semibold"
                    : "text-ink-muted hover:text-ink hover:bg-surface"
                }`}
            >
              <Icon size={18} strokeWidth={1.75} className="shrink-0" />
              <span>{label}</span>
            </Link>
          );
        })}
      </nav>

      {/* Footer */}
      <div className="px-3">
        <UserButton />
      </div>
    </aside>
  );
};
