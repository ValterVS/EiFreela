"use client";

import { type FormEvent } from "react";

export type AiReviewInput = { excerpt: string; authorized: boolean; linksAuthorized: boolean; allowAutomaticDraft: boolean };

export function AiReview({ text, label, busy, generation, automatic, onSubmit }: {
  text: string; label: string; busy: boolean; generation?: boolean; automatic?: boolean;
  onSubmit: (input: AiReviewInput) => void;
}) {
  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    onSubmit({
      excerpt: String(data.get("excerpt") ?? ""), authorized: data.has("authorized"),
      linksAuthorized: data.has("links"), allowAutomaticDraft: data.has("automatic"),
    });
  }

  return <form className="compact" onSubmit={submit}>
    <fieldset className="compact" disabled={busy}>
      <label>Trecho autorizado
        <textarea name="excerpt" required rows={5} maxLength={12000} defaultValue={text.slice(0, 12000)} />
      </label>
      <small>Remova dados pessoais e informações sem autorização. Mantenha apenas trechos do anúncio necessários à tarefa.</small>
      {generation && <small>A geração usa competências relevantes e até dois exemplos aprovados do estilo comercial.</small>}
      <label className="choice"><input name="authorized" type="checkbox" required /> Autorizo o processamento deste trecho pela OpenAI e o consumo de tokens.</label>
      {automatic && <label className="choice"><input name="automatic" type="checkbox" /> Autorizo também gerar um rascunho se a opção estiver habilitada e os critérios forem atendidos.</label>}
      {generation && <label className="choice"><input name="links" type="checkbox" /> Confirmei que esta proposta pode incluir meus links profissionais.</label>}
      <div><button className="btn primary" disabled={busy}>{busy ? "Operação em andamento…" : label}</button></div>
    </fieldset>
  </form>;
}
