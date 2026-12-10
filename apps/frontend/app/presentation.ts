import type { OpportunityData, Source } from "./api";

const dates = new Intl.DateTimeFormat("pt-BR", { dateStyle: "short", timeStyle: "short" });
const amount = new Intl.NumberFormat("pt-BR", { minimumFractionDigits: 2, maximumFractionDigits: 2 });

export function date(value?: string | null) {
  return value ? dates.format(new Date(value)) : "Não informada";
}

export function budget(data: OpportunityData) {
  const { budgetMin: min, budgetMax: max, currency } = data;
  if (min === null && max === null) return "Não informado";
  const value = min !== null && max !== null
    ? `${amount.format(min)} a ${amount.format(max)}`
    : min !== null ? `A partir de ${amount.format(min)}` : `Até ${amount.format(max!)}`;
  return currency ? `${value} ${currency}` : `${value} · moeda não informada`;
}

export const statusLabels = { OPEN: "Aberta", CLOSED: "Encerrada", UNKNOWN: "Desconhecido" };

export function sourceMode(source: Source) {
  return source.operationalStatus === "MANUAL_ONLY" ? "Importação assistida" : "Coleta autorizada";
}

export function safeLink(value?: string | null) {
  if (!value) return null;
  try {
    const url = new URL(value);
    return (url.protocol === "https:" || url.protocol === "http:") && !url.username && !url.password ? url.href : null;
  } catch {
    return null;
  }
}
