"use client";

import Link from "next/link";
import { useState } from "react";
import { commercialStates, type Application, type Page, type State } from "../commercial-model";
import { date } from "../presentation";
import { useApi } from "../use-api";

export default function ApplicationsPage() {
  const [view,setView] = useState<"board" | "table">("board");
  const [state,setState] = useState("");
  const [page,setPage] = useState(0);
  const entries = useApi<Page<Application>>(`/api/v1/commercial/applications?page=${page}${state ? `&state=${state}` : ""}`);
  const items = entries?.value?.items ?? [];
  const columns = state ? [state as State] : Object.keys(commercialStates) as State[];
  return <div className="stack">
    <header className="heading"><div><h1>Candidaturas</h1><p>Acompanhe propostas, negociações e projetos contratados.</p></div>
      <Link className="btn primary" href="/opportunities">Escolher oportunidade</Link></header>
    <div className="row">
      <button className="btn" aria-pressed={view==="board"} onClick={()=>setView("board")}>Kanban</button>
      <button className="btn" aria-pressed={view==="table"} onClick={()=>setView("table")}>Tabela</button>
      <label>Estado<select value={state} onChange={e=>{setState(e.target.value);setPage(0);}}>
        <option value="">Todos</option>{Object.entries(commercialStates).map(([key,label])=><option key={key} value={key}>{label}</option>)}
      </select></label>
    </div>
    {entries?.error ? <p role="alert" className="error">{entries.error}</p> : !entries?.value ? <p role="status">Carregando candidaturas…</p>
      : items.length===0 ? <p className="panel muted">Nenhuma candidatura neste recorte. Abra uma oportunidade e selecione Acompanhar candidatura.</p>
      : view==="board" ? <div className="kanban" role="region" aria-label="Quadro de candidaturas" tabIndex={0}>
        {columns.map(column=><section className="panel compact" key={column}>
          <h2>{commercialStates[column]}</h2>
          {items.filter(item=>item.state===column).map(item=><div className="kanban-item" key={item.id}>
            <Link className="link" href={`/applications/${item.id}`}>{item.title}</Link>
            {item.data.nextStep && <small>{item.data.nextStep}</small>}
          </div>)}
          {!items.some(item=>item.state===column) && <small>Sem registros nesta página</small>}
        </section>)}
      </div> : <div className="table-wrap"><table className="responsive-table">
        <thead><tr><th>Oportunidade</th><th>Estado</th><th>Próximo passo</th><th>Atualização</th></tr></thead><tbody>
        {items.map(item=><tr key={item.id}><td className="title-cell"><Link className="link" href={`/applications/${item.id}`}>{item.title}</Link></td>
          <td data-label="Estado">{commercialStates[item.state]}</td><td data-label="Próximo passo">{item.data.nextStep ?? "Não informado"}</td>
          <td data-label="Atualização">{date(item.updatedAt)}</td></tr>)}
      </tbody></table></div>}
    {(page>0 || entries?.value?.more) && <nav className="row" aria-label="Paginação de candidaturas">
      <button className="btn" disabled={page===0} onClick={()=>setPage(page-1)}>Anterior</button><small>Página {page+1}</small>
      <button className="btn" disabled={!entries?.value?.more} onClick={()=>setPage(page+1)}>Próxima</button>
    </nav>}
  </div>;
}
