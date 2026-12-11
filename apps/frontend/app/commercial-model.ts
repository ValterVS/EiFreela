export const commercialStates = {
  SAVED: "Salva", ANALYZING: "Em análise", PROPOSAL_PREPARED: "Proposta preparada", PROPOSAL_SENT: "Proposta enviada",
  CLIENT_RESPONDED: "Cliente respondeu", NEGOTIATING: "Em negociação", HIRED: "Contratada", IN_PROGRESS: "Em andamento",
  COMPLETED: "Concluída", LOST: "Perdida", DISCARDED: "Descartada",
};
export type State = keyof typeof commercialStates;
export type Page<T> = { items: T[]; page: number; more: boolean };
export type ApplicationData = {
  proposal: { id: string; revision: number } | null; offered: number | null; negotiated: number | null; contracted: number | null;
  currency: string | null; days: number | null; notes: string | null; nextStep: string | null; lossReason: string | null; reminder: string | null;
};
export type Application = { id: string; opportunityId: string; title: string; source: string; revision: number; state: State;
  updatedAt: string; data: ApplicationData };
export type ApplicationEvent = { revision: number; state: State; transition: boolean; at: string; data: ApplicationData };
export type ProposalVersion = { proposalId: string; revision: number; status: string; kind: string; at: string };
export const notificationLabels: Record<string, string> = { RELEVANT: "Oportunidade relevante", REVIEW: "Revisão pendente",
  UPDATED: "Oportunidade acompanhada atualizada", PROPOSAL: "Proposta preparada", NEGOTIATION: "Negociação pendente",
  REMINDER: "Lembrete comercial", SUMMARY: "Resumo autorizado" };
export const deliveryLabels: Record<string, string> = { PENDING: "Na fila", CLAIMED: "Em entrega", SENT: "Entregue", SKIPPED: "Não encaminhada",
  RETRY: "Nova tentativa agendada", FAILED: "Falhou", UNCERTAIN: "Entrega incerta" };
export const processLabels: Record<string, string> = { PENDING: "Na fila", RUNNING: "Em processamento", REVIEW: "Aguardando revisão",
  DONE: "Processada", FAILED: "Falhou", SUPERSEDED: "Snapshot substituído" };
export type Notification = { id: string; kind: string; opportunityId: string; applicationId: string | null; proposalId: string | null;
  title: string; source: string; detail: string | null; createdAt: string; readAt: string | null; telegramState: string;
  score: number | null; coverage: number | null; knowledge: number | null; errorCode: string | null };
export type Processing = { snapshotId: string; opportunityId: string; title: string; state: string; createdAt: string; attempts: number; errorCode: string | null };
export type Preferences = { telegramConfigured: boolean; preferences: { revision: number; data: {
  telegram: boolean; summaries: boolean; minScore: number; minCoverage: number; minKnowledge: number; sources: string[];
  categories: string[]; mode: "IMMEDIATE" | "DIGEST"; zone: string; quietStart: string; quietEnd: string; digestTime: string;
} } };
export type Funnel = { type: string; label: string | null; observed: number; compatible: number; evaluated: number; prepared: number; sent: number;
  responded: number; negotiating: number; hired: number; completed: number; missingValue: number; responseRate: number | null; hireRate: number | null };
export type Indicators = { from: string; to: string; totals: Funnel; contracts: { currency: string; projects: number; total: number; average: number }[];
  sources: Funnel[]; categories: Funnel[] };
export type Evidence = { id: string; title: string; note: string };
export type Count = { name: string; count: number };
export type Market = { from: string; to: string; size: number; truncated: boolean; insufficient: boolean;
  technologies: (Count & { evidence: Evidence[] })[]; categories: Count[]; sources: Count[]; months: Count[];
  budgets: { currency: string; known: number; min: number; max: number }[]; competition: { known: number; min: number; max: number; average: number } | null;
  missing: { budget: number; currency: number; competition: number; category: number; technology: number }; mandatoryItems: number;
  recommendations: { topic: string; action: string; observed: number; mandatory: number; potentialCoverage: number | null; projects: string[]; evidence: Evidence[] }[] };
