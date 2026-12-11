"use client";

import Link from "next/link";
import { useState } from "react";
import type { Opportunity, Source } from "../../api";
import { ImportForm } from "../../import-form";
import { useApi } from "../../use-api";

export default function ImportPage() {
  const sources = useApi<Source[]>("/api/v1/sources");
  const [saved, setSaved] = useState<Opportunity | null>(null);
  return <div className="stack">
    <header className="heading"><div><h1>Importar oportunidade</h1><p>Cole o anúncio ou preencha os dados manualmente.</p></div>
      <Link href="/opportunities" className="btn">Voltar à lista</Link></header>
    {saved && <div className="row"><Link href={`/opportunities/${saved.id}`} className="link">Abrir {saved.data.title}</Link></div>}
    {sources?.error ? <p role="alert" className="error">{sources.error}</p> : sources?.value
      ? <ImportForm sources={sources.value} onSaved={setSaved} /> : <p role="status">Carregando origens…</p>}
  </div>;
}
