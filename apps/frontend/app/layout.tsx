import type { Metadata } from "next";
import type { ReactNode } from "react";
import "@fontsource-variable/dm-sans";
import "./globals.css";
import { Shell } from "./shell";

export const metadata: Metadata = {
  title: "EiFreela",
  description: "Central pessoal de oportunidades freelancer",
};

const loadTheme = "try{var t=localStorage.getItem('eifreela-theme');if(t==='dark'||t==='light')document.documentElement.dataset.theme=t}catch{}";

export default function Layout({ children }: { children: ReactNode }) {
  return <html lang="pt-BR" suppressHydrationWarning><body>
    <script dangerouslySetInnerHTML={{ __html: loadTheme }} />
    <Shell>{children}</Shell>
  </body></html>;
}
