"use client";

import { Menu, X, MessageCircle } from "lucide-react";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { useEffect, useState } from "react";
import { navLinks } from "./Sidebar";
import { useChatContext } from "../contexts/ChatContext";

const iconButton =
  "w-11 h-11 flex items-center justify-center rounded-lg text-ink-muted hover:text-ink hover:bg-surface transition-colors cursor-pointer";

export default function Navbar() {
  const [selectedPage, setSelectedPage] = useState<string>();
  const [isMenuOpen, setIsMenuOpen] = useState(false);
  const { setIsSheetOpen } = useChatContext();

  const pathname = usePathname();
  const page = pathname.split("/")[1];

  useEffect(() => {
    setSelectedPage(page);
  }, [page]);

  return (
    <header className="fixed w-full bg-app-secondary z-50">
      <div className="flex items-center justify-between px-2 h-14">
        <button onClick={() => setIsMenuOpen(true)} aria-label="Abrir menú" className={iconButton}>
          <Menu size={22} />
        </button>

        <span className="absolute left-1/2 -translate-x-1/2 text-xl font-extrabold text-ink tracking-[-0.03em]">
          finansia
        </span>

        <button onClick={() => setIsSheetOpen(true)} aria-label="Abrir asistente" className={iconButton}>
          <MessageCircle size={22} />
        </button>
      </div>

      {isMenuOpen && (
        <div className="fixed inset-0 bg-app-secondary z-50">
          <div className="flex flex-col h-full">
            <div className="flex h-14 items-center justify-between pl-5 pr-2">
              <span className="text-xl font-extrabold text-ink tracking-[-0.03em]">finansia</span>
              <button
                onClick={() => setIsMenuOpen(false)}
                aria-label="Cerrar menú"
                className={iconButton}
              >
                <X size={22} />
              </button>
            </div>

            <nav aria-label="Principal" className="flex-1 px-2 py-3 space-y-0.5">
              {navLinks.map(({ href, label, icon: Icon }) => {
                const isActive = href.slice(1) === selectedPage;
                return (
                  <Link
                    key={href}
                    href={href}
                    onClick={() => setIsMenuOpen(false)}
                    aria-current={isActive ? "page" : undefined}
                    className={`w-full flex items-center gap-3.5 px-3 h-12 rounded-lg text-[17px] transition-colors
                      ${isActive
                        ? "bg-surface-strong text-ink font-semibold"
                        : "text-ink-muted hover:text-ink hover:bg-surface"
                      }`}
                  >
                    <Icon size={20} strokeWidth={1.75} className="shrink-0" />
                    <span>{label}</span>
                  </Link>
                );
              })}
            </nav>
          </div>
        </div>
      )}
    </header>
  );
}
