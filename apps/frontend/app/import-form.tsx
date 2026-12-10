"use client";

import { useState, type FormEvent } from "react";
import { api, message, type ImportResult, type Source } from "./api";

const outcomes = {
  CREATED: "Oportunidade importada.",
  UPDATED: "Oportunidade atualizada.",
  DUPLICATE: "Esta oportunidade já estava registrada.",
};

export function ImportForm({ sources, onImported }: { sources: Source[]; onImported: () => void }) {
  const [saving, setSaving] = useState(false);
  const [feedback, setFeedback] = useState<{ error: boolean; text: string } | null>(null);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = event.currentTarget;
    const entries = new FormData(form);
    const text = (name: string) => String(entries.get(name) ?? "").trim();
    const payload: Record<string, string | number> = {
      sourceCode: text("sourceCode"), originalUrl: text("originalUrl"),
      title: text("title"), description: text("description"),
    };

    for (const name of ["externalId", "category", "status", "currency", "deadline", "experienceLevel"]) {
      const value = text(name);
      if (value) payload[name] = value;
    }
    for (const name of ["budgetMin", "budgetMax", "proposalCount"]) {
      const value = text(name);
      if (value) payload[name] = Number(value);
    }

    setSaving(true);
    setFeedback(null);
    try {
      const date = text("publishedAt");
      if (date) payload.publishedAt = new Date(date).toISOString();
      const result = await api<ImportResult>("/api/v1/opportunities/import", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(payload),
      });
      setFeedback({ error: false, text: outcomes[result.outcome] });
      form.reset();
      onImported();
    } catch (error) {
      setFeedback({ error: true, text: message(error) });
    } finally {
      setSaving(false);
    }
  }

  return (
    <form className="grid gap-4" onSubmit={submit}>
      <fieldset disabled={saving} className="grid gap-4 disabled:opacity-70">
        <label>Origem
          <select name="sourceCode" required defaultValue="">
            <option value="" disabled>Selecione a origem</option>
            {sources.map((source) => <option key={source.code} value={source.code}>{source.name}</option>)}
          </select>
        </label>
        <label>Link original<input name="originalUrl" type="url" placeholder="https://" required maxLength={1500} /></label>
        <label>Título<input name="title" required maxLength={200} /></label>
        <label>Descrição<textarea name="description" rows={4} required maxLength={12000} /></label>
        <details className="border-t border-[#e0e5df] pt-3">
          <summary className="text-sm font-semibold text-[#26624e]">Dados complementares</summary>
          <div className="mt-3 grid gap-3 sm:grid-cols-2 lg:grid-cols-1 xl:grid-cols-2">
            <label>ID externo<input name="externalId" maxLength={120} /></label>
            <label>Categoria<input name="category" maxLength={120} /></label>
            <label>Orçamento mínimo<input name="budgetMin" type="number" min={0} step=".01" max="999999999999.99" /></label>
            <label>Orçamento máximo<input name="budgetMax" type="number" min={0} step=".01" max="999999999999.99" /></label>
            <label>Moeda<input name="currency" pattern="[A-Za-z]{3}" maxLength={3} placeholder="BRL" /></label>
            <label>Prazo<input name="deadline" maxLength={120} /></label>
            <label>Propostas<input name="proposalCount" type="number" min={0} max={2147483647} /></label>
            <label>Nível de experiência<input name="experienceLevel" maxLength={80} /></label>
            <label>Publicação<input name="publishedAt" type="datetime-local" /></label>
            <label>Status<select name="status" defaultValue="">
              <option value="">Não informado</option><option value="OPEN">Aberta</option>
              <option value="CLOSED">Encerrada</option><option value="UNKNOWN">Desconhecido</option>
            </select></label>
          </div>
        </details>
        <button disabled={saving} className="rounded-lg bg-[#204f3f] px-4 py-2.5 font-semibold text-white hover:bg-[#173c30]">
          {saving ? "Importando…" : "Importar oportunidade"}
        </button>
      </fieldset>
      {feedback && <p role={feedback.error ? "alert" : "status"} className={feedback.error ? "text-sm text-[#952b2b]" : "text-sm text-[#26624e]"}>
        {feedback.text}
      </p>}
    </form>
  );
}
