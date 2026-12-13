import type { Metadata } from "next";
import type { ReactNode } from "react";
import "./globals.css";
import "./auth.css";
import "./admin.css";
import { Providers } from "./providers";

export const metadata: Metadata = {
  title: {
    default: "NeuroAI | Secure Clinical Platform",
    template: "%s | NeuroAI",
  },
  description: "AI-assisted screening and clinical workflow platform for ASD and ADHD.",
  applicationName: "NeuroAI",
  robots: { index: false, follow: false },
};

export const viewport = {
  width: "device-width",
  initialScale: 1,
  themeColor: "#FFFFFF",
};

export default function RootLayout({ children }: Readonly<{ children: ReactNode }>) {
  return (
    <html
      lang="en"
      data-theme="light"
      className="h-full antialiased"
      data-scroll-behavior="smooth"
      suppressHydrationWarning
    >
      <body className="min-h-full bg-white text-slate-900 antialiased">
        <Providers>{children}</Providers>
      </body>
    </html>
  );
}
