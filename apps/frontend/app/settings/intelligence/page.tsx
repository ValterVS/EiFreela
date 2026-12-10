"use client";

import Link from "next/link";
import { useState, type FormEvent } from "react";
import { api, message } from "../../api";
import { numeric, weightLabels, type Example, type ExampleData, type Language, type Settings, type Style, type Usage, type Weight } from "../../intelligence";
import { date } from "../../presentation";
import { json, useApi } from "../../use-api";

const keys = Object.keys(weightLabels) as Weight[];
const operations = { RUNNING: "Em andamento", SUCCEEDED: "Concluída", FAILED: "Falhou" };
const tokenCount = new Intl.NumberFormat("pt-BR");
const cost = new Intl.NumberFormat("pt-BR", { style: "currency", currency: "USD", maximumFractionDigits: 8 });

function SettingsForm({ initial }: { initial: Settings }) {
  const [saved, setSaved] = useState(initial);
  const [weights, setWeights] = useState(initial.data.weights);
  const [working, setWorking] = useState(false);
  const [notice, setNotice] = useState("");
  const [error, setError] = useState("");
  const style = saved.data.style;
  const total = keys.reduce((sum, key) => sum + weights[key], 0);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setNotice("");
    setError("");
    const form = new FormData(event.currentTarget);
    const text = (name: string) => String(form.get(name) ?? "").trim();
    const data: Settings["data"] = {
      weights, autoDraft: form.has("autoDraft"), minScore: numeric(form, "minScore") ?? 75, minCoverage: numeric(form, "minCoverage") ?? 70,
      style: {
        language: text("language") as Language, tone: text("tone"), length: text("length") as Style["length"],
        greeting: text("greeting"), portfolio: form.has("portfolio"), links: form.has("links"), values: form.has("values"),
        deadlines: form.has("deadlines"), avoid: text("avoid") || null, notes: text("notes") || null,
      },
    };
    setWorking(true);
    try {
      setSaved(await api<Settings>("/api/v1/intelligence/settings", json("PUT", { revision: saved.revision, data })));
      setNotice("Configurações salvas.");
    } catch (cause) { setError(message(cause)); }
    finally { setWorking(false); }
  }

  return <form className="stack" onSubmit={submit}>
    <fieldset className="stack" disabled={working}>
      <section className="panel compact">
        <h2>Meu estilo comercial</h2>
        <div className="grid-two">
          <label>Idioma<select name="language" defaultValue={style.language}><option value="PT_BR">Português brasileiro</option><option value="EN">Inglês</option></select></label>
          <label>Tamanho<select name="length" defaultValue={style.length}><option value="SHORT">Curto</option><option value="MEDIUM">Médio</option></select></label>
          <label>Tom<input name="tone" defaultValue={style.tone} required maxLength={160} /></label>
          <label>Saudação<input name="greeting" defaultValue={style.greeting} required maxLength={150} /></label>
          <label>Expressões a evitar<textarea name="avoid" defaultValue={style.avoid ?? ""} rows={3} maxLength={400} /></label>
          <label>Preferências adicionais<textarea name="notes" defaultValue={style.notes ?? ""} rows={3} maxLength={1200} /></label>
        </div>
        <div className="grid-two">{([
          ["portfolio", "Usar referências relevantes do portfólio"], ["links", "Incluir links profissionais quando autorizados"],
          ["values", "Incluir valor confirmado"], ["deadlines", "Incluir prazo confirmado"],
        ] as const).map(([key, label]) => <label className="choice" key={key}><input type="checkbox" name={key} defaultChecked={style[key]} /> {label}</label>)}</div>
      </section>
      <section className="panel compact">
        <div className="heading"><h2>Critérios de compatibilidade</h2><span role="status" className={total === 100 ? "chip" : "error"}>Total {total}%</span></div>
        <div className="grid-two">{keys.map(key => <label key={key}>{weightLabels[key]} (%)
          <input type="number" min="0" max="100" required value={weights[key]}
            onChange={event => setWeights({ ...weights, [key]: Number(event.currentTarget.value) })} />
        </label>)}</div>
      </section>
      <section className="panel compact">
        <h2>Rascunhos automáticos</h2>
        <label className="choice"><input type="checkbox" name="autoDraft" defaultChecked={saved.data.autoDraft} /> Permitir gerar após uma análise elegível autorizada.</label>
        <small>Cada análise ainda exige autorização explícita para o consumo adicional.</small>
        <div className="grid-two">
          <label>Compatibilidade mínima (%)<input name="minScore" type="number" min="0" max="100" required defaultValue={saved.data.minScore} /></label>
          <label>Cobertura mínima (%)<input name="minCoverage" type="number" min="0" max="100" required defaultValue={saved.data.minCoverage} /></label>
        </div>
      </section>
      <div className="row"><button className="btn primary" disabled={total !== 100}>{working ? "Salvando…" : "Salvar configurações"}</button>
        {notice && <p className="success" role="status">{notice}</p>}{error && <p className="error" role="alert">{error}</p>}</div>
    </fieldset>
  </form>;
}

function Examples() {
  const [editing, setEditing] = useState<Example | "new" | null>(null);
  const [refresh, setRefresh] = useState(0);
  const [working, setWorking] = useState(false);
  const [error, setError] = useState("");
  const [confirm, setConfirm] = useState<string | null>(null);
  const result = useApi<Example[]>("/api/v1/intelligence/examples", refresh);
  const initial = editing && editing !== "new" ? editing.data : null;

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const text = (name: string) => String(form.get(name) ?? "").trim();
    const data: ExampleData = {
      title: text("title"), text: text("text"), language: text("language") as Language, tags: text("tags") || null,
      approved: form.has("approved"), preferred: form.has("preferred"),
    };
    setWorking(true);
    setError("");
    try {
      if (editing && editing !== "new") await api(`/api/v1/intelligence/examples/${editing.id}`, json("PUT", { revision: editing.revision, data }));
      else await api("/api/v1/intelligence/examples", json("POST", data));
      setEditing(null);
      setRefresh(refresh + 1);
    } catch (cause) { setError(message(cause)); }
    finally { setWorking(false); }
  }

  async function remove(example: Example) {
    setWorking(true);
    setError("");
    try {
      const response = await fetch(`/api/v1/intelligence/examples/${example.id}?revision=${example.revision}`, { method: "DELETE" });
      if (!response.ok) throw new Error("O exemplo mudou ou está indisponível. Recarregue a página.");
      setConfirm(null);
      setRefresh(refresh + 1);
    } catch (cause) { setError(message(cause)); }
    finally { setWorking(false); }
  }

  return <section className="panel stack">
    <div className="heading"><div><h2>Exemplos de propostas</h2><p>Autorize apenas textos que possam ser enviados como referência de estilo.</p></div>
      <button className="btn" disabled={working} onClick={() => setEditing("new")}>Novo exemplo</button></div>
    {error && <p className="error" role="alert">{error}</p>}
    {editing && <form className="compact" onSubmit={save} key={editing === "new" ? "new" : editing.id}>
      <fieldset className="compact" disabled={working}>
        <label>Título do exemplo<input name="title" maxLength={150} required defaultValue={initial?.title} /></label>
        <label>Texto do exemplo<textarea name="text" maxLength={4000} rows={5} required defaultValue={initial?.text} /></label>
        <div className="grid-two">
          <label>Idioma do exemplo<select name="language" defaultValue={initial?.language ?? "PT_BR"}><option value="PT_BR">Português</option><option value="EN">Inglês</option></select></label>
          <label>Tecnologias ou assuntos<input name="tags" maxLength={250} defaultValue={initial?.tags ?? ""} /></label>
        </div>
        <label className="choice"><input name="approved" type="checkbox" defaultChecked={initial?.approved} /> Autorizo usar este exemplo como contexto para a OpenAI.</label>
        <label className="choice"><input name="preferred" type="checkbox" defaultChecked={initial?.preferred} /> Exemplo preferido.</label>
        <div className="row"><button className="btn primary">Salvar exemplo</button><button className="btn" type="button" onClick={() => setEditing(null)}>Cancelar</button></div>
      </fieldset>
    </form>}
    {result?.error ? <p className="error" role="alert">{result.error}</p> : !result?.value ? <p role="status">Carregando exemplos…</p>
      : result.value.length === 0 ? <p className="muted">Nenhum exemplo cadastrado.</p> : <ul className="plain-list">
        {result.value.map(example => <li className="compact" key={example.id}><details>
          <summary>{example.data.title} · <small>{example.data.approved ? "Autorizado" : "Privado"}{example.data.preferred && " · Preferido"}</small></summary>
          <p className="detail-text">{example.data.text}</p>
        </details><div className="row">
          <button className="btn" disabled={working} onClick={() => setEditing(example)}>Editar exemplo</button>
          {confirm === example.id ? <><button className="btn danger" disabled={working} onClick={() => remove(example)}>Confirmar exclusão</button>
            <button className="btn" onClick={() => setConfirm(null)}>Cancelar exclusão</button></>
            : <button className="btn danger" onClick={() => setConfirm(example.id)}>Excluir exemplo</button>}
        </div></li>)}
      </ul>}
  </section>;
}

export default function IntelligenceSettingsPage() {
  const [refresh, setRefresh] = useState(0);
  const settings = useApi<Settings>("/api/v1/intelligence/settings");
  const usage = useApi<Usage>("/api/v1/intelligence/usage", refresh);
  const data = usage?.value;
  return <div className="stack">
    <div><Link href="/settings" className="link">← Configurações</Link></div>
    <header className="heading"><div><h1>IA e estilo comercial</h1><p>Controle a análise, o texto das propostas e o consumo do provedor.</p></div></header>
    <section className="panel compact">
      <div className="heading"><h2>Disponibilidade e consumo de IA</h2><button className="btn" onClick={() => setRefresh(refresh + 1)}>Atualizar consumo</button></div>
      {usage?.error ? <p className="error" role="alert">{usage.error}</p> : !data ? <p role="status">Consultando consumo…</p> : <>
        <dl className="grid-two credentials">
          <div><dt>Extração</dt><dd>{data.extractionAvailable ? data.extractionModel : "Chave ou modelo ausente"}</dd></div>
          <div><dt>Análise e propostas</dt><dd>{data.proposalsAvailable ? data.proposalModel : "Chave ou modelo ausente"}</dd></div>
          <div><dt>Limite por operação</dt><dd>{tokenCount.format(data.operationLimit)} tokens</dd></div>
          <div><dt>Dia UTC</dt><dd>{tokenCount.format(data.dailyUsed)} / {tokenCount.format(data.dailyLimit)} tokens</dd></div>
          <div><dt>Mês UTC</dt><dd>{tokenCount.format(data.monthlyUsed)} / {tokenCount.format(data.monthlyLimit)} tokens</dd></div>
        </dl>
        <small>O consumo inclui reservas quando os tokens reais ainda são desconhecidos.</small>
        {data.recent.length > 0 && <details><summary>Operações recentes</summary>
          <ul className="plain-list">{data.recent.map(entry => <li key={entry.id}>
            <strong>{entry.operation === "EXTRACTION" ? "Extração" : "Proposta"} · {operations[entry.status as keyof typeof operations] ?? entry.status}</strong>
            <p><small>{entry.model} · {date(entry.startedAt)} · Entrada {entry.inputTokens ?? "desconhecida"} · Saída {entry.outputTokens ?? "desconhecida"}</small></p>
            <p><small>Custo estimado {entry.estimatedCost === null ? "desconhecido" : cost.format(entry.estimatedCost)}{entry.errorCode && ` · ${entry.errorCode}`}</small></p>
          </li>)}</ul>
        </details>}
      </>}
    </section>
    {settings?.error ? <p className="error" role="alert">{settings.error}</p> : settings?.value
      ? <SettingsForm initial={settings.value} /> : <p role="status">Carregando configurações…</p>}
    <Examples />
  </div>;
}
