import MonthStrip from "@/app/components/MonthStrip";
import { ArrowRight } from "lucide-react";
import Link from "next/link";

// Made-up month, labelled as an example on the page.
const EXAMPLE = [
  { name: "Vivienda", value: 9500 },
  { name: "Alimentación", value: 4820 },
  { name: "Restaurantes", value: 2960 },
  { name: "Transporte", value: 1740 },
  { name: "Servicios", value: 1385 },
  { name: "Ropa", value: 1150 },
  { name: "Salud", value: 890 },
  { name: "Ocio", value: 760 },
];

export default function SplashClient() {
  return (
    <main className="min-h-screen flex flex-col justify-center gap-12 md:gap-16 py-16">
      <div className="w-full max-w-6xl mx-auto px-5 md:px-10">
        <h1 className="text-6xl md:text-8xl font-extrabold tracking-[-0.04em] leading-none">
          finansia
        </h1>
        <p className="mt-5 text-xl md:text-2xl text-ink-muted">
          Tus finanzas personales, con IA.
        </p>
        <Link
          href="/sign-in"
          className="inline-flex items-center gap-2 min-h-12 mt-8 px-6 rounded-lg text-base font-semibold
            bg-accent text-on-accent hover:bg-accent/85 transition-colors"
        >
          Entrar
          <ArrowRight size={18} strokeWidth={2.25} />
        </Link>
      </div>
      <figure className="w-full max-w-6xl mx-auto px-5 md:px-10">
        <MonthStrip categories={EXAMPLE} income={32500} />
        <figcaption className="mt-3 text-sm text-ink-subtle">
          Un mes de ejemplo: lo que entró, en qué se fue y lo que queda.
        </figcaption>
      </figure>
    </main>
  );
}
