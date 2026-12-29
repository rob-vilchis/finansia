/**
 * One fixed color per category, so "Alimentación" looks the same in the month
 * strip, in the lists and in the Android app (`ui/CategoryColors.kt`).
 *
 * Cyan, green and rose are left out: they already mean "press here",
 * "income" and "overspent". Every color keeps at least 4.3:1 against the page.
 */
const KNOWN: Record<string, string> = {
  vivienda: "#a78bfa",
  alimentacion: "#f59e0b",
  restaurantes: "#2dd4bf",
  transporte: "#fb923c",
  servicios: "#6366f1",
  ropa: "#e879f9",
  salud: "#38bdf8",
  ocio: "#cbd5e1",
  educacion: "#facc15",
  familia: "#f9a8d4",
  telefonia: "#94a3b8",
  higiene: "#c4b5fd",
  otros: "#7b828c",
  "sin categoria": "#7b828c",
};

const PALETTE = Object.values(KNOWN).slice(0, 12);
const NONE = KNOWN.otros;

export function categoryColor(name: string | null | undefined): string {
  const key = (name ?? "")
    .trim()
    .toLowerCase()
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "");
  if (!key) return NONE;
  if (KNOWN[key]) return KNOWN[key];

  let hash = 0;
  for (const char of key) hash = (hash * 31 + char.charCodeAt(0)) % 997;
  return PALETTE[hash % PALETTE.length];
}
