"use client";

import { useChatContext } from "../contexts/ChatContext";
import { ArrowUp, MessageCircle } from "lucide-react";
import { useState, useEffect } from "react";

export default function ChatInputFloating() {
  const { sendMessage, setIsSheetOpen, isSheetOpen } = useChatContext();
  const [input, setInput] = useState("");
  const [bottomOffset, setBottomOffset] = useState(24);

  useEffect(() => {
    const vv = window.visualViewport;
    if (!vv) return;

    const onResize = () => {
      const keyboardHeight = window.innerHeight - vv.height - vv.offsetTop;
      setBottomOffset(keyboardHeight > 0 ? keyboardHeight + 8 : 24);
    };

    vv.addEventListener("resize", onResize);
    vv.addEventListener("scroll", onResize);
    return () => {
      vv.removeEventListener("resize", onResize);
      vv.removeEventListener("scroll", onResize);
    };
  }, []);

  if (isSheetOpen) return null;

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!input.trim()) return;
    sendMessage({ text: input });
    setInput("");
    setIsSheetOpen(true);
  };

  return (
    <div
      className="fixed inset-x-0 md:left-56 z-40 mx-auto w-full md:w-auto max-w-3xl px-4 transition-[bottom] duration-150"
      style={{ bottom: `${bottomOffset}px` }}
    >
      <form
        onSubmit={handleSubmit}
        className="flex items-center gap-3 h-14 pl-4 pr-2 bg-surface-strong border border-edge rounded-xl
          focus-within:border-accent transition-colors"
      >
        <MessageCircle
          size={20}
          aria-hidden="true"
          className="shrink-0 text-ink-muted"
        />
        <input
          value={input}
          onChange={(e) => setInput(e.target.value)}
          aria-label="Pregunta para tu asistente financiero"
          placeholder="Pregúntale a tu asistente financiero…"
          className="focus:outline-none flex-1 min-w-0 h-full bg-transparent
            text-base md:text-[15px] text-ink placeholder:text-ink-muted"
        />
        <button
          type="button"
          onClick={() => setIsSheetOpen(true)}
          className="hidden md:block shrink-0 h-10 px-3 rounded-lg text-sm font-medium text-ink
            hover:bg-edge transition-colors cursor-pointer"
        >
          Ver chat
        </button>
        <button
          type="submit"
          disabled={!input.trim()}
          className="shrink-0 h-10 w-10 flex items-center justify-center rounded-lg
            bg-accent text-on-accent hover:bg-accent/85
            disabled:bg-edge disabled:text-ink-muted disabled:cursor-not-allowed
            transition-colors cursor-pointer"
        >
          <ArrowUp size={18} strokeWidth={2.25} />
          <span className="sr-only">Enviar</span>
        </button>
      </form>
    </div>
  );
}
