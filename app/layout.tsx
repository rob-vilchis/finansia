import { ClerkProvider } from "@clerk/nextjs";
import { dark } from "@clerk/themes";
import { Theme } from "@radix-ui/themes";
import "@radix-ui/themes/styles.css";
import type { Metadata } from "next";
import { Chivo, Geist_Mono } from "next/font/google";
import "./globals.css";

const chivo = Chivo({
  variable: "--font-chivo",
  subsets: ["latin"],
});

const geistMono = Geist_Mono({
  variable: "--font-geist-mono",
  subsets: ["latin"],
});

export const metadata: Metadata = {
  title: "Finansia",
  description: "Analiza tus finanzas personales con inteligencia artificial.",
};

// export const dynamic = "force-dynamic";

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return (
    <ClerkProvider appearance={{ baseTheme: dark }}>
      <html lang="es" className="dark" suppressHydrationWarning>
        <body
          className={`${chivo.variable} ${geistMono.variable} antialiased relative`}
        >
          <Theme appearance="dark" hasBackground={false}>{children}</Theme>
        </body>
      </html>
    </ClerkProvider>
  );
}
