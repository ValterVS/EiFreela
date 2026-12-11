"use client";

import Link from "next/link";
import { useParams } from "next/navigation";
import { useState, type FormEvent } from "react";
import { TelegramSummary } from "../telegram-summary";
import { AiReview, type AiReviewInput } from "../../ai-review";
import { api, message, type Opportunity } from "../../api";
import { money, states, type Language, type Proposal, type ProposalContent, type ProposalVersion, type Workspace } from "../../intelligence";
import { date, safeLink } from "../../presentation";
import { json, useApi } from "../../use-api";

const versionKinds: Record<string, string> = { MANUAL: "Edição", GENERATED: "Geração com IA", APPROVAL: "Aprovação", ARCHIVE: "Arquivamento" };

function Editor({ proposal, onUpdated }: { proposal: Proposal; onUpdated: (message: string) => void }) {
  const [draft, setDraft] = useState(proposal.current.data);
  const [working, setWorking] = useState(false);
  const [feedback, setFeedback] = useState("");
  const [error, setError] = useState("");
  const [regenerateOpen, setRegenerateOpen] = useState(false);
  const archived = proposal.status === "ARCHIVED";
  const path = `/api/v1/opportunities/${proposal.opportunityId}`;
  const analysis = useApi<Workspace>(`${path}/analysis`);
  const opportunity = useApi<Opportunity>(path);
  const dirty = JSON.stringify(draft) !== JSON.stringify(proposal.current.data);
  const original = safeLink(proposal.originalUrl);

  async function perform(run: () => Promise<void>) {
    setWorking(true);
    setFeedback("");
    setError("");
    try { await run(); } catch (cause) { setError(message(cause)); } finally { setWorking(false); }
  }

  function change(action: "SAVE" | "APPROVE" | "ARCHIVE", event?: FormEvent) {
    event?.preventDefault();
    const data = action === "SAVE" ? draft : null;
    void perform(async () => {
      await api<Proposal>(`/api/v1/proposals/${proposal.id}`, json("PATCH", { revision: proposal.revision, action, data }));
      onUpdated(action === "SAVE" ? "Nova versão salva para revisão." : action === "APPROVE" ? "Proposta aprovada para cópia manual." : "Proposta arquivada.");
    });
  }

  function regenerate(input: AiReviewInput) {
    const workspace = analysis?.value;
    if (!workspace?.latest) return;
    void perform(async () => {
      await api<Proposal>(`${path}/proposals/generate`, json("POST", {
        authorized: input.authorized, excerpt: input.excerpt, linksAuthorized: input.linksAuthorized,
        snapshotId: workspace.snapshotId, analysisId: workspace.latest?.id, proposalId: proposal.id, revision: proposal.revision,
      }));
      onUpdated("Nova versão gerada para revisão.");
    });
  }

  async function copy(text: string) {
    try { await navigator.clipboard.writeText(text); setFeedback("Texto copiado."); setError(""); }
    catch { setError("A área de transferência está indisponível neste navegador."); }
  }

  function example(version: ProposalVersion) {
    void perform(async () => {
      await api("/api/v1/intelligence/examples", json("POST", {
        title: proposal.title.slice(0, 150), text: version.data.text.slice(0, 4000), language: version.data.language,
        tags: null, approved: false, preferred: false,
      }));
      setFeedback("Exemplo salvo. Revise e autorize seu uso em Configurações.");
    });
  }

  const set = <K extends keyof ProposalContent>(key: K, value: ProposalContent[K]) =>
    setDraft(previous => ({ ...previous, [key]: value }));

  return <>
    <section className="panel stack">
      <div className="heading"><div><h2>Editor</h2><p>Versão {proposal.revision} · {states[proposal.status]}</p></div>
        {original && <a className="link" href={original} target="_blank" rel="noopener noreferrer">Abrir anúncio original ↗</a>}</div>
      {error && <p className="error" role="alert">{error}</p>}
      {feedback && <p className="success" role="status">{feedback}</p>}
      {working && <p role="status">Operação em andamento…</p>}
      <form className="compact" onSubmit={event => change("SAVE", event)}>
        <fieldset className="compact" disabled={archived || working}>
          <label>Texto da proposta<textarea required rows={11} maxLength={6000} value={draft.text} onChange={event => set("text", event.currentTarget.value)} /></label>
          <div className="grid-two">
            <label>Idioma<select value={draft.language} onChange={event => set("language", event.currentTarget.value as Language)}>
              <option value="PT_BR">Português</option><option value="EN">Inglês</option></select></label>
            <label>Valor (BRL)<input name="value" type="number" min="0" step=".01" max="999999999999.99" value={draft.value ?? ""}
              onChange={event => set("value", event.currentTarget.value === "" ? null : event.currentTarget.valueAsNumber)} /></label>
            <label>Prazo (dias)<input name="days" type="number" min="1" max="730" value={draft.days ?? ""}
              onChange={event => set("days", event.currentTarget.value === "" ? null : event.currentTarget.valueAsNumber)} /></label>
          </div>
          {!archived && <div><button className="btn primary" disabled={!dirty}>Salvar nova versão</button></div>}
        </fieldset>
      </form>
      <div className="row">
        <button className="btn" onClick={() => copy(draft.text)}>Copiar texto</button>
        {proposal.status === "DRAFT" && <button className="btn" disabled={working || dirty} onClick={() => change("APPROVE")}>Aprovar versão salva</button>}
        {!archived && <button className="btn danger" disabled={working || dirty} onClick={() => change("ARCHIVE")}>Arquivar</button>}
        {proposal.status === "APPROVED" && <button className="btn" disabled={working} onClick={() => example(proposal.current)}>Salvar como exemplo</button>}
      </div>
      <TelegramSummary proposal={proposal} />
      {dirty && <small>Salve as alterações antes de aprovar ou arquivar.</small>}
      {proposal.status === "APPROVED" && <small>Aprovação interna para revisão e cópia manual.</small>}
      {!archived && analysis?.value?.proposalsAvailable && <details open={regenerateOpen} onToggle={event => setRegenerateOpen(event.currentTarget.open)}>
        <summary>Regenerar com IA</summary>
        {analysis.value.latest && !analysis.value.latest.stale && opportunity?.value
          ? <AiReview generation busy={working || dirty} label="Regenerar rascunho" onSubmit={regenerate}
            text={`${opportunity.value.data.title}\n${opportunity.value.data.description}`} />
          : <p className="muted">Atualize a análise na oportunidade antes de regenerar.</p>}
      </details>}
    </section>
    <section className="panel compact"><h2>Histórico de versões</h2>
      <ul className="plain-list">{proposal.history.map(version => <li key={version.revision}><details>
        <summary>Versão {version.revision} · {states[version.status]} · {versionKinds[version.kind] ?? version.kind} · {date(version.createdAt)}</summary>
        <p className="detail-text">{version.data.text}</p>
        <small>Valor {money(version.data.value, "BRL")} · Prazo {version.data.days ?? "não informado"}</small>
        {version.status === "APPROVED" && <div><button className="btn" disabled={working} onClick={() => example(version)}>Salvar esta versão como exemplo</button></div>}
      </details></li>)}</ul>
    </section>
  </>;
}

export default function ProposalPage() {
  const { id } = useParams<{ id: string }>();
  const [page, setPage] = useState(0);
  const [refresh, setRefresh] = useState(0);
  const [notice, setNotice] = useState("");
  const proposal = useApi<Proposal>(`/api/v1/proposals/${encodeURIComponent(id)}?page=${page}`, refresh);
  return <div className="stack">
    <div><Link className="link" href="/proposals">← Propostas</Link></div>
    {notice && <p role="status" className="success">{notice}</p>}
    {proposal?.error ? <p role="alert" className="error">{proposal.error}</p> : !proposal?.value ? <p role="status">Carregando proposta…</p>
      : <><header className="heading"><h1>{proposal.value.title}</h1><Link className="btn" href={`/opportunities/${proposal.value.opportunityId}`}>Ver oportunidade</Link></header>
        <Editor key={proposal.value.revision} proposal={proposal.value} onUpdated={value => { setNotice(value); setPage(0); setRefresh(refresh + 1); }} />
        {(page > 0 || proposal.value.more) && <nav className="row" aria-label="Paginação de versões">
          <button className="btn" disabled={page === 0} onClick={() => setPage(page - 1)}>Anterior</button>
          <small>Página {page + 1}</small><button className="btn" disabled={!proposal.value.more} onClick={() => setPage(page + 1)}>Próxima</button>
        </nav>}
      </>}
  </div>;
}
