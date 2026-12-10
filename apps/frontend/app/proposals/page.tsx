"use client";

import Link from "next/link";
import { useState } from "react";
import { states, type ProposalList, type ProposalState } from "../intelligence";
import { date } from "../presentation";
import { useApi } from "../use-api";

export default function ProposalsPage() {
  const [status, setStatus] = useState<ProposalState>("DRAFT");
  const [page, setPage] = useState(0);
  const proposals = useApi<ProposalList>(`/api/v1/proposals?status=${status}&page=${page}`);
  return <div className="stack">
    <header className="heading"><div><h1>Propostas</h1><p>Revise, aprove e copie suas propostas.</p></div>
      <Link className="btn primary" href="/opportunities">Escolher oportunidade</Link></header>
    <div className="row" aria-label="Situação das propostas">
      {Object.entries({ DRAFT: "Rascunhos", APPROVED: "Aprovadas", ARCHIVED: "Arquivadas" }).map(([key, label]) =>
        <button className="btn" key={key} aria-pressed={status === key} onClick={() => { setStatus(key as ProposalState); setPage(0); }}>{label}</button>)}
    </div>
    {proposals?.error ? <p role="alert" className="error">{proposals.error}</p> : !proposals?.value
      ? <p role="status">Carregando propostas…</p> : proposals.value.items.length === 0
        ? <p className="panel muted">Nenhuma proposta nesta situação.</p>
        : <div className="table-wrap"><table className="responsive-table">
          <thead><tr><th>Oportunidade</th><th>Situação</th><th>Atualização</th></tr></thead>
          <tbody>{proposals.value.items.map(item => <tr key={item.id}>
            <td className="title-cell"><Link className="link" href={`/proposals/${item.id}`}>{item.title}</Link></td>
            <td data-label="Situação">{states[item.status]}</td><td data-label="Atualização">{date(item.updatedAt)}</td>
          </tr>)}</tbody>
        </table></div>}
    {(page > 0 || proposals?.value?.more) && <nav className="row" aria-label="Paginação de propostas">
      <button className="btn" disabled={page === 0} onClick={() => setPage(page - 1)}>Anterior</button>
      <small>Página {page + 1}</small><button className="btn" disabled={!proposals?.value?.more} onClick={() => setPage(page + 1)}>Próxima</button>
    </nav>}
  </div>;
}
