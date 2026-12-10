"use client";

import Link from "next/link";
import { useId, useState, type FormEvent } from "react";
import { api, message } from "../api";
import { safeLink } from "../presentation";
import { json, useApi } from "../use-api";
import { evidence, formValues, levels, preferences, type Language, type Profile, type ProfileData, type Skill } from "./model";

function SkillFields({ skill, update, remove }: { skill: Skill; update: (skill: Skill) => void; remove: () => void }) {
  const nameId = useId();
  const [open, setOpen] = useState(skill.name === "");
  return <details className="panel compact" open={open} onToggle={event => setOpen(event.currentTarget.open)}>
    <summary>{skill.name || "Nova competência"} <small>· {skill.level ? levels[skill.level] : "Nível não informado"}</small></summary>
    <div className="grid-two">
      <label htmlFor={nameId}>Nome<input id={nameId} required maxLength={100} value={skill.name} onChange={e => update({ ...skill, name: e.target.value })} /></label>
      <label>Categoria<input maxLength={100} value={skill.category ?? ""} onChange={e => update({ ...skill, category: e.target.value || null })} /></label>
      <label>Nível<select value={skill.level ?? ""} onChange={e => update({ ...skill, level: (e.target.value || null) as Skill["level"] })}>
        <option value="">Não informado</option>{Object.entries(levels).map(([key, value]) => <option key={key} value={key}>{value}</option>)}
      </select></label>
      <label>Evidência<select value={skill.evidence ?? ""} onChange={e => update({ ...skill, evidence: (e.target.value || null) as Skill["evidence"] })}>
        <option value="">Não informada</option>{Object.entries(evidence).map(([key, value]) => <option key={key} value={key}>{value}</option>)}
      </select></label>
      <label>Preferência<select value={skill.preference ?? ""} onChange={e => update({ ...skill, preference: (e.target.value || null) as Skill["preference"] })}>
        <option value="">Não informada</option>{Object.entries(preferences).map(([key, value]) => <option key={key} value={key}>{value}</option>)}
      </select></label>
      <label>Observações<textarea value={skill.notes ?? ""} rows={2} maxLength={600} onChange={e => update({ ...skill, notes: e.target.value || null })} /></label>
    </div>
    <button className="btn danger" type="button" onClick={remove}>Remover competência</button>
  </details>;
}

function ProfileForm({ initial }: { initial: Profile }) {
  const [profile, setProfile] = useState(initial);
  const [skills, setSkills] = useState(() => initial.data.skills.map((value, id) => ({ id: String(id), value })));
  const [languages, setLanguages] = useState(() => initial.data.languages.map((value, id) => ({ id: String(id), value })));
  const [saving, setSaving] = useState(false);
  const [notice, setNotice] = useState("");
  const [error, setError] = useState("");
  const data = profile.data;

  function language(id: string, value: Language) {
    setLanguages(rows => rows.map(row => row.id === id ? { id, value } : row));
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setNotice("");
    setError("");
    const { text, optional, list, number } = formValues(event.currentTarget);
    if (skills.some(row => !row.value.name.trim())) {
      setError("Informe o nome de todas as competências ou remova as linhas vazias.");
      return;
    }
    const changed: ProfileData = {
      name: text("name"), summary: optional("summary"), github: optional("github"), website: optional("website"),
      languages: languages.map(row => ({ name: row.value.name.trim(), level: row.value.level.trim() })),
      weeklyHours: number("weeklyHours"), workPreferences: optional("workPreferences"),
      minimumBudget: number("minimumBudget"), hourlyRate: number("hourlyRate"),
      preferredTechnologies: list("preferredTechnologies"), avoidedTechnologies: list("avoidedTechnologies"), categories: list("categories"),
      skills: skills.map(row => row.value),
    };
    setSaving(true);
    try {
      const saved = await api<Profile>("/api/v1/profile", json("PUT", { revision: profile.revision, data: changed }));
      setProfile(saved);
      setSkills(rows => rows.map((row, index) => ({ ...row, value: saved.data.skills[index] })));
      setNotice("Perfil salvo.");
    } catch (cause) {
      setError(message(cause));
    } finally {
      setSaving(false);
    }
  }

  const github = safeLink(data.github);
  const website = safeLink(data.website);
  return <div className="stack">
    <section className="panel compact">
      <h2>{data.name}</h2>
      {data.summary && <p className="detail-text">{data.summary}</p>}
      <div className="row">
        {github && <a className="link" href={github} target="_blank" rel="noopener noreferrer">GitHub ↗</a>}
        {website && <a className="link" href={website} target="_blank" rel="noopener noreferrer">Portfólio externo ↗</a>}
      </div>
    </section>
    <form onSubmit={submit} className="stack">
      <fieldset disabled={saving} className="stack">
        <section className="panel compact">
          <h2>Dados profissionais</h2>
          <label>Nome<input name="name" maxLength={160} required defaultValue={data.name} /></label>
          <label>Apresentação profissional<textarea name="summary" rows={3} maxLength={4000} defaultValue={data.summary ?? ""} /></label>
          <div className="grid-two">
            <label>GitHub<input name="github" type="url" maxLength={1500} defaultValue={data.github ?? ""} /></label>
            <label>Site do portfólio<input name="website" type="url" maxLength={1500} defaultValue={data.website ?? ""} /></label>
          </div>
        </section>
        <section className="panel compact">
          <h2>Disponibilidade e preferências</h2>
          <label>Preferências de trabalho<textarea name="workPreferences" rows={3} maxLength={2000} defaultValue={data.workPreferences ?? ""} /></label>
          <div className="grid-two">
            <label>Disponibilidade semanal (horas)<input name="weeklyHours" type="number" min="0" max="168" defaultValue={data.weeklyHours ?? ""} /></label>
            <label>Valor mínimo (BRL)<input name="minimumBudget" type="number" min="0" step=".01" max="999999999999.99" defaultValue={data.minimumBudget ?? ""} /></label>
            <label>Valor de referência por hora (BRL)<input name="hourlyRate" type="number" min="0" step=".01" max="999999999999.99" defaultValue={data.hourlyRate ?? ""} /></label>
            <label>Categorias desejadas<input name="categories" maxLength={5100} placeholder="Separe por vírgula" defaultValue={data.categories.join(", ")} /></label>
            <label>Tecnologias preferidas<input name="preferredTechnologies" maxLength={5100} placeholder="Separe por vírgula" defaultValue={data.preferredTechnologies.join(", ")} /></label>
            <label>Tecnologias a evitar<input name="avoidedTechnologies" maxLength={5100} placeholder="Separe por vírgula" defaultValue={data.avoidedTechnologies.join(", ")} /></label>
          </div>
        </section>
        <section className="panel compact">
          <div className="heading"><h2>Idiomas</h2><button type="button" className="btn" disabled={languages.length >= 20}
            onClick={() => setLanguages(rows => [...rows, { id: crypto.randomUUID(), value: { name: "", level: "" } }])}>Adicionar idioma</button></div>
          {languages.map(({ id, value }) => <div className="grid-two" key={id}>
            <label>Idioma<input required maxLength={100} value={value.name} onChange={e => language(id, { ...value, name: e.target.value })} /></label>
            <label>Nível de domínio<input required maxLength={80} value={value.level} onChange={e => language(id, { ...value, level: e.target.value })} /></label>
            <div><button type="button" className="btn danger" onClick={() => setLanguages(rows => rows.filter(row => row.id !== id))}>Remover idioma</button></div>
          </div>)}
          {!languages.length && <small>Nenhum idioma informado.</small>}
        </section>
        <section className="panel compact">
          <div className="heading"><h2>Competências</h2><button type="button" className="btn" disabled={skills.length >= 80}
            onClick={() => setSkills(rows => [...rows, { id: crypto.randomUUID(), value: { name: "" } }])}>Adicionar competência</button></div>
          {skills.map(({ id, value }) => <SkillFields key={id} skill={value}
            update={changed => setSkills(rows => rows.map(row => row.id === id ? { id, value: changed } : row))}
            remove={() => setSkills(rows => rows.filter(row => row.id !== id))} />)}
        </section>
        <div className="row"><button className="btn primary" disabled={saving}>{saving ? "Salvando…" : "Salvar perfil"}</button>
          {notice && <p role="status" className="success">{notice}</p>}
          {error && <p role="alert" className="error">{error}</p>}</div>
      </fieldset>
    </form>
  </div>;
}

export default function ProfilePage() {
  const profile = useApi<Profile>("/api/v1/profile");
  return <div className="stack">
    <header className="heading"><div><h1>Perfil profissional</h1><p>Apresentação, competências e preferências de trabalho.</p></div>
      <Link className="btn primary" href="/profile/portfolio">Gerenciar portfólio</Link></header>
    {profile?.error ? <p role="alert" className="error">{profile.error}</p> : profile?.value
      ? <ProfileForm initial={profile.value} /> : <p role="status">Carregando perfil…</p>}
  </div>;
}
