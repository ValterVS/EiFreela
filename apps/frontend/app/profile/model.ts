export type Skill = {
  name: string;
  category?: string | null;
  level?: keyof typeof levels | null;
  evidence?: keyof typeof evidence | null;
  notes?: string | null;
  preference?: keyof typeof preferences | null;
};

export type Language = { name: string; level: string };
export type ProfileData = {
  name: string; summary: string | null; github: string | null; website: string | null;
  languages: Language[]; weeklyHours: number | null; workPreferences: string | null;
  minimumBudget: number | null; hourlyRate: number | null; preferredTechnologies: string[];
  avoidedTechnologies: string[]; categories: string[]; skills: Skill[];
};
export type Profile = { revision: number; data: ProfileData };

export type ProjectData = {
  name: string; summary: string; description: string | null; status: keyof typeof projectStatus | null;
  technologies: string[]; implementedFeatures: string | null; plannedFeatures: string | null;
  github: string | null; demo: string | null; evidence: string | null; notes: string | null;
};
export type Project = { id: string; revision: number; data: ProjectData; createdAt: string; updatedAt: string };

export const levels = {
  LEARNING: "Estudando", BASIC: "Básico", INTERMEDIATE: "Intermediário", ADVANCED: "Avançado", EXPERT: "Especialista",
};
export const evidence = { SELF_REPORTED: "Autodeclarada", VERIFIED: "Comprovada" };
export const preferences = { PREFER: "Preferir", NEUTRAL: "Neutra", AVOID: "Evitar" };
export const projectStatus = { PLANNED: "Planejado", IN_PROGRESS: "Em desenvolvimento", COMPLETED: "Concluído", PAUSED: "Pausado" };

export function formValues(form: HTMLFormElement) {
  const data = new FormData(form);
  const text = (name: string) => String(data.get(name) ?? "").trim();
  const optional = (name: string) => text(name) || null;
  const list = (name: string) => text(name).split(/[,\n]/).map(value => value.trim()).filter(Boolean);
  const number = (name: string) => text(name) === "" ? null : Number(text(name));
  return { text, optional, list, number };
}
