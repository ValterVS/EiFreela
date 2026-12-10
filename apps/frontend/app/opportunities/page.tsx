"use client";

import Link from "next/link";
import { useState, type FormEvent } from "react";
import { api, message, type Opportunity, type OpportunityPage, type Source } from "../api";
import { budget, date, statusLabels } from "../presentation";
import { json, useApi } from "../use-api";

export default function Opportunities() {
  const [filters, setFilters] = useState("");
  const [archive, setArchive] = useState(false);
  const [page, setPage] = useState(0);
  const [revision, setRevision] = useState(0);
  const [pending, setPending] = useState<string | null>(null);
  const [error, setError] = useState("");
  const list = useApi<OpportunityPage>(`/api/v1/opportunities?page=${page}&size=12&archived=${archive}&${filters}`, revision);
  const sources = useApi<Source[]>("/api/v1/sources");

  function apply(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const values = new URLSearchParams();
    new FormData(event.currentTarget).forEach((value, key) => {
      if (typeof value === "string" && value.trim()) values.set(key, value.trim());
    });
    setPage(0);
    setFilters(values.toString());
  }

  async function organize(item: Opportunity, change: { favorite?: boolean; archived?: boolean }) {
    setError("");
    setPending(item.id);
    try {
      await api(`/api/v1/opportunities/${item.id}/organization`, json("PATCH", change));
      if (page > 0 && list?.value?.items.length === 1 && (change.archived !== undefined || filters.includes("favorite=true"))) {
        setPage(page - 1);
      }
      setRevision(revision + 1);
    } catch (cause) {
      setError(message(cause));
    } finally {
      setPending(null);
    }
  }

  return <div className="stack">
    <header className="heading">
      <div><h1>Oportunidades</h1><p>Pesquise sua lista e organize os projetos de interesse.</p></div>
      <Link className="btn primary" href="/opportunities/import">Importar oportunidade</Link>
    </header>
    <form className="panel compact" onSubmit={apply}>
      <div className="filters">
        <label className="search">Pesquisar por título ou descrição<input name="q" type="search" maxLength={200} placeholder="Ex.: integração de API" /></label>
        <label>Fonte<select name="source"><option value="">Todas</option>{sources?.value?.map(source => <option key={source.code} value={source.code}>{source.name}</option>)}</select></label>
        <label>Categoria<input name="category" maxLength={120} placeholder="Todas" /></label>
        <label>Status<select name="status"><option value="">Todos</option>{Object.entries(statusLabels).map(([code, label]) => <option key={code} value={code}>{label}</option>)}</select></label>
        <label>Orçamento mínimo<input name="minBudget" type="number" min="0" step=".01" /></label>
        <label>Orçamento máximo<input name="maxBudget" type="number" min="0" step=".01" /></label>
        <label>Moeda<input name="currency" pattern="[A-Z]{3}" maxLength={3} placeholder="BRL" /></label>
        <label>Ordenar por<select name="order"><option value="OBSERVED">Última observação</option><option value="PUBLISHED">Publicação</option><option value="UPDATED">Última atualização</option><option value="MATCHING">Compatibilidade</option></select></label>
        <label>Compatibilidade mínima<input name="minMatch" type="number" min="0" max="100" /></label>
        <label>Cobertura mínima (%)<input name="minCoverage" type="number" min="0" max="100" /></label>
        <label>Favoritos<select name="favorite"><option value="">Todos</option><option value="true">Somente favoritos</option></select></label>
      </div>
      <div className="row"><button className="btn primary" type="submit">Aplicar filtros</button>
        <button className="btn" type="reset" onClick={() => { setFilters(""); setPage(0); }}>Limpar</button></div>
    </form>
    <section className="compact" aria-label="Resultados">
      <div className="heading">
        <div className="row" aria-label="Organização">
          <button className="btn" type="button" aria-pressed={!archive} onClick={() => { setArchive(false); setPage(0); }}>Ativas</button>
          <button className="btn" type="button" aria-pressed={archive} onClick={() => { setArchive(true); setPage(0); }}>Arquivadas</button>
        </div>
        {list?.value && <small>{list.value.totalElements} {list.value.totalElements === 1 ? "oportunidade" : "oportunidades"}</small>}
      </div>
      {error && <p role="alert" className="error">{error}</p>}
      {list?.error ? <div className="panel row"><p role="alert" className="error">{list.error}</p>
        <button className="btn" onClick={() => setRevision(revision + 1)}>Tentar novamente</button></div>
        : !list?.value ? <p className="panel" role="status">Carregando oportunidades…</p>
        : !list.value.items.length ? <p className="panel muted">Nenhuma oportunidade para os filtros selecionados.</p>
        : <div className="table-wrap"><table className="responsive-table">
          <thead><tr><th>Oportunidade</th><th>Status</th><th>Orçamento</th><th>Publicação</th><th>Compatibilidade</th><th>Ações</th></tr></thead>
          <tbody>{list.value.items.map(item => <tr key={item.id}>
            <td className="title-cell"><Link href={`/opportunities/${item.id}`} className="link">{item.data.title}</Link>
              <small>{sources?.value?.find(source => source.code === item.sourceCode)?.name ?? item.sourceCode}
                {item.data.category && ` · ${item.data.category}`}</small></td>
            <td data-label="Status"><span className="chip">{statusLabels[item.data.status ?? "UNKNOWN"]}</span></td>
            <td data-label="Orçamento">{budget(item.data)}</td>
            <td data-label="Publicação">{date(item.data.publishedAt)}</td>
            <td data-label="Compatibilidade">{item.matchingStale ? <span>Desatualizada</span> : item.matchingScore == null
              ? <span>Não avaliada</span> : <><strong>{item.matchingScore}/100</strong><small>{item.matchingCoverage}% de cobertura</small></>}</td>
            <td className="table-actions"><div className="row">
              <button className="btn favorite" aria-pressed={item.favorite} aria-label={`Favorito: ${item.data.title}`}
                disabled={pending !== null} onClick={() => organize(item, { favorite: !item.favorite })}>{item.favorite ? "★" : "☆"}</button>
              <button className="btn" disabled={pending !== null} onClick={() => organize(item, { archived: !item.archived })}>
                {item.archived ? "Restaurar" : "Arquivar"}
              </button>
            </div></td>
          </tr>)}</tbody>
        </table></div>}
      {list?.value && list.value.totalPages > 1 && <nav className="row" aria-label="Paginação">
        <button className="btn" disabled={page === 0} onClick={() => setPage(page - 1)}>Anterior</button>
        <small>Página {page + 1} de {list.value.totalPages}</small>
        <button className="btn" disabled={page + 1 >= list.value.totalPages} onClick={() => setPage(page + 1)}>Próxima</button>
      </nav>}
    </section>
  </div>;
}
