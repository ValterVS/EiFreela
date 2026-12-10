"use client";

import Link from "next/link";
import { useState, type FormEvent } from "react";
import { api, message, type Page } from "../../api";
import { date, safeLink } from "../../presentation";
import { json, useApi } from "../../use-api";
import { formValues, projectStatus, type Project, type ProjectData } from "../model";

const suggestions = [
  ["Ei, fala!", "Sistema de atendimento inteligente e gerenciamento de contatos, relacionado a aplicações web, backend e inteligência artificial."],
  ["EiTrade", "Plataforma de inteligência financeira, análise de dados e visualização de informações de mercado."],
  ["EiSena", "Aplicação web para criação, gerenciamento e exportação de jogos personalizados."],
  ["EiPet", "Projeto de assistente físico inteligente com tecnologias embarcadas, ainda sujeito à evolução."],
  ["AiPulse", "Projeto de produtividade para acompanhamento de atividades de ferramentas de inteligência artificial."],
  ["Shopify + AutoDS", "Experiência freelancer relacionada à configuração de e-commerce e integração operacional de ferramentas."],
] as const;

function ProjectForm({ project, onDone, onCancel }: { project?: Project; onDone: () => void; onCancel: () => void }) {
  const [suggestion, setSuggestion] = useState("");
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState("");
  const initial = project?.data;
  const suggested = suggestions.find(([name]) => name === suggestion);
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const { text, optional, list } = formValues(event.currentTarget);
    const data: ProjectData = {
      name: text("name"), summary: text("summary"), description: optional("description"),
      status: optional("status") as ProjectData["status"], technologies: list("technologies"),
      implementedFeatures: optional("implementedFeatures"), plannedFeatures: optional("plannedFeatures"),
      github: optional("github"), demo: optional("demo"), evidence: optional("evidence"), notes: optional("notes"),
    };
    setSaving(true);
    setError("");
    try {
      if (project) await api(`/api/v1/profile/projects/${project.id}`, json("PUT", { revision: project.revision, data }));
      else await api("/api/v1/profile/projects", json("POST", data));
      onDone();
    } catch (cause) {
      setError(message(cause));
    } finally {
      setSaving(false);
    }
  }

  return <section className="panel compact">
    <h2>{project ? "Editar projeto" : "Novo projeto"}</h2>
    {!project && <label>Usar sugestão<select value={suggestion} onChange={e => setSuggestion(e.target.value)}>
      <option value="">Preencher manualmente</option>{suggestions.map(([name]) => <option key={name}>{name}</option>)}
    </select></label>}
    <form key={suggestion} onSubmit={submit}>
      <fieldset className="compact" disabled={saving}>
        <label>Nome<input name="name" required maxLength={160} defaultValue={initial?.name ?? suggested?.[0]} /></label>
        <label>Resumo<textarea name="summary" required rows={2} maxLength={350} defaultValue={initial?.summary ?? suggested?.[1]} /></label>
        <label>Descrição detalhada<textarea name="description" rows={3} maxLength={6000} defaultValue={initial?.description ?? ""} /></label>
        <div className="grid-two">
          <label>Status<select name="status" defaultValue={initial?.status ?? ""}>
            <option value="">A confirmar</option>{Object.entries(projectStatus).map(([key, value]) => <option key={key} value={key}>{value}</option>)}
          </select></label>
          <label>Tecnologias<input name="technologies" maxLength={5100} placeholder="Separe por vírgula" defaultValue={initial?.technologies.join(", ")} /></label>
          <label>Funcionalidades implementadas<textarea name="implementedFeatures" rows={3} maxLength={4000} defaultValue={initial?.implementedFeatures ?? ""} /></label>
          <label>Funcionalidades planejadas<textarea name="plannedFeatures" rows={3} maxLength={4000} defaultValue={initial?.plannedFeatures ?? ""} /></label>
          <label>GitHub<input name="github" type="url" maxLength={1500} defaultValue={initial?.github ?? ""} /></label>
          <label>Demonstração<input name="demo" type="url" maxLength={1500} defaultValue={initial?.demo ?? ""} /></label>
          <label>Evidências profissionais<textarea name="evidence" rows={2} maxLength={4000} defaultValue={initial?.evidence ?? ""} /></label>
          <label>Observações<textarea name="notes" rows={2} maxLength={3000} defaultValue={initial?.notes ?? ""} /></label>
        </div>
        <div className="row"><button className="btn primary" disabled={saving}>{saving ? "Salvando…" : "Salvar projeto"}</button>
          <button className="btn" type="button" onClick={onCancel}>Cancelar</button></div>
        {error && <p role="alert" className="error">{error}</p>}
      </fieldset>
    </form>
  </section>;
}

export default function Portfolio() {
  const [page, setPage] = useState(0);
  const [revision, setRevision] = useState(0);
  const [editor, setEditor] = useState<Project | "new" | null>(null);
  const [confirm, setConfirm] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState("");
  const [error, setError] = useState("");
  const projects = useApi<Page<Project>>(`/api/v1/profile/projects?page=${page}`, revision);

  async function remove(project: Project) {
    setBusy(true);
    setError("");
    try {
      const response = await fetch(`/api/v1/profile/projects/${project.id}?revision=${project.revision}`, { method: "DELETE" });
      if (!response.ok) throw new Error("Não foi possível remover o projeto. Verifique se ele ainda está atualizado.");
      setConfirm(null);
      setNotice("Projeto removido.");
      if (page > 0 && projects?.value?.items.length === 1) setPage(page - 1);
      setRevision(revision + 1);
    } catch (cause) {
      setError(message(cause));
    } finally {
      setBusy(false);
    }
  }

  return <div className="stack">
    <div><Link href="/profile" className="link">← Perfil profissional</Link></div>
    <header className="heading"><div><h1>Portfólio</h1><p>Projetos profissionais e pessoais para referência.</p></div>
      <button className="btn primary" onClick={() => { setEditor("new"); setNotice(""); }}>Novo projeto</button></header>
    {notice && <p role="status" className="success">{notice}</p>}
    {error && <p role="alert" className="error">{error}</p>}
    {editor && <ProjectForm key={editor === "new" ? "new" : editor.id} project={editor === "new" ? undefined : editor}
      onCancel={() => setEditor(null)} onDone={() => { setEditor(null); setPage(0); setNotice("Projeto salvo."); setRevision(revision + 1); }} />}
    {projects?.error ? <p role="alert" className="error">{projects.error}</p> : !projects?.value
      ? <p role="status">Carregando portfólio…</p> : !projects.value.items.length
        ? <p className="panel muted">Nenhum projeto registrado.</p>
        : <ul className="panel plain-list">{projects.value.items.map(project => {
          const data = project.data;
          return <li key={project.id} className="compact">
            <div className="heading">
              <h2>{data.name}</h2>
              <span className="chip">{data.status ? projectStatus[data.status] : "Status a confirmar"}</span>
            </div>
            <p>{data.summary}</p>
            <details><summary>Detalhes do projeto</summary>
              {data.description && <p className="detail-text">{data.description}</p>}
              <dl className="grid-two credentials">
                {Object.entries({
                  "Tecnologias": data.technologies.join(", "), "Implementadas": data.implementedFeatures,
                  "Planejadas": data.plannedFeatures, "Evidências": data.evidence, "Observações": data.notes,
                  "Criado em": date(project.createdAt), "Atualizado em": date(project.updatedAt),
                }).map(([label, value]) => value && <div key={label}><dt>{label}</dt><dd className="detail-text">{value}</dd></div>)}
              </dl>
              <div className="row">{[["GitHub", data.github], ["Demonstração", data.demo]].map(([label, url]) =>
                safeLink(url) && <a key={label} href={safeLink(url)!} className="link" target="_blank" rel="noopener noreferrer">{label} ↗</a>)}</div>
            </details>
            <div className="row"><button className="btn" onClick={() => { setEditor(project); setNotice(""); }}>Editar</button>
              {confirm === project.id ? <>
                <button className="btn danger" disabled={busy} onClick={() => remove(project)}>Confirmar remoção</button>
                <button className="btn" onClick={() => setConfirm(null)}>Cancelar remoção</button>
              </> : <button className="btn danger" onClick={() => setConfirm(project.id)}>Remover</button>}</div>
          </li>;
        })}</ul>}
    {projects?.value && projects.value.totalPages > 1 && <nav className="row" aria-label="Paginação de projetos">
      <button className="btn" disabled={page === 0} onClick={() => setPage(page - 1)}>Anterior</button>
      <small>Página {page + 1} de {projects.value.totalPages}</small>
      <button className="btn" disabled={page + 1 >= projects.value.totalPages} onClick={() => setPage(page + 1)}>Próxima</button>
    </nav>}
  </div>;
}
