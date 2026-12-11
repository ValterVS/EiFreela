"use client";

import Link from "next/link";
import { useState } from "react";
import { message } from "../api";
import { deliveryLabels, notificationLabels, processLabels, type Notification, type Page, type Processing } from "../commercial-model";
import { date } from "../presentation";
import { useApi } from "../use-api";

export default function NotificationsPage() {
  const [tab,setTab]=useState<"notifications"|"processing">("notifications");
  const [page,setPage]=useState(0);
  const [revision,setRevision]=useState(0);
  const [unread,setUnread]=useState(false);
  const [error,setError]=useState("");
  const notifications=useApi<Page<Notification>>(`/api/v1/commercial/notifications?page=${tab==="notifications"?page:0}&unread=${unread}`,revision);
  const processing=useApi<Page<Processing>>(`/api/v1/commercial/processing?page=${tab==="processing"?page:0}`,revision);
  const active=tab==="notifications"?notifications:processing;
  async function read(id:string) {
    setError("");
    try {
      const response=await fetch(`/api/v1/commercial/notifications/${id}/read`,{method:"PATCH"});
      if (!response.ok) throw new Error("Não foi possível marcar a notificação.");
      setRevision(value=>value+1);
    } catch(cause){setError(message(cause));}
  }
  return <div className="stack">
    <header className="heading"><div><h1>Notificações</h1><p>Acompanhe alertas locais e oportunidades aguardando processamento.</p></div>
      <Link href="/settings/notifications" className="btn">Configurar notificações</Link></header>
    <div className="row">
      <button className="btn" aria-pressed={tab==="notifications"} onClick={()=>{setPage(0);setTab("notifications");}}>Caixa de entrada</button>
      <button className="btn" aria-pressed={tab==="processing"} onClick={()=>{setPage(0);setTab("processing");}}>Processamento</button>
      <button className="btn" onClick={()=>setRevision(revision+1)}>Atualizar</button>
      {tab==="notifications" && <label className="choice"><input type="checkbox" checked={unread}
        onChange={e=>{setPage(0);setUnread(e.target.checked);}} /> Apenas não lidas</label>}
    </div>
    {error && <p role="alert" className="error">{error}</p>}
    {active?.error ? <p role="alert" className="error">{active.error}</p> : !active?.value ? <p role="status">Carregando…</p>
      : active.value.items.length===0 ? <p className="panel muted">{tab==="notifications"?"Nenhuma notificação neste recorte.":"Nenhuma oportunidade na fila."}</p>
      : <ul className="panel plain-list">{tab==="notifications" ? notifications?.value?.items.map(entry=><li className="compact" key={entry.id}>
        <div className="heading"><div>
          <h2>{notificationLabels[entry.kind] ?? entry.kind}</h2>
          <Link className="link" href={`/opportunities/${entry.opportunityId}`}>{entry.title}</Link>
        </div><small>{date(entry.createdAt)} · {entry.source}</small></div>
        <small>Telegram: {deliveryLabels[entry.telegramState] ?? entry.telegramState}{entry.errorCode && ` · ${entry.errorCode}`}</small>
        {entry.detail && <p className="detail-text">{entry.detail}</p>}
        <div className="row">
          {entry.applicationId && <Link href={`/applications/${entry.applicationId}`} className="btn">Ver candidatura</Link>}
          {entry.proposalId && <Link href={`/proposals/${entry.proposalId}`} className="btn">Ver proposta</Link>}
          {!entry.readAt && <button className="btn" onClick={()=>read(entry.id)}>Marcar como lida</button>}
        </div>
      </li>) : processing?.value?.items.map(entry=><li className="compact" key={entry.snapshotId}>
        <div className="heading"><Link className="link" href={`/opportunities/${entry.opportunityId}`}>{entry.title}</Link>
          <span className="chip">{processLabels[entry.state] ?? entry.state}</span></div>
        <small>{date(entry.createdAt)}{entry.errorCode && ` · ${entry.errorCode}`}</small>
        {entry.state==="REVIEW" && <p className="muted">Abra o anúncio para revisar os requisitos ou autorizar a análise do trecho selecionado.</p>}
      </li>)}</ul>}
    {(page>0 || active?.value?.more) && <nav className="row" aria-label="Paginação de eventos">
      <button className="btn" disabled={page===0} onClick={()=>setPage(page-1)}>Anterior</button><small>Página {page+1}</small>
      <button className="btn" disabled={!active?.value?.more} onClick={()=>setPage(page+1)}>Próxima</button>
    </nav>}
  </div>;
}
