export type Source = {
  code: string; name: string; baseUrl: string | null; type: "MANUAL" | "PLATFORM";
  feasibility: "APPROVED" | "APPROVED_WITH_RESERVATIONS" | "BLOCKED" | "UNVERIFIED";
  operationalStatus: "MANUAL_ONLY" | "AUTOMATED";
};
export type OpportunityData = {
  title: string;
  description: string;
  category: string | null;
  publishedAt: string | null;
  status: "OPEN" | "CLOSED" | "UNKNOWN" | null;
  budgetMin: number | null;
  budgetMax: number | null;
  currency: string | null;
  deadline: string | null;
  proposalCount: number | null;
  experienceLevel: string | null;
};
export type Opportunity = {
  id: string;
  sourceCode: string;
  externalId: string | null;
  originalUrl: string;
  firstObservedAt: string;
  updatedAt: string;
  createdAt: string;
  favorite: boolean;
  archived: boolean;
  matchingScore?: number | null;
  matchingCoverage?: number | null;
  matchingStale?: boolean | null;
  lastObservedAt: string;
  data: OpportunityData;
};
export type Page<T> = { items: T[]; page: number; totalElements: number; totalPages: number };
export type OpportunityPage = Page<Opportunity>;
export type Snapshot = {
  id: string; observedAt: string;
  state: { originalUrl: string; externalId: string | null; data: OpportunityData };
};
export type ImportResult = { outcome: "CREATED" | "UPDATED" | "DUPLICATE"; opportunity: Opportunity };

export async function api<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(path, { cache: "no-store", ...init });
  if (!response.ok) {
    const problem: { detail?: string } | null = response.headers.get("content-type")?.includes("application/problem+json")
      ? await response.json().catch(() => null)
      : null;
    throw new Error(problem?.detail ?? "Não foi possível concluir a solicitação. Tente novamente.");
  }
  return response.json() as Promise<T>;
}

export function message(error: unknown) {
  return error instanceof Error ? error.message : "Ocorreu um erro inesperado.";
}
