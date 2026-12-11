"use client";

import Link from "next/link";
import { useState, type FormEvent } from "react";
import { AiReview, type AiReviewInput } from "../ai-review";
import { api, message, type Opportunity } from "../api";
import { money, numeric, weightLabels, type AnalysisResponse, type AnalysisHistory, type Proposal, type Workspace } from "../intelligence";
import { date } from "../presentation";
import { json, useApi } from "../use-api";

const categories: Record<string, string> = {
  OBJECTIVE: "Objetivo", TECHNOLOGY: "Tecnologia solicitada", MANDATORY: "Obrigatório", DESIRABLE: "Desejável",
  AMBIGUOUS: "Ambiguidade", DELIVERABLE: "Entregável", INTEGRATION: "Integração", RESTRICTION: "Restrição",
  COMMERCIAL: "Condição comercial", RECOMMENDED_TECHNOLOGY: "Tecnologia recomendada", DEPENDENCY: "Dependência",
  RISK: "Risco", QUESTION: "Pergunta para o contratante",
};
const classifications = { FACT: "Fato", INFERENCE: "Inferência", ESTIMATE: "Estimativa", RECOMMENDATION: "Recomendação", UNKNOWN: "Desconhecido" };
const complexity = { LOW: "Baixa", MEDIUM: "Média", HIGH: "Alta" };
const range = (low: number | null, high: number | null, unit: string) =>
  low === null || high === null ? "Não informado" : `${low}–${high} ${unit}`;

export function AnalysisPanel({ item, revision }: { item: Opportunity; revision: number }) {
  const [refresh, setRefresh] = useState(0);
  const [operation, setOperation] = useState<"local" | "ai" | "commercial" | "draft" | null>(null);
  const [notice, setNotice] = useState("");
  const [error, setError] = useState("");
  const [draftId, setDraftId] = useState<string | null>(null);
  const [historyOpen, setHistoryOpen] = useState(false);
  const path = `/api/v1/opportunities/${item.id}`;
  const result = useApi<Workspace>(`${path}/analysis`, revision + refresh);
  const historical = useApi<AnalysisHistory[]>(`${path}/analysis/history`, revision + refresh);
  const workspace = result?.value;
  const latest = workspace?.latest;
  const output = latest?.output;
  const matching = output?.matching;
  const commercial = workspace?.commercial;
  const text = `${item.data.title}\n${item.data.description}`;

  async function execute(key: NonNullable<typeof operation>, run: () => Promise<void>) {
    setOperation(key);
    setNotice("");
    setError("");
    try { await run(); } catch (cause) { setError(message(cause)); } finally { setOperation(null); }
  }

  function analyze(input?: AiReviewInput) {
    if (!workspace) return;
    void execute(input ? "ai" : "local", async () => {
      const response = await api<AnalysisResponse>(`${path}/analysis`, json("POST", {
        useAi: Boolean(input), authorized: input?.authorized ?? false, snapshotId: workspace.snapshotId,
        excerpt: input?.excerpt ?? null, allowAutomaticDraft: input?.allowAutomaticDraft ?? false,
      }));
      if (response.automatic.proposalId) setDraftId(response.automatic.proposalId);
      if (response.automatic.warning) setError(response.automatic.warning);
      setNotice("Análise disponível.");
      setRefresh(value => value + 1);
    });
  }

  function adjust(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!latest) return;
    const data = new FormData(event.currentTarget);
    const keys = ["minHours", "maxHours", "minDays", "maxDays", "offerValue", "offerDays"];
    void execute("commercial", async () => {
      await api(`${path}/analysis/${latest.id}/commercial`, json("PUT", Object.fromEntries(keys.map(key => [key, numeric(data, key)]))));
      setNotice("Condições comerciais salvas.");
      setRefresh(value => value + 1);
    });
  }

  function generate(input: AiReviewInput) {
    if (!workspace || !latest) return;
    void execute("draft", async () => {
      const saved = await api<Proposal>(`${path}/proposals/generate`, json("POST", {
        snapshotId: workspace.snapshotId, analysisId: latest.id, authorized: input.authorized, excerpt: input.excerpt,
        linksAuthorized: input.linksAuthorized,
      }));
      setDraftId(saved.id);
      setNotice("Rascunho disponível para revisão.");
    });
  }

  function manual(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    void execute("draft", async () => {
      const saved = await api<Proposal>(`${path}/proposals`, json("POST", {
        text: data.get("draft"), language: data.get("language"), value: null, days: null,
      }));
      setDraftId(saved.id);
      setNotice("Rascunho salvo.");
    });
  }

  return <section className="panel stack" aria-labelledby="analysis-heading">
    <div className="heading">
      <div><h2 id="analysis-heading">Compatibilidade e análise</h2>
        <p>{latest ? latest.stale ? "Análise desatualizada" : latest.mode === "LOCAL" ? "Análise local" : "Extração com IA" :
          workspace ? "Ainda sem análise" : "Carregando análise…"}</p></div>
      <button className="btn primary" disabled={!workspace || operation !== null} onClick={() => analyze()}>Analisar localmente</button>
    </div>
    {result?.error && <p role="alert" className="error">{result.error}</p>}
    {notice && <p role="status" className="success">{notice}</p>}
    {operation && <p role="status">Operação em andamento…</p>}
    {error && <p role="alert" className="error">{error}</p>}
    {workspace && (workspace.extractionAvailable ? <details><summary>Extrair requisitos com IA</summary>
      <AiReview text={text} busy={operation !== null} label="Analisar com IA" automatic onSubmit={analyze} />
    </details> : <p className="muted">Extração com IA indisponível. Configure a chave e o modelo no backend.</p>)}
    {latest && output && matching && commercial && <>
      <div className="analysis-metrics">
        <span>Compatibilidade <strong>{matching.score === null ? "Não avaliada" : `${matching.score}/100`}</strong></span>
        <span>Cobertura dos fatores <strong>{matching.coverage}%</strong></span>
        <span>Requisitos conhecidos <strong>{matching.requirementKnowledge == null ? "Não avaliados" : `${matching.requirementKnowledge}%`}</strong></span>
        <span>Concorrência observada <strong>{output.competition ?? "Desconhecida"}</strong></span>
      </div>
      {matching.blockers.length > 0 && <div className="compact"><h3>Impedimentos</h3>
        <ul className="plain-list error">{matching.blockers.map(reason => <li key={reason}>{reason}</li>)}</ul></div>}
      {matching.pending.length > 0 && <div className="compact"><h3>Requisitos a confirmar</h3>
        <ul className="plain-list">{matching.pending.map(reason => <li key={reason}>{reason}</li>)}</ul></div>}
      <details><summary>Como a pontuação foi calculada</summary><small>{latest.algorithm} · cobertura dos fatores avaliados</small>
        <ul className="plain-list">{matching.factors.map(factor => <li key={factor.key}>
          <strong>{weightLabels[factor.key]} · {factor.weight}% · {factor.known ? factor.score : "Desconhecido"}</strong>
          <p>{factor.reason}</p>{factor.totalItems != null && factor.totalItems > 0 && <small>{factor.knownItems} de {factor.totalItems} itens verificáveis</small>}{factor.evidence.length > 0 && <small>{factor.evidence.join(" · ")}</small>}
        </li>)}</ul>
      </details>
      <div className="grid-two">
        <section className="compact"><h3>Análise técnica</h3>
          <p>{matching.technologies.length ? matching.technologies.join(", ") : "Nenhuma tecnologia identificada."}</p>
          {matching.gaps.length > 0 && <p className="muted">{matching.gaps.join(" ")}</p>}
          {matching.related.length > 0 && <div><h3>Projetos relacionados</h3><ul className="plain-list">
            {matching.related.map(project => <li key={project.id}><strong>{project.name}</strong><p className="detail-text">{project.implemented}</p></li>)}
          </ul></div>}
        </section>
        <section className="compact"><h3>Estimativas comerciais</h3>
          <dl className="grid-two credentials">{Object.entries({
            "Complexidade": commercial.complexity ? complexity[commercial.complexity] : "Não informada",
            "Esforço": range(commercial.minHours, commercial.maxHours, "h"), "Prazo estimado": range(commercial.minDays, commercial.maxDays, "dias"),
            "Valor sugerido": commercial.suggestedMin === null ? "Não informado" : `${money(commercial.suggestedMin)}–${money(commercial.suggestedMax, "BRL")}`,
            "Custos externos": commercial.externalMin === null ? "Não informados"
              : `${money(commercial.externalMin)}–${money(commercial.externalMax, commercial.externalCurrency)}`,
            "Oferta confirmada": money(commercial.offerValue, "BRL"), "Prazo confirmado": commercial.offerDays === null ? "Não informado" : `${commercial.offerDays} dias`,
            "Atratividade": commercial.attractiveness,
          }).map(([label, value]) => <div key={label}><dt>{label}</dt><dd>{value}</dd></div>)}</dl>
          <small>{commercial.nextStep}</small>
        </section>
      </div>
      {output.extraction.items.length > 0 && <details><summary>Requisitos e evidências</summary>
        <ul className="plain-list">{output.extraction.items.map((entry, index) => <li key={index}>
          <small>{categories[entry.category] ?? entry.category} · {classifications[entry.classification]}</small>
          <p className="detail-text">{entry.text}</p>
          {entry.evidence && <blockquote className="evidence">{entry.evidence}</blockquote>}
        </li>)}</ul>
      </details>}
      {!latest.stale && <details><summary>Ajustar estimativas e confirmar oferta</summary>
        <form onSubmit={adjust} className="compact" key={latest.id + ":" + refresh}>
          <div className="grid-two"><label>Esforço mínimo (h)<input name="minHours" type="number" min="1" max="2000" defaultValue={latest.adjustment?.minHours ?? ""} /></label>
            <label>Esforço máximo (h)<input name="maxHours" type="number" min="1" max="2000" defaultValue={latest.adjustment?.maxHours ?? ""} /></label>
            <label>Prazo estimado mínimo (dias)<input name="minDays" type="number" min="1" max="730" defaultValue={latest.adjustment?.minDays ?? ""} /></label>
            <label>Prazo estimado máximo (dias)<input name="maxDays" type="number" min="1" max="730" defaultValue={latest.adjustment?.maxDays ?? ""} /></label>
            <label>Valor confirmado (BRL)<input name="offerValue" type="number" min="0" step=".01" max="999999999999.99" defaultValue={latest.adjustment?.offerValue ?? ""} /></label>
            <label>Prazo confirmado (dias)<input name="offerDays" type="number" min="1" max="730" defaultValue={latest.adjustment?.offerDays ?? ""} /></label></div>
          <div><button className="btn" disabled={operation !== null}>Salvar condições comerciais</button></div>
        </form>
      </details>}
      {!latest.stale && workspace?.proposalsAvailable && <details><summary>Gerar sugestão de proposta</summary>
        <AiReview text={text} busy={operation !== null} label="Gerar rascunho com IA" generation onSubmit={generate} />
      </details>}
      {latest && <details open={historyOpen} onToggle={event => setHistoryOpen(event.currentTarget.open)}><summary>Análises anteriores</summary>
        {historical?.error ? <p className="error">{historical.error}</p> : <ul className="plain-list">
          {historical?.value?.map(entry => <li key={entry.id}><small>{date(entry.createdAt)} · {entry.mode === "LOCAL" ? "Local" : "IA"} · {entry.score ?? "Sem pontuação"} · {entry.coverage}% de cobertura</small></li>)}
        </ul>}
      </details>}
    </>}
    {workspace && !workspace.proposalsAvailable && <p className="muted">Geração com IA indisponível. Você pode criar um rascunho manual.</p>}
    <details><summary>Novo rascunho manual</summary>
      <form className="compact" onSubmit={manual}>
        <label>Idioma<select name="language"><option value="PT_BR">Português</option><option value="EN">Inglês</option></select></label>
        <label>Texto da proposta<textarea name="draft" rows={4} required maxLength={6000} /></label>
        <div><button className="btn" disabled={operation !== null}>Salvar rascunho</button></div>
      </form>
    </details>
    {draftId && <div><Link className="link" href={`/proposals/${draftId}`}>Abrir rascunho</Link></div>}
  </section>;
}
