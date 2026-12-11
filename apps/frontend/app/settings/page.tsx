"use client";

import Link from "next/link";
import type { Source } from "../api";
import { sourceMode } from "../presentation";
import { useApi } from "../use-api";

const authorization = {
  APPROVED: "Aprovada", APPROVED_WITH_RESERVATIONS: "Com ressalvas",
  BLOCKED: "Bloqueada", UNVERIFIED: "Não verificada",
};

export default function Settings() {
  const sources = useApi<Source[]>("/api/v1/sources");
  return <div className="stack">
    <header className="heading"><div><h1>Configurações</h1><p>Fontes de oportunidades e permissões de coleta.</p></div></header>
    <section className="compact">
      <div className="heading"><h2>Fontes cadastradas</h2><div className="row"><Link className="btn" href="/settings/intelligence">IA e estilo comercial</Link><Link className="btn" href="/settings/notifications">Notificações e Telegram</Link></div></div>
      {sources?.error ? <p className="error" role="alert">{sources.error}</p> : !sources?.value ? <p role="status">Carregando fontes…</p> :
        <div className="table-wrap"><table className="responsive-table">
          <thead><tr><th>Fonte</th><th>Método disponível</th><th>Autorização</th><th>Limitações</th></tr></thead>
          <tbody>{sources.value.map(source => <tr key={source.code}>
            <td className="title-cell"><strong>{source.name}</strong></td>
            <td data-label="Disponibilidade">{sourceMode(source)}</td>
            <td data-label="Autorização">{authorization[source.feasibility]}</td>
            <td data-label="Limitações">{source.type === "PLATFORM"
              ? "Coleta automática desabilitada. Acesso público e permissões da plataforma seguem sem confirmação."
              : "Informe conteúdo cujo armazenamento você está autorizado a fazer."}</td>
          </tr>)}</tbody>
        </table></div>}
    </section>
  </div>;
}
