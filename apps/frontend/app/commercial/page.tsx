"use client";

import Link from "next/link";
import { useState, type FormEvent } from "react";
import type { Source } from "../api";
import { type Count, type Funnel, type Indicators, type Market } from "../commercial-model";
import { money } from "../intelligence";
import { useApi } from "../use-api";

const metrics: { key:keyof Funnel; label:string }[]=[
  {key:"observed",label:"Observadas"},{key:"compatible",label:"Compatíveis"},{key:"prepared",label:"Propostas preparadas"},
  {key:"sent",label:"Envios registrados"},{key:"responded",label:"Respostas"},{key:"negotiating",label:"Negociações abertas"},
  {key:"hired",label:"Contratações"},{key:"completed",label:"Concluídas"},
];
const percent=(value:number|null)=>value===null?"Sem base":`${value.toLocaleString("pt-BR")}%`;
const dates=(from:string,to:string)=>`${from.split("-").reverse().join("/")} a ${to.split("-").reverse().join("/")}`;

function Breakdown({title,rows,names}:{title:string;rows:Funnel[];names:Record<string,string>}) {
  return <section className="compact"><h2>{title}</h2>{rows.length===0 ? <p className="panel muted">Sem grupos suficientes neste período.</p>
    : <div className="table-wrap"><table className="responsive-table">
      <thead><tr><th>{title}</th><th>Observadas</th><th>Enviadas</th><th>Respondidas</th><th>Contratadas</th><th>Taxa de resposta</th><th>Taxa de contratação</th></tr></thead>
      <tbody>{rows.map(item=><tr key={item.label}><td className="title-cell">{names[item.label ?? ""] ?? item.label}</td>
        <td data-label="Observadas">{item.observed}</td><td data-label="Enviadas">{item.sent}</td>
        <td data-label="Respondidas">{item.responded}</td><td data-label="Contratadas">{item.hired}</td>
        <td data-label="Taxa de resposta">{percent(item.responseRate)}</td><td data-label="Taxa de contratação">{percent(item.hireRate)}</td>
      </tr>)}</tbody>
    </table></div>}</section>;
}

function IndicatorView({data,names}:{data:Indicators;names:Record<string,string>}) {
  const totals=data.totals;
  return <div className="stack"><small>Oportunidades observadas de {dates(data.from,data.to)}.</small>
    {totals.observed===0 ? <p className="panel muted">Nenhuma oportunidade observada neste recorte.</p> : <>
      <section className="panel commercial-stats" aria-label="Indicadores do funil">
        {metrics.map(metric=><div className="stat" key={metric.key}><small>{metric.label}</small><strong>{metric.key==="compatible" && totals.evaluated===0 ? "Sem base" : totals[metric.key]}</strong></div>)}
        <div className="stat"><small>Taxa de resposta</small><strong>{percent(totals.responseRate)}</strong></div>
        <div className="stat"><small>Taxa de contratação</small><strong>{percent(totals.hireRate)}</strong></div>
      </section>
      <small>{totals.evaluated} oportunidades com nota atual. As duas taxas consideram os envios registrados. Aprovações internas contam como preparo.</small>
      <section className="panel compact"><h2>Valores contratados</h2>
        {data.contracts.length===0 ? <p className="muted">Nenhum valor contratado informado.</p> : <ul className="plain-list">
          {data.contracts.map(item=><li key={item.currency} className="heading">
            <span>{item.projects} {item.projects===1?"contrato":"contratos"} · {item.currency}</span>
            <span>Total <strong>{money(item.total,item.currency)}</strong> · Ticket médio <strong>{money(item.average,item.currency)}</strong></span>
          </li>)}
        </ul>}
        {totals.missingValue>0 && <small>{totals.missingValue} contratações sem valor ou moeda.</small>}
      </section>
      <Breakdown title="Por fonte" rows={data.sources} names={names} />
      <Breakdown title="Por categoria" rows={data.categories} names={{}} />
    </>}
  </div>;
}

function Distribution({title,items,names={}}:{title:string;items:Count[];names?:Record<string,string>}) {
  return <div className="panel compact"><h2>{title}</h2>{items.length===0?<p className="muted">Sem registros.</p>:<ul className="plain-list">
    {items.map(item=><li className="heading" key={item.name}><span>{names[item.name]??item.name}</span><strong>{item.count}</strong></li>)}
  </ul>}</div>;
}

function MarketView({data,names}:{data:Market;names:Record<string,string>}) {
  return <div className="stack">
    <div className="panel compact"><h2>{data.size} {data.size===1?"oportunidade observada":"oportunidades observadas"}</h2>
      <small>{dates(data.from,data.to)} · Amostra de oportunidades registradas no EiFreela.</small>
      {data.truncated && <p>Recorte limitado aos 5.000 registros mais recentes.</p>}
      {data.insufficient && <p>Amostra pequena para inferir tendências. Importações manuais podem concentrar categorias ou fontes.</p>}
      {!data.insufficient && <p>A amostra pode concentrar categorias ou fontes e cobre somente os anúncios registrados.</p>}
    </div>
    {data.size===0 ? <p className="muted">Nenhum anúncio neste período.</p> : <>
      <div className="grid-two"><Distribution title="Tecnologias observadas" items={data.technologies.map(item=>({name:item.name,count:item.count}))} />
        <Distribution title="Categorias recorrentes" items={data.categories} />
        <Distribution title="Distribuição por fonte" items={data.sources} names={names} />
        <Distribution title="Evolução mensal" items={data.months} /></div>
      <div className="grid-two">
        <section className="panel compact"><h2>Faixas de orçamento anunciado</h2>
          {data.budgets.length===0?<p className="muted">Nenhum orçamento com moeda informada.</p>:<ul className="plain-list">
            {data.budgets.map(item=><li key={item.currency}>{money(item.min,item.currency)} a {money(item.max,item.currency)} · {item.known} anúncios</li>)}
          </ul>}
        </section>
        <section className="panel compact"><h2>Concorrência observada</h2>
          {data.competition ? <p>{data.competition.min} a {data.competition.max} propostas em {data.competition.known} anúncios, média {data.competition.average.toLocaleString("pt-BR")}.</p>
            : <p className="muted">Nenhuma contagem de propostas informada.</p>}
          <h3>Dados ausentes</h3>
          <dl className="grid-two credentials">{Object.entries({
            "Orçamento":data.missing.budget,"Moeda em orçamento conhecido":data.missing.currency,
            "Concorrência":data.missing.competition,"Categoria":data.missing.category,"Tecnologias reconhecidas":data.missing.technology,
          }).map(([label,value])=><div key={label}><dt>{label}</dt><dd>{value} · {percent(Math.round(value*1000/data.size)/10)}</dd></div>)}</dl>
        </section>
      </div>
      <section className="panel compact"><h2>Competências e portfólio</h2>
        <p>{data.size} anúncios e {data.mandatoryItems} menções a requisitos obrigatórios explícitos neste recorte.</p>
        {data.recommendations.length===0?<p className="muted">Sem evidência recorrente suficiente para recomendar uma ação.</p>:<ul className="plain-list">
          {data.recommendations.map(item=><li className="compact" key={item.topic}>
            <div><h3>{item.topic}</h3><p>{item.action}</p></div>
            <small>{item.observed} anúncios{item.mandatory>0 && ` · ${item.mandatory} ocorrências obrigatórias`}
              {item.potentialCoverage!==null && ` · até ${percent(item.potentialCoverage)} dos requisitos explícitos poderiam ser cobertos, se confirmados`}</small>
            {item.projects.length>0 && <p>Projetos relacionados: {item.projects.join(", ")}</p>}
            <details><summary>Ver evidências</summary><ul className="plain-list">{item.evidence.map(entry=><li key={entry.id}>
              <Link className="link" href={`/opportunities/${entry.id}`}>{entry.title}</Link><p><small>{entry.note}</small></p>
            </li>)}</ul></details>
          </li>)}
        </ul>}
      </section>
    </>}
  </div>;
}

export default function CommercialPage() {
  const [tab,setTab]=useState<"indicators"|"market">("indicators");
  const [params,setParams]=useState("");
  const sources=useApi<Source[]>("/api/v1/sources");
  const result=useApi<Indicators|Market>(`/api/v1/commercial/${tab}?${params}`);
  const names=Object.fromEntries((sources?.value??[]).map(source=>[source.code,source.name]));
  function filter(event:FormEvent<HTMLFormElement>){
    event.preventDefault();
    const data=new URLSearchParams();
    for(const [key,value] of new FormData(event.currentTarget)) if(typeof value==="string" && value) data.set(key,value);
    setParams(data.toString());
  }
  return <div className="stack"><header className="heading"><div><h1>Inteligência comercial</h1><p>Resultados do seu funil e sinais dos anúncios observados.</p></div></header>
    <div className="row"><button className="btn" aria-pressed={tab==="indicators"} onClick={()=>setTab("indicators")}>Indicadores comerciais</button>
      <button className="btn" aria-pressed={tab==="market"} onClick={()=>setTab("market")}>Mercado e portfólio</button></div>
    <form onSubmit={filter} className="panel compact"><div className="grid-two">
      <label>De<input name="from" type="date" /></label><label>Até<input name="to" type="date" /></label>
      <label>Fonte<select name="source"><option value="">Todas</option>{sources?.value?.map(source=><option key={source.code} value={source.code}>{source.name}</option>)}</select></label>
    </div><div><button className="btn primary">Aplicar recorte</button></div></form>
    {result?.error?<p role="alert" className="error">{result.error}</p>:!result?.value?<p role="status">Carregando indicadores…</p>
      :"totals" in result.value?<IndicatorView data={result.value} names={names} />:<MarketView data={result.value} names={names} />}
  </div>;
}
