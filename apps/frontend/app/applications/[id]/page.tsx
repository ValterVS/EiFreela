"use client";

import Link from "next/link";
import { useParams } from "next/navigation";
import { useState, type FormEvent } from "react";
import { api, message } from "../../api";
import { commercialStates, type Application, type ApplicationEvent, type Page, type ProposalVersion, type State } from "../../commercial-model";
import { money, numeric } from "../../intelligence";
import { date } from "../../presentation";
import { json, useApi } from "../../use-api";

function localTime(value: string | null) {
  if (!value) return "";
  const instant = new Date(value);
  return new Date(instant.getTime() - instant.getTimezoneOffset() * 60_000).toISOString().slice(0,16);
}
function transitions(state: State) {
  const options = Object.keys(commercialStates) as State[];
  const index = options.indexOf(state);
  const next = options[index+1];
  if (["COMPLETED","LOST","DISCARDED"].includes(state)) return [state];
  return [state,next,...(state==="SAVED"?["PROPOSAL_PREPARED" as State]:state==="CLIENT_RESPONDED"?["HIRED" as State]:[]),"LOST","DISCARDED"]
    .filter((value,index,all)=>all.indexOf(value)===index) as State[];
}

function Editor({initial, onSaved}:{initial:Application;onSaved:()=>void}) {
  const [state,setState]=useState(initial.state);
  const [error,setError]=useState("");
  const [busy,setBusy]=useState(false);
  const versions=useApi<ProposalVersion[]>(`/api/v1/commercial/applications/${initial.id}/proposal-versions`);
  const data=initial.data;
  async function save(event:FormEvent<HTMLFormElement>) {
    event.preventDefault();setError("");setBusy(true);
    const values=new FormData(event.currentTarget);
    const text=(key:string)=>String(values.get(key) ?? "").trim() || null;
    const selected=text("proposal")?.split(":");
    try {
      await api(`/api/v1/commercial/applications/${initial.id}`,json("PUT",{
        revision:initial.revision,state,confirmSent:values.has("sent"),data:{
          proposal:selected?{id:selected[0],revision:Number(selected[1])}:data.proposal && !versions?.value?data.proposal:null,
          offered:numeric(values,"offered"),negotiated:numeric(values,"negotiated"),contracted:numeric(values,"contracted"),
          currency:text("currency")?.toUpperCase() ?? null,days:numeric(values,"days"),notes:text("notes"),
          nextStep:text("nextStep"),lossReason:text("lossReason"),
          reminder:text("reminder")?text("reminder")===localTime(data.reminder)?data.reminder:new Date(text("reminder")!).toISOString():null,
        },
      }));
      onSaved();
    } catch(cause){setError(message(cause));} finally{setBusy(false);}
  }
  return <form className="panel stack" onSubmit={save}>
    <h2>Registro comercial</h2><fieldset className="compact" disabled={busy}>
      <div className="grid-two">
        <label>Estado comercial<select value={state} onChange={e=>setState(e.target.value as State)}>
          {transitions(initial.state).map(value=><option key={value} value={value}>{commercialStates[value]}</option>)}
        </select></label>
        {versions?.value ? <label>Versão da proposta<select name="proposal" defaultValue={data.proposal?`${data.proposal.id}:${data.proposal.revision}`:""}>
          <option value="">Sem vínculo</option>
          {data.proposal && !versions.value.some(v=>v.proposalId===data.proposal?.id && v.revision===data.proposal.revision) &&
            <option value={`${data.proposal.id}:${data.proposal.revision}`}>Versão vinculada {data.proposal.revision}</option>}
          {versions.value.map(v=><option value={`${v.proposalId}:${v.revision}`} key={`${v.proposalId}:${v.revision}`}>
            {v.proposalId.slice(0,8)} · versão {v.revision} · {date(v.at)}
          </option>)}
        </select></label> : <small>{versions?.error ?? "Carregando versões de propostas…"}</small>}
        {(["offered","negotiated","contracted"] as const).map((key,index)=><label key={key}>{["Valor oferecido","Valor negociado","Valor contratado"][index]}
          <input name={key} type="number" min="0" step=".01" max="999999999999.99" defaultValue={data[key] ?? ""} />
        </label>)}
        <label>Moeda<input name="currency" placeholder="BRL" maxLength={3} pattern="[A-Za-z]{3}" defaultValue={data.currency ?? ""} /></label>
        <label>Prazo (dias)<input name="days" type="number" min="1" max="3650" defaultValue={data.days ?? ""} /></label>
        <label>Lembrete<input name="reminder" type="datetime-local" defaultValue={localTime(data.reminder)} /></label>
      </div>
      {state==="PROPOSAL_SENT" && state!==initial.state && <label className="choice"><input type="checkbox" name="sent" required /> Confirmo o envio manual na plataforma.</label>}
      <label>Próximo passo<input name="nextStep" maxLength={300} defaultValue={data.nextStep ?? ""} /></label>
      <label>Anotações<textarea name="notes" rows={4} maxLength={6000} defaultValue={data.notes ?? ""} /></label>
      <label>Motivo de perda ou descarte<input name="lossReason" maxLength={400} defaultValue={data.lossReason ?? ""} /></label>
      <div><button className="btn primary" disabled={busy}>{busy?"Salvando…":"Salvar candidatura"}</button></div>
    </fieldset>
    {error && <p role="alert" className="error">{error}</p>}
  </form>;
}

export default function ApplicationPage() {
  const {id}=useParams<{id:string}>();
  const [revision,setRevision]=useState(0);
  const [page,setPage]=useState(0);
  const [notice,setNotice]=useState("");
  const path=`/api/v1/commercial/applications/${encodeURIComponent(id)}`;
  const result=useApi<Application>(path,revision);
  const history=useApi<Page<ApplicationEvent>>(`${path}/history?page=${page}`,revision);
  const entry=result?.value;
  return <div className="stack">
    <div><Link href="/applications" className="link">← Candidaturas</Link></div>
    {notice && <p role="status" className="success">{notice}</p>}
    {result?.error ? <p role="alert" className="error">{result.error}</p> : !entry ? <p role="status">Carregando candidatura…</p> : <>
      <header className="heading"><div><h1>{entry.title}</h1><p>{commercialStates[entry.state]}</p></div>
        <Link href={`/opportunities/${entry.opportunityId}`} className="btn">Ver oportunidade</Link></header>
      <Editor key={entry.revision} initial={entry} onSaved={()=>{setRevision(revision+1);setPage(0);setNotice("Candidatura salva.");}} />
      <section className="panel compact"><h2>Histórico da candidatura</h2>
        {history?.error ? <p role="alert" className="error">{history.error}</p> : <ul className="plain-list">
          {history?.value?.items.map(event=><li key={event.revision}><details>
            <summary>{event.transition?commercialStates[event.state]:"Dados atualizados"} · {date(event.at)}</summary>
            {event.data.nextStep && <p>Próximo passo: {event.data.nextStep}</p>}
            {event.data.notes && <p className="detail-text">{event.data.notes}</p>}
            {event.data.offered!==null && <p>Oferecido: {money(event.data.offered,event.data.currency)}</p>}
            {event.data.negotiated!==null && <p>Negociado: {money(event.data.negotiated,event.data.currency)}</p>}
            {event.data.contracted!==null && <p>Contratado: {money(event.data.contracted,event.data.currency)}</p>}
            {event.data.lossReason && <p>Motivo: {event.data.lossReason}</p>}
          </details></li>)}
        </ul>}
        {(page>0 || history?.value?.more) && <div className="row"><button className="btn" disabled={page===0} onClick={()=>setPage(page-1)}>Anterior</button>
          <button className="btn" disabled={!history?.value?.more} onClick={()=>setPage(page+1)}>Próxima</button></div>}
      </section>
    </>}
  </div>;
}
