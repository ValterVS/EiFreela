"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { useSyncExternalStore, type ReactNode } from "react";

const links = [
  ["/", "Visão geral"],
  ["/opportunities", "Oportunidades"],
  ["/profile", "Perfil profissional"],
  ["/proposals", "Propostas"],
  ["/applications", "Candidaturas"],
  ["/commercial", "Inteligência comercial"],
  ["/notifications", "Notificações"],
  ["/settings", "Configurações"],
];

let volatileTheme = "system";

function themePreference() {
  try {
    const saved = localStorage.getItem("eifreela-theme");
    return saved === "dark" || saved === "light" ? saved : "system";
  } catch {
    return volatileTheme;
  }
}

function observeTheme(notify: () => void) {
  function sync() {
    document.documentElement.dataset.theme = themePreference();
    notify();
  }
  window.addEventListener("eifreela-theme", sync);
  window.addEventListener("storage", sync);
  return () => {
    window.removeEventListener("eifreela-theme", sync);
    window.removeEventListener("storage", sync);
  };
}

export function Shell({ children }: { children: ReactNode }) {
  const path = usePathname();
  const theme = useSyncExternalStore(observeTheme, themePreference, () => "system");
  return (
    <div className="shell">
      <a href="#main" className="skip btn">Pular para o conteúdo</a>
      <aside className="rail">
        <Link href="/" className="brand"><span className="brand-mark" aria-hidden="true">Ei</span>EiFreela</Link>
        <nav aria-label="Navegação principal">
          {links.map(([url, label]) => (
            <Link key={url} href={url} aria-current={(url === "/" ? path === url : path?.startsWith(url)) ? "page" : undefined}>
              {label}
            </Link>
          ))}
        </nav>
        <div className="theme">
          <label>Tema
            <select value={theme} onChange={(event) => {
              const value = event.currentTarget.value;
              volatileTheme = value;
              try { localStorage.setItem("eifreela-theme", value); } catch { /* The current view can still change. */ }
              document.documentElement.dataset.theme = value;
              window.dispatchEvent(new Event("eifreela-theme"));
            }}>
              <option value="system">Sistema</option><option value="light">Claro</option><option value="dark">Escuro</option>
            </select>
          </label>
        </div>
      </aside>
      <main id="main">{children}</main>
    </div>
  );
}
