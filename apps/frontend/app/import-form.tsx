"use client";

import { useState, type FormEvent } from "react";
import { api, message, type ImportResult, type Opportunity, type Source } from "./api";
import { json } from "./use-api";
import { assisted, sourceFor } from "./opportunities/assisted";

const outcomes = { CREATED: "Oportunidade importada.", UPDATED: "Oportunidade atualizada.", DUPLICATE: "Esta oportunidade já estava registrada." };

function localDate(value: string | null | undefined) {
  if (!value) return "";
  const parsed = new Date(value);
  return new Date(parsed.getTime() - parsed.getTimezoneOffset() * 60_000).toISOString().slice(0, 16);
}

export function ImportForm({ sources, item, onSaved }: {
  sources: Source[]; item?: Opportunity; onSaved: (item: Opportunity) => void;
}) {
  const [draft, setDraft] = useState<Record<string, string>>({});
  const [pasted, setPasted] = useState("");
  const [pasteUrl, setPasteUrl] = useState("");
  const [formKey, setFormKey] = useState(0);
  const [saving, setSaving] = useState(false);
  const [reviewed, setReviewed] = useState(false);
  const [feedback, setFeedback] = useState<{ error: boolean; text: string } | null>(null);
  const data = item?.data;
  const initialDate = localDate(data?.publishedAt);

  function prepare() {
    setDraft({ ...assisted(pasted), originalUrl: pasteUrl.trim(), sourceCode: sourceFor(pasteUrl.trim()) });
    setFormKey(formKey + 1);
    setReviewed(true);
    setFeedback(null);
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const entries = new FormData(event.currentTarget);
    const text = (name: string) => String(entries.get(name) ?? "").trim();
    const payload: Record<string, string | number> = {
      sourceCode: text("sourceCode"), originalUrl: text("originalUrl"), title: text("title"), description: text("description"),
    };
    for (const name of ["externalId", "category", "status", "currency", "deadline", "experienceLevel"]) {
      const value = text(name);
      if (value) payload[name] = value;
    }
    for (const name of ["budgetMin", "budgetMax", "proposalCount"]) {
      const value = text(name);
      if (value) payload[name] = Number(value);
    }
    setFeedback(null);
    setSaving(true);
    try {
      const published = text("publishedAt");
      if (published) payload.publishedAt = item && data?.publishedAt && published === initialDate
        ? data.publishedAt : new Date(published).toISOString();
      if (item) {
        const updated = await api<Opportunity>(`/api/v1/opportunities/${item.id}`, json("PUT", { expectedUpdate: item.updatedAt, data: payload }));
        onSaved(updated);
      } else {
        const result = await api<ImportResult>("/api/v1/opportunities/import", json("POST", payload));
        setFeedback({ error: false, text: outcomes[result.outcome] });
        onSaved(result.opportunity);
      }
    } catch (error) {
      setFeedback({ error: true, text: message(error) });
    } finally {
      setSaving(false);
    }
  }

  return <div className="stack">
    {!item && <section className="panel compact">
      <h2>Importação assistida</h2>
      <label>Link do anúncio<input type="url" value={pasteUrl} onChange={event => setPasteUrl(event.target.value)} maxLength={1500} /></label>
      <label>Texto copiado<textarea value={pasted} onChange={event => setPasted(event.target.value)} rows={4} maxLength={15000}
        placeholder={"Título: Integração de pagamentos\nCategoria: Desenvolvimento web\nDescrição: …"} /></label>
      <div className="row"><button className="btn" type="button" disabled={!pasted.trim() && !pasteUrl.trim()} onClick={prepare}>Preparar revisão</button>
        {reviewed && <p role="status" className="muted">Confira os campos identificados antes de importar.</p>}</div>
    </section>}
    <form className="panel compact" key={formKey} onSubmit={submit}>
      <h2>{item ? "Editar oportunidade" : "Dados da oportunidade"}</h2>
      <fieldset className="compact" disabled={saving}>
        <div className="grid-two">
          <label>Origem<select name="sourceCode" required defaultValue={item?.sourceCode ?? draft.sourceCode ?? ""}>
            <option value="" disabled>Selecione a origem</option>
            {sources.filter(source => !item || source.code === item.sourceCode).map(source => <option key={source.code} value={source.code}>{source.name}</option>)}
          </select></label>
          <label>Link original<input name="originalUrl" type="url" required maxLength={1500} defaultValue={item?.originalUrl ?? draft.originalUrl} /></label>
        </div>
        <label>Título<input name="title" required maxLength={200} defaultValue={data?.title ?? draft.title} /></label>
        <label>Descrição<textarea name="description" rows={5} required maxLength={12000} defaultValue={data?.description ?? draft.description} /></label>
        <details open={item ? true : undefined}>
          <summary>Dados complementares</summary>
          <div className="grid-two">
            <label>ID externo<input name="externalId" maxLength={120} defaultValue={item?.externalId ?? draft.externalId} /></label>
            <label>Categoria<input name="category" maxLength={120} defaultValue={data?.category ?? draft.category} /></label>
            <label>Orçamento mínimo<input name="budgetMin" type="number" min="0" step=".01" max="999999999999.99" defaultValue={data?.budgetMin ?? ""} /></label>
            <label>Orçamento máximo<input name="budgetMax" type="number" min="0" step=".01" max="999999999999.99" defaultValue={data?.budgetMax ?? ""} /></label>
            <label>Moeda<input name="currency" pattern="[A-Za-z]{3}" maxLength={3} defaultValue={data?.currency ?? ""} placeholder="BRL" /></label>
            <label>Prazo<input name="deadline" maxLength={120} defaultValue={data?.deadline ?? draft.deadline} /></label>
            <label>Propostas<input name="proposalCount" type="number" min="0" max="2147483647" defaultValue={data?.proposalCount ?? ""} /></label>
            <label>Nível de experiência<input name="experienceLevel" maxLength={80} defaultValue={data?.experienceLevel ?? draft.experienceLevel} /></label>
            <label>Publicação<input name="publishedAt" type="datetime-local" defaultValue={initialDate} /></label>
            <label>Status<select name="status" defaultValue={data?.status ?? ""}>
              <option value="">Não informado</option><option value="OPEN">Aberta</option><option value="CLOSED">Encerrada</option><option value="UNKNOWN">Desconhecido</option>
            </select></label>
          </div>
        </details>
        <div><button className="btn primary" disabled={saving}>{saving ? "Salvando…" : item ? "Salvar alterações" : "Importar oportunidade"}</button></div>
      </fieldset>
      {feedback && <p role={feedback.error ? "alert" : "status"} className={feedback.error ? "error" : "success"}>{feedback.text}</p>}
    </form>
  </div>;
}
