"use client";

import { useEffect, useState } from "react";
import { ChevronRight } from "lucide-react";
import TipDialog from "./TipDialog";
import { useToast } from "./GenericToast";
import { Skeleton } from "./LoadingSkeleton";
import { GlassButton, SectionHeading } from "./ui/glass";
import { ErrorState } from "./ui/states";

interface Tip {
  id: string;
  title: string;
  fullText: string;
  category: string;
  generatedAt: string;
  month: string;
}

export default function TipsList() {
  const [tips, setTips] = useState<Tip[]>([]);
  const [loading, setLoading] = useState(true);
  const [hasError, setHasError] = useState(false);
  const [generating, setGenerating] = useState(false);
  const [dialogOpen, setDialogOpen] = useState(false);
  const [selectedTip, setSelectedTip] = useState<Tip | null>(null);
  const { showToast } = useToast();

  const fetchTips = async () => {
    try {
      setLoading(true);
      setHasError(false);
      const response = await fetch("/api/tips");
      if (!response.ok) throw new Error("Failed to fetch tips");
      const data = await response.json();
      setTips(data);
    } catch (error) {
      console.error("Failed to fetch tips:", error);
      setHasError(true);
    } finally {
      setLoading(false);
    }
  };

  const generateNewTips = async () => {
    setGenerating(true);
    try {
      const response = await fetch("/api/cron/");
      if (response.ok) {
        const data = await response.json();
        if (data.tips) await fetchTips();
      } else {
        showToast({
          title: "Error al generar tips",
          message: "No se pudieron generar los tips. Intenta de nuevo.",
          variant: "error",
        });
      }
    } catch (error) {
      console.error("Failed to generate tips:", error);
      showToast({
        title: "Error al generar tips",
        message: "No se pudieron generar los tips. Intenta de nuevo.",
        variant: "error",
      });
    } finally {
      setGenerating(false);
    }
  };

  useEffect(() => {
    fetchTips();
  }, []);

  return (
    <div>
      <div className="flex items-center justify-between gap-3 min-h-11">
        <SectionHeading>Tips de esta semana</SectionHeading>
        <GlassButton
          variant="ghost"
          onClick={generateNewTips}
          disabled={generating}
          className="-mr-4"
        >
          {generating ? "Generando…" : "Generar nuevos"}
        </GlassButton>
      </div>

      {loading && tips.length === 0 ? (
        <div className="space-y-6 pt-4">
          {[1, 2, 3].map((i) => (
            <Skeleton key={i} />
          ))}
        </div>
      ) : hasError ? (
        <ErrorState
          compact
          message="No se pudieron cargar los tips."
          onRetry={fetchTips}
        />
      ) : tips.length === 0 ? (
        <p className="py-3 text-ink-subtle">
          Genera tips personalizados con base en tus gastos.
        </p>
      ) : (
        <ul>
          {tips.slice(0, 3).map((tip) => (
            <li key={tip.id}>
              <button
                type="button"
                onClick={() => {
                  setSelectedTip(tip);
                  setDialogOpen(true);
                }}
                className="w-full flex items-center justify-between gap-4 min-h-12 py-3 text-left
                  border-b border-edge-soft hover:bg-surface transition-colors cursor-pointer"
              >
                <span>{tip.title}</span>
                <ChevronRight
                  size={18}
                  aria-hidden="true"
                  className="shrink-0 text-ink-subtle"
                />
              </button>
            </li>
          ))}
        </ul>
      )}

      {selectedTip && (
        <TipDialog
          open={dialogOpen}
          onOpenChange={setDialogOpen}
          title={selectedTip.title}
          description={selectedTip.fullText}
          category={selectedTip.category}
        />
      )}
    </div>
  );
}
