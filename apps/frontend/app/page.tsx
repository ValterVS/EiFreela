"use client";

import { useEffect, useState } from "react";
import { api, message, type Opportunity, type OpportunityPage, type Source } from "./api";
import { ImportForm } from "./import-form";

type Load<T> = { path: string; revision: number } & ({ value: T; error?: never } | { error: string; value?: never });

function useApi<T>(path: string | null, revision = 0) {
  const [load, setLoad] = useState<Load<T> | null>(null);
  useEffect(() => {
    if (!path) return;
    const controller = new AbortController();
    api<T>(path, { signal: controller.signal }).then(
      (value) => { if (!controller.signal.aborted) setLoad({ path, revision, value }); },
      (error: unknown) => { if (!controller.signal.aborted) setLoad({ path, revision, error: message(error) }); },
    );
    return () => controller.abort();
  }, [path, revision]);
  return load?.path === path && load.revision === revision ? load : null;
}

const quietButton = "rounded-lg border border-[#c8d1c9] px-3 py-2 text-sm font-semibold text-[#245340] hover:bg-[#eaf0ea]";
const date = new Intl.DateTimeFormat("pt-BR", { dateStyle: "medium", timeStyle: "short" });
const amount = new Intl.NumberFormat("pt-BR", { maximumFractionDigits: 2 });

function OpportunityDetail({ item, source }: { item: Opportunity; source: string }) {
  const { data } = item;
  const status = { OPEN: "Aberta", CLOSED: "Encerrada", UNKNOWN: "Desconhecido" };
  const budget = [
    data.budgetMin === null ? null : `Mín. ${amount.format(data.budgetMin)}`,
    data.budgetMax === null ? null : `Máx. ${amount.format(data.budgetMax)}`,
  ].filter(Boolean).join(" · ");
  const fields = [
    ["Origem", source],
    ["ID externo", item.externalId],
    ["Categoria", data.category],
    ["Status", data.status && status[data.status]],
    ["Orçamento", budget ? `${budget}${data.currency ? ` ${data.currency}` : ""}` : data.currency],
    ["Prazo", data.deadline],
    ["Propostas", data.proposalCount],
    ["Experiência", data.experienceLevel],
    ["Publicação", data.publishedAt && date.format(new Date(data.publishedAt))],
    ["Última observação", date.format(new Date(item.lastObservedAt))],
  ];

  return <article className="mt-5 border-t border-[#e0e5df] pt-5">
    <h3 className="break-words text-xl font-semibold">{data.title}</h3>
    <p className="mt-4 whitespace-pre-wrap break-words text-sm leading-relaxed">{data.description}</p>
    <dl className="my-5 grid gap-3 text-sm sm:grid-cols-2">
      {fields.map(([label, value]) => value !== null && value !== "" && <div key={label}>
        <dt className="text-[#52645b]">{label}</dt><dd className="break-words font-medium">{value}</dd>
      </div>)}
    </dl>
    <a href={item.originalUrl} target="_blank" rel="noopener noreferrer" className="text-sm font-semibold text-[#26624e] underline">
      Abrir anúncio original
    </a>
  </article>;
}

export default function Home() {
  const [page, setPage] = useState(0);
  const [selected, setSelected] = useState<string | null>(null);
  const [revision, setRevision] = useState(0);
  const refresh = () => setRevision((value) => value + 1);

  const [connection, setConnection] = useState(0);
  const reconnect = () => { setConnection((value) => value + 1); refresh(); };
  const health = useApi<{ status: string }>("/actuator/health", connection);
  const sources = useApi<Source[]>("/api/v1/sources", connection);
  const listing = useApi<OpportunityPage>(`/api/v1/opportunities?page=${page}&size=10`, revision);
  const detail = useApi<Opportunity>(selected ? `/api/v1/opportunities/${selected}` : null, revision);
  const online = health?.value?.status === "UP";
  const sourceName = (code: string) => sources?.value?.find((source) => source.code === code)?.name ?? code;

  return (
    <>
      <header className="border-b border-[#d9e1d9] bg-[#fcfdfb]">
        <div className="mx-auto flex max-w-6xl flex-wrap items-center justify-between gap-3 px-5 py-4 sm:px-8">
          <span className="text-xl font-bold tracking-tight">EiFreela</span>
          <div className="flex items-center gap-3 text-sm">
            <span role="status" className="flex items-center gap-2 text-[#405349]">
              <span aria-hidden="true" className={`size-2 rounded-full ${online ? "bg-[#308267]" : health ? "bg-[#a4493e]" : "bg-[#9a7c42]"}`} />
              {health === null ? "Verificando backend…" : online ? "Backend disponível" : "Backend indisponível"}
            </span>
            {health && !online && <button onClick={reconnect} className={quietButton}>Reconectar</button>}
          </div>
        </div>
      </header>
      <main className="mx-auto max-w-6xl px-5 py-9 sm:px-8 sm:py-12">
        <h1 className="text-3xl font-bold tracking-tight sm:text-4xl">Oportunidades</h1>
        <p className="mt-2 text-sm text-[#52645b]">Organize os projetos freelancer que você encontrou.</p>
        <div className="mt-7 grid items-start gap-5 lg:grid-cols-[minmax(0,1.55fr)_minmax(0,1fr)]">
          <section aria-labelledby="list-heading" className="min-w-0 rounded-xl border border-[#d9e1d9] bg-white p-5 sm:p-6">
            <div className="flex items-center justify-between gap-3">
              <h2 id="list-heading" className="text-lg font-semibold">{selected ? "Detalhes da oportunidade" : "Projetos importados"}</h2>
              {selected ? <button onClick={() => setSelected(null)} className={quietButton}>Voltar à lista</button>
                : listing?.value && <span className="text-sm text-[#52645b]">{listing.value.totalElements} no total</span>}
            </div>
            {selected ? (
              detail?.error ? <p role="alert" className="mt-4 text-sm text-[#952b2b]">{detail.error}</p>
                : detail?.value ? <OpportunityDetail item={detail.value} source={sourceName(detail.value.sourceCode)} />
                : <p role="status" className="mt-4 text-sm">Carregando detalhes…</p>
            ) : (
              listing?.error ? <div className="mt-4 grid justify-items-start gap-3">
                <p role="alert" className="text-sm text-[#952b2b]">{listing.error}</p>
                <button onClick={reconnect} className={quietButton}>Tentar novamente</button>
              </div> : !listing?.value ? <p role="status" className="mt-4 text-sm">Carregando oportunidades…</p>
                : !listing.value.items.length ? <p className="mt-5 border-t border-[#e0e5df] py-6 text-sm text-[#52645b]">
                  Nenhuma oportunidade importada. Adicione um projeto pelo formulário.
                </p> : <>
                  <ul className="mt-4 divide-y divide-[#e0e5df] border-y border-[#e0e5df]">
                    {listing.value.items.map((item) => <li key={item.id}>
                      <button type="button" onClick={() => setSelected(item.id)}
                        className="grid w-full gap-1 px-2 py-4 text-left hover:bg-[#f5f8f4]">
                        <span className="break-words font-semibold text-[#245340]">{item.data.title}</span>
                        <span className="text-sm text-[#52645b]">{sourceName(item.sourceCode)}{item.data.category && ` · ${item.data.category}`}</span>
                      </button>
                    </li>)}
                  </ul>
                  {listing.value.totalPages > 1 && <nav aria-label="Paginação" className="mt-4 flex flex-wrap items-center gap-3 text-sm">
                    <button disabled={page === 0} onClick={() => setPage(page - 1)} className={quietButton}>Anterior</button>
                    <span>Página {page + 1} de {listing.value.totalPages}</span>
                    <button disabled={page + 1 >= listing.value.totalPages} onClick={() => setPage(page + 1)} className={quietButton}>Próxima</button>
                  </nav>}
                </>
            )}
          </section>
          <section aria-labelledby="import-heading" className="min-w-0 rounded-xl border border-[#d9e1d9] bg-white p-5 sm:p-6">
            <h2 id="import-heading" className="text-lg font-semibold">Importação manual</h2>
            <div className="mt-4">
              {sources?.error ? <p role="alert" className="text-sm text-[#952b2b]">Não foi possível carregar as origens.</p>
                : sources?.value ? <ImportForm sources={sources.value} onImported={() => {
                  setPage(0);
                  setSelected(null);
                  refresh();
                }} />
                : <p role="status" className="text-sm">Carregando origens…</p>}
            </div>
          </section>
        </div>
      </main>
    </>
  );
}
