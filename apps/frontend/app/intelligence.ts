export type Language = "PT_BR" | "EN";
export type Weight = "technology" | "mandatory" | "portfolio" | "complexity" | "availability" | "preferences";

export const weightLabels: Record<Weight, string> = {
  technology: "Tecnologias", mandatory: "Requisitos obrigatórios", portfolio: "Experiência e portfólio",
  complexity: "Complexidade", availability: "Disponibilidade", preferences: "Preferências",
};

export type Style = {
  language: Language; tone: string; length: "SHORT" | "MEDIUM"; greeting: string;
  portfolio: boolean; links: boolean; values: boolean; deadlines: boolean; avoid: string | null; notes: string | null;
};
export type Settings = {
  revision: number;
  data: { weights: Record<Weight, number>; style: Style; autoDraft: boolean; minScore: number; minCoverage: number };
};
export type Usage = {
  extractionAvailable: boolean; proposalsAvailable: boolean; extractionModel: string; proposalModel: string;
  operationLimit: number; dailyLimit: number; monthlyLimit: number; dailyUsed: number; monthlyUsed: number;
  recent: { id: string; operation: string; model: string; status: string; startedAt: string; inputTokens: number | null;
    outputTokens: number | null; estimatedCost: number | null; errorCode: string | null }[];
};
export type ExampleData = { title: string; text: string; language: Language; tags: string | null; approved: boolean; preferred: boolean };
export type Example = { id: string; revision: number; data: ExampleData };

export type Extraction = {
  category: string; classification: "FACT" | "INFERENCE" | "ESTIMATE" | "RECOMMENDATION" | "UNKNOWN";
  text: string; evidence: string | null;
};
export type Adjustment = { minHours: number | null; maxHours: number | null; minDays: number | null; maxDays: number | null;
  offerValue: number | null; offerDays: number | null };
export type Commercial = Adjustment & {
  suggestedMin: number | null; suggestedMax: number | null; complexity: "LOW" | "MEDIUM" | "HIGH" | null;
  externalMin: number | null; externalMax: number | null; externalCurrency: string | null; attractiveness: string; nextStep: string;
};
export type Workspace = {
  snapshotId: string; extractionAvailable: boolean; proposalsAvailable: boolean; commercial: Commercial | null;
  latest: { id: string; snapshotId: string; createdAt: string; algorithm: string; mode: "AI" | "LOCAL"; stale: boolean;
    adjustment: Adjustment | null;
    output: {
      extraction: { items: Extraction[] };
      matching: { score: number | null; coverage: number; blockers: string[]; pending: string[]; technologies: string[];
        gaps: string[]; requirementKnowledge?: number | null; related: { id: string; name: string; implemented: string }[];
        factors: { key: Weight; weight: number; score: number | null; known: boolean; reason: string; evidence: string[]; knownItems?: number | null; totalItems?: number | null }[] };
      hourlyRate: number | null; weeklyHours: number | null; announcedMin: number | null; announcedMax: number | null;
      announcedCurrency: string | null; competition: number | null;
    };
  } | null;
};
export type AnalysisResponse = { analysis: Workspace; automatic: { proposalId: string | null; warning: string | null } };
export type AnalysisHistory = { id: string; snapshotId: string; mode: "AI" | "LOCAL"; algorithm: string; score: number | null; coverage: number; createdAt: string };
export type ProposalContent = { text: string; language: Language; value: number | null; days: number | null };
export type ProposalState = "DRAFT" | "APPROVED" | "ARCHIVED";
export type ProposalVersion = { revision: number; status: ProposalState; kind: string; data: ProposalContent; analysisId: string | null; createdAt: string };
export type Proposal = { id: string; opportunityId: string; title: string; originalUrl: string; status: ProposalState; revision: number;
  current: ProposalVersion; history: ProposalVersion[]; page: number; more: boolean };
export type ProposalList = { items: { id: string; status: ProposalState; title: string; updatedAt: string }[]; page: number; more: boolean };

export const states: Record<ProposalState, string> = { DRAFT: "Rascunho", APPROVED: "Aprovada", ARCHIVED: "Arquivada" };

export function money(value: number | null, currency?: string | null) {
  return value === null ? "Não informado" : `${new Intl.NumberFormat("pt-BR", { minimumFractionDigits: 2, maximumFractionDigits: 2 }).format(value)}${currency ? " " + currency : ""}`;
}

export function numeric(form: FormData, name: string): number | null {
  const value = String(form.get(name) ?? "").trim();
  return value === "" ? null : Number(value);
}
