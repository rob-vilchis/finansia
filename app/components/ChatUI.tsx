"use client";

import { useChat } from "@ai-sdk/react";
import { UIMessage } from "ai";
import { ArrowUp } from "lucide-react";
import { useState, useRef, useEffect, useCallback } from "react";
import Markdown from "react-markdown";
import remarkGfm from "remark-gfm";

type UseChatReturn = ReturnType<typeof useChat>;
type SendMessage = UseChatReturn["sendMessage"];
type MessagePart = UIMessage["parts"][number];

interface ChatUIProps {
  messages: UIMessage[];
  sendMessage: SendMessage;
}

const SUGGESTIONS = [
  "¿Cuánto gasté este mes?",
  "Crear un gasto de $250 en comida",
  "Muéstrame mis últimas transferencias",
  "Resumen de mis finanzas",
];

export default function ChatUI({ messages, sendMessage }: ChatUIProps) {
  const [input, setInput] = useState("");
  const messagesEndRef = useRef<HTMLDivElement>(null);
  const textareaRef = useRef<HTMLTextAreaElement>(null);

  const autoResize = useCallback(() => {
    const el = textareaRef.current;
    if (el) {
      el.style.height = "auto";
      el.style.height = Math.min(el.scrollHeight, 160) + "px";
    }
  }, []);

  const scrollToBottom = () => {
    messagesEndRef.current?.scrollIntoView({ behavior: "smooth" });
  };

  useEffect(() => {
    scrollToBottom();
  }, [messages]);

  const submit = (text: string) => {
    if (!text.trim()) return;
    sendMessage({ text });
    setInput("");
    if (textareaRef.current) textareaRef.current.style.height = "auto";
  };

  return (
    <div className="flex flex-col h-full w-full">
      {/* Messages area */}
      <div className="flex-1 overflow-y-auto px-1 py-2 min-h-0">
        {messages.length === 0 ? (
          <div className="flex flex-col justify-end h-full px-1 pb-2">
            <h3 className="text-xl font-bold text-ink mb-3">
              ¿En qué te ayudo?
            </h3>
            {SUGGESTIONS.map((s) => (
              <button
                key={s}
                onClick={() => submit(s)}
                className="min-h-11 py-2.5 text-left text-ink-muted border-b border-edge-soft
                  hover:text-ink hover:bg-surface transition-colors cursor-pointer"
              >
                {s}
              </button>
            ))}
          </div>
        ) : (
          <div className="space-y-3">
            {messages.map((message: UIMessage) => (
              <div
                key={message.id}
                className={`flex ${message.role === "user" ? "justify-end" : "justify-start"}`}
              >
                <div
                  className={`max-w-[85%] rounded-xl px-4 py-2.5 text-[15px] leading-relaxed ${
                    message.role === "user"
                      ? "bg-accent-soft text-ink"
                      : "bg-surface-strong text-ink"
                  }`}
                >
                  {message.parts.map((part: MessagePart, index: number) =>
                    part.type === "text" ? (
                      <div
                        key={index}
                        className="prose prose-sm prose-invert max-w-none
                          prose-p:my-1.5 prose-headings:text-ink prose-headings:font-semibold
                          prose-strong:text-ink prose-a:text-accent
                          prose-table:my-2 prose-th:text-ink prose-th:font-medium
                          prose-th:border-edge prose-td:border-edge prose-td:text-ink prose-p:text-ink prose-li:text-ink
                          prose-code:text-accent prose-code:bg-surface-strong prose-code:px-1
                          prose-code:py-0.5 prose-code:rounded prose-code:before:content-none
                          prose-code:after:content-none"
                      >
                        <Markdown remarkPlugins={[remarkGfm]}>{part.text}</Markdown>
                      </div>
                    ) : null,
                  )}
                </div>
              </div>
            ))}
            <div ref={messagesEndRef} />
          </div>
        )}
      </div>

      {/* Input */}
      <form
        onSubmit={(e) => {
          e.preventDefault();
          submit(input);
        }}
        className="pt-3 pb-1"
      >
        <div className="relative flex items-end bg-surface border border-edge
          rounded-xl focus-within:border-accent transition-colors overflow-hidden">
          <textarea
            ref={textareaRef}
            value={input}
            onChange={(e) => {
              setInput(e.target.value);
              autoResize();
            }}
            onKeyDown={(e) => {
              if (e.key === "Enter" && !e.shiftKey) {
                e.preventDefault();
                submit(input);
              }
            }}
            placeholder="Pregunta sobre tus gastos..."
            className="min-h-[48px] max-h-[160px] w-full bg-transparent px-4 py-3 pr-12
              text-base md:text-[15px] text-ink placeholder:text-ink-faint focus:outline-none resize-none"
            rows={1}
          />
          <button
            type="submit"
            disabled={!input.trim()}
            className="absolute right-1 bottom-1 h-11 w-11 md:right-1.5 md:bottom-1.5 md:h-9 md:w-9 flex items-center justify-center rounded-lg
              bg-accent text-on-accent hover:bg-accent/85
              disabled:bg-surface-strong disabled:text-ink-faint disabled:cursor-not-allowed
              transition-colors cursor-pointer"
          >
            <ArrowUp className="w-4 h-4" />
            <span className="sr-only">Enviar</span>
          </button>
        </div>
      </form>
    </div>
  );
}
