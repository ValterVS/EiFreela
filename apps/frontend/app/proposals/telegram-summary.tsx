"use client";
import { useState, type FormEvent } from "react";
import { message } from "../api";
import type { Preferences } from "../commercial-model";
import type { Proposal } from "../intelligence";
import { json, useApi } from "../use-api";

export function TelegramSummary({proposal}:{proposal:Proposal}) {
  const settings=useApi<Preferences>("/api/v1/commercial/settings");
  const [notice,setNotice]=useState("");
  const [error,setError]=useState("");
  const [busy,setBusy]=useState(false);
  const config=settings?.value?.preferences.data;
  if (proposal.status!=="APPROVED" || !settings?.value?.telegramConfigured || !config?.telegram || !config.summaries) return null;

  async function submit(event:FormEvent<HTMLFormElement>) {
    event.preventDefault();setBusy(true);setNotice("");setError("");
    const form=new FormData(event.currentTarget);
    try {
      const response=await fetch("/api/v1/commercial/summaries",json("POST",{
        proposalId:proposal.id,revision:proposal.revision,text:form.get("summary"),authorized:form.has("authorize"),
      }));
      if (!response.ok) {
        const body=await response.json().catch(()=>null);
        throw new Error(body?.detail??"Não foi possível agendar o resumo.");
      }
      setNotice("Resumo na fila de entrega.");
    } catch(cause){setError(message(cause));}finally{setBusy(false);}
  }
  return <details><summary>Encaminhar resumo ao meu Telegram</summary>
    <form className="compact" onSubmit={submit}>
      <label>Resumo revisado<textarea name="summary" rows={3} required maxLength={240} /></label>
      <label className="choice"><input name="authorize" required type="checkbox" /> Autorizo encaminhar este resumo ao chat configurado.</label>
      <div><button className="btn" disabled={busy}>Agendar resumo</button></div>
      {notice && <p role="status" className="success">{notice}</p>}{error && <p role="alert" className="error">{error}</p>}
    </form></details>;
}
