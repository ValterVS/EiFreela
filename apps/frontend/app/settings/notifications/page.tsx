"use client";

import Link from "next/link";
import { useState, type FormEvent } from "react";
import { api, message, type Source } from "../../api";
import type { Preferences } from "../../commercial-model";
import { json, useApi } from "../../use-api";

function Form({initial,sources}:{initial:Preferences;sources:Source[]}) {
  const [saved,setSaved]=useState(initial);
  const [working,setWorking]=useState(false);
  const [notice,setNotice]=useState("");
  const [error,setError]=useState("");
  const data=saved.preferences.data;
  async function submit(event:FormEvent<HTMLFormElement>) {
    event.preventDefault();setWorking(true);setError("");setNotice("");
    const form=new FormData(event.currentTarget);
    const text=(key:string)=>String(form.get(key)??"").trim();
    try {
      setSaved(await api<Preferences>("/api/v1/commercial/settings",json("PUT",{revision:saved.preferences.revision,data:{
        telegram:form.has("telegram"),summaries:form.has("summaries"),minScore:Number(text("minScore")),
        minCoverage:Number(text("minCoverage")),minKnowledge:Number(text("minKnowledge")),sources:form.getAll("sources"),
        categories:text("categories").split(",").map(item=>item.trim()).filter(Boolean),mode:text("mode"),zone:text("zone"),
        quietStart:text("quietStart"),quietEnd:text("quietEnd"),digestTime:text("digestTime"),
      }})));
      setNotice("Preferências salvas.");
    } catch(cause){setError(message(cause));}finally{setWorking(false);}
  }
  return <form className="stack" onSubmit={submit}>
    <fieldset className="stack" disabled={working}>
      <section className="panel compact"><h2>Telegram</h2>
        <p role="status">{saved.telegramConfigured ? "Canal configurado no backend" : "Canal indisponível. Configure o bot e o chat no backend."}</p>
        <label className="choice"><input type="checkbox" name="telegram" defaultChecked={data.telegram} /> Autorizo o envio de alertas para o chat configurado.</label>
        <label className="choice"><input type="checkbox" name="summaries" defaultChecked={data.summaries} /> Permitir resumos aprovados individualmente.</label>
        <div className="grid-two">
          <label>Entrega<select name="mode" defaultValue={data.mode}><option value="IMMEDIATE">Imediata</option><option value="DIGEST">Resumo diário</option></select></label>
          <label>Fuso horário IANA<input name="zone" defaultValue={data.zone} required maxLength={80} /></label>
          <label>Início do horário silencioso<input name="quietStart" type="time" defaultValue={data.quietStart.slice(0,5)} required /></label>
          <label>Fim do horário silencioso<input name="quietEnd" type="time" defaultValue={data.quietEnd.slice(0,5)} required /></label>
          <label>Horário do resumo<input name="digestTime" type="time" defaultValue={data.digestTime.slice(0,5)} required /></label>
        </div>
      </section>
      <section className="panel compact"><h2>Relevância e filtros</h2>
        <div className="grid-two">
          <label>Compatibilidade mínima (%)<input name="minScore" type="number" min="0" max="100" required defaultValue={data.minScore} /></label>
          <label>Cobertura mínima (%)<input name="minCoverage" type="number" min="0" max="100" required defaultValue={data.minCoverage} /></label>
          <label>Requisitos conhecidos mínimos (%)<input name="minKnowledge" type="number" min="0" max="100" required defaultValue={data.minKnowledge} /></label>
          <label>Categorias desejadas<input name="categories" maxLength={2000} placeholder="Separe por vírgula" defaultValue={data.categories.join(", ")} /></label>
        </div><h3>Fontes desejadas</h3><small>Sem seleção, todas as fontes cadastradas são consideradas.</small>
        {sources.map(source=><label className="choice" key={source.code}><input type="checkbox" name="sources" value={source.code}
          defaultChecked={data.sources.includes(source.code)} /> {source.name}</label>)}
      </section>
      <div className="row"><button className="btn primary" disabled={working}>{working?"Salvando…":"Salvar preferências"}</button>
        {notice && <p role="status" className="success">{notice}</p>}{error && <p role="alert" className="error">{error}</p>}</div>
    </fieldset>
  </form>;
}

export default function NotificationSettingsPage() {
  const settings=useApi<Preferences>("/api/v1/commercial/settings");
  const sources=useApi<Source[]>("/api/v1/sources");
  return <div className="stack"><div><Link href="/settings" className="link">← Configurações</Link></div>
    <header className="heading"><div><h1>Configurar notificações</h1><p>Escolha quais alertas receber e quando encaminhá-los ao Telegram.</p></div></header>
    {settings?.error || sources?.error ? <p role="alert" className="error">{settings?.error ?? sources?.error}</p>
      : settings?.value && sources?.value ? <Form initial={settings.value} sources={sources.value} /> : <p role="status">Carregando preferências…</p>}
  </div>;
}
