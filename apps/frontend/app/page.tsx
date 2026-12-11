"use client";

import Link from "next/link";
import { useState } from "react";
import type { Opportunity, Source } from "./api";
import { date, sourceMode } from "./presentation";
import { useApi } from "./use-api";

type Overview = {
  counts: { total: number; open: number; favorites: number };
  distribution: { code: string; total: number }[];
  recent: Opportunity[];
  sources: Source[];
};

export default function Home() {
  const [revision, setRevision] = useState(0);
  const overview = useApi<Overview>("/api/v1/overview", revision);
  const health = useApi<{ status: string }>("/actuator/health", revision);
  const data = overview?.value;
  return <div className="stack">
    <header className="heading">
      <div><h1>Visão geral</h1><p role="status">{health === null ? "Verificando conexão…" : health.value?.status === "UP" ? "Backend disponível" : "Backend indisponível"}</p></div>
      <div className="row"><Link href="/commercial" className="btn">Indicadores comerciais</Link><Link href="/opportunities/import" className="btn primary">Importar oportunidade</Link></div>
    </header>
    {overview?.error ? <div className="panel compact">
      <p className="error" role="alert">{overview.error}</p>
      <div><button className="btn" onClick={() => setRevision(revision + 1)}>Tentar novamente</button></div>
    </div> : !data ? <p role="status">Carregando a visão geral…</p> : <>
      <section className="panel stats" aria-label="Indicadores de oportunidades">
        <div className="stat"><small>Cadastradas</small><strong>{data.counts.total}</strong></div>
        <div className="stat"><small>Abertas</small><strong>{data.counts.open}</strong></div>
        <div className="stat"><small>Favoritas ativas</small><strong>{data.counts.favorites}</strong></div>
      </section>
      <div className="grid-two">
        <section className="panel compact">
          <div className="heading"><h2>Importações recentes</h2><Link className="link" href="/opportunities">Ver todas</Link></div>
          {data.recent.length === 0 ? <p className="muted">Nenhuma oportunidade importada.</p> : <ul className="plain-list">
            {data.recent.map(item => <li key={item.id}>
              <Link className="link" href={`/opportunities/${item.id}`}>{item.data.title}</Link>
              <div><small>{data.sources.find(source => source.code === item.sourceCode)?.name ?? item.sourceCode} · {date(item.createdAt)}</small></div>
            </li>)}
          </ul>}
        </section>
        <section className="panel compact">
          <div className="heading"><h2>Oportunidades por fonte</h2><Link className="link" href="/settings">Ver fontes</Link></div>
          <ul className="plain-list">{data.sources.map(source => <li key={source.code}>
            <div className="heading"><strong>{source.name}</strong><span>{data.distribution.find(item => item.code === source.code)?.total ?? 0}</span></div>
            <small>{sourceMode(source)}</small>
          </li>)}</ul>
        </section>
      </div>
    </>}
  </div>;
}
