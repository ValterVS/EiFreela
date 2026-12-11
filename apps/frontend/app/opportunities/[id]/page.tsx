"use client";

import Link from "next/link";
import { useParams } from "next/navigation";
import { useState } from "react";
import { api, message, type Opportunity, type Page, type Snapshot, type Source } from "../../api";
import { TrackOpportunity } from "../../applications/use-opportunity-application";
import { AnalysisPanel } from "../analysis-panel";
import { ImportForm } from "../../import-form";
import { budget, date, safeLink, statusLabels } from "../../presentation";
import { json, useApi } from "../../use-api";

export default function OpportunityDetail() {
  const { id } = useParams<{ id: string }>();
  const [revision, setRevision] = useState(0);
  const [page, setPage] = useState(0);
  const [editing, setEditing] = useState(false);
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState("");
  const [error, setError] = useState("");
  const path = `/api/v1/opportunities/${encodeURIComponent(id)}`;
  const result = useApi<Opportunity>(path, revision);
  const history = useApi<Page<Snapshot>>(`${path}/snapshots?page=${page}&size=8`, revision);
  const sources = useApi<Source[]>("/api/v1/sources");
  const item = result?.value;

  async function organize(change: { favorite?: boolean; archived?: boolean }) {
    setBusy(true);
    setError("");
    try {
      await api(`${path}/organization`, json("PATCH", change));
      setRevision(revision + 1);
    } catch (cause) {
      setError(message(cause));
    } finally {
      setBusy(false);
    }
  }

  const sourceName = sources?.value?.find(source => source.code === item?.sourceCode)?.name ?? item?.sourceCode;
  return <div className="stack">
    <div><Link href="/opportunities" className="link">← Oportunidades</Link></div>
    {notice && <p role="status" className="success">{notice}</p>}
    {error && <p role="alert" className="error">{error}</p>}
    {result?.error ? <p role="alert" className="error">{result.error}</p> : !item ? <p role="status">Carregando oportunidade…</p> : <>
      <header className="heading">
        <div><h1>{item.data.title}</h1><p>{sourceName}{item.data.category && ` · ${item.data.category}`}{item.archived && " · Arquivada"}</p></div>
        <div className="row">
          <button className="btn" disabled={busy} aria-pressed={item.favorite} onClick={() => organize({ favorite: !item.favorite })}>{item.favorite ? "★ Favorita" : "☆ Favoritar"}</button>
          <button className="btn" disabled={busy} onClick={() => organize({ archived: !item.archived })}>{item.archived ? "Restaurar" : "Arquivar"}</button>
          <button className="btn primary" onClick={() => { setNotice(""); setEditing(!editing); }}>{editing ? "Cancelar edição" : "Editar"}</button>
        </div>
      </header>
      {editing ? sources?.value && <ImportForm sources={sources.value} item={item} onSaved={() => {
        setEditing(false);
        setPage(0);
        setNotice("Alterações salvas.");
        setRevision(revision + 1);
      }} /> : <section className="panel stack">
        <h2>Descrição</h2><p className="detail-text">{item.data.description}</p>
        <dl className="grid-two credentials">
          {Object.entries({
            "Status": statusLabels[item.data.status ?? "UNKNOWN"], "Orçamento": budget(item.data),
            "Propostas": item.data.proposalCount ?? "Desconhecidas", "Prazo": item.data.deadline ?? "Não informado",
            "Experiência": item.data.experienceLevel ?? "Não informada", "Publicação": date(item.data.publishedAt),
            "Última observação": date(item.lastObservedAt), "Última atualização": date(item.updatedAt),
          }).map(([label, value]) => <div key={label}><dt>{label}</dt><dd>{value}</dd></div>)}
        </dl>
        {safeLink(item.originalUrl) && <div><a className="link" href={safeLink(item.originalUrl)!} target="_blank" rel="noopener noreferrer">Abrir anúncio original</a></div>}
      </section>}
      <TrackOpportunity id={item.id} />
      <AnalysisPanel item={item} revision={revision} />
      <section className="panel compact">
        <h2>Histórico de alterações</h2>
        {history?.error ? <p role="alert" className="error">{history.error}</p> : !history?.value ? <p role="status">Carregando histórico…</p>
          : history.value.items.length === 0 ? <p className="muted">Nenhuma observação registrada.</p> : <ul className="plain-list">
            {history.value.items.map(entry => <li key={entry.id}><details>
              <summary>{date(entry.observedAt)} · {entry.state.data.title}</summary>
              <p className="detail-text">{entry.state.data.description}</p>
              <dl className="grid-two credentials">
                {Object.entries({ "Orçamento": budget(entry.state.data), "Status": statusLabels[entry.state.data.status ?? "UNKNOWN"],
                  "Categoria": entry.state.data.category ?? "Não informada", "Publicação": date(entry.state.data.publishedAt),
                  "Propostas": entry.state.data.proposalCount ?? "Desconhecidas", "Prazo": entry.state.data.deadline ?? "Não informado",
                  "Nível": entry.state.data.experienceLevel ?? "Não informado", "ID externo": entry.state.externalId ?? "Não informado",
                  "Link": entry.state.originalUrl }).map(([label, value]) => <div key={label}><dt>{label}</dt><dd>{value}</dd></div>)}
              </dl>
            </details></li>)}
          </ul>}
        {history?.value && history.value.totalPages > 1 && <nav className="row" aria-label="Paginação do histórico">
          <button className="btn" disabled={page === 0} onClick={() => setPage(page - 1)}>Anterior</button>
          <small>Página {page + 1} de {history.value.totalPages}</small>
          <button className="btn" disabled={page + 1 >= history.value.totalPages} onClick={() => setPage(page + 1)}>Próxima</button>
        </nav>}
      </section>
    </>}
  </div>;
}
