import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import Home from "./page";
import ImportPage from "./opportunities/import/page";
import { assisted, sourceFor } from "./opportunities/assisted";
import { safeLink } from "./presentation";
import { Shell } from "./shell";

vi.mock("next/navigation", () => ({ usePathname: () => "/" }));

const manual = { code: "manual", name: "Outra origem", feasibility: "APPROVED_WITH_RESERVATIONS",
  operationalStatus: "MANUAL_ONLY", baseUrl: null, type: "MANUAL" };
const emptyOverview = { counts: { total: 0, open: 0, favorites: 0 }, distribution: [], recent: [], sources: [manual] };

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  localStorage.clear();
  delete document.documentElement.dataset.theme;
});

describe("EiFreela", () => {
  it("shows loading and then real dashboard totals with source availability", async () => {
    let complete!: (response: Response) => void;
    const pending = new Promise<Response>((resolve) => { complete = resolve; });
    vi.stubGlobal("fetch", vi.fn(async (path: string) => {
      if (path === "/actuator/health") return Response.json({ status: "UP" });
      expect(path).toBe("/api/v1/overview");
      return pending;
    }));
    render(<Home />);
    expect(screen.getByText("Carregando a visão geral…")).toBeTruthy();
    await screen.findByText("Backend disponível");
    await act(async () => { complete(Response.json(emptyOverview)); });
    expect(screen.getByText("Nenhuma oportunidade importada.")).toBeTruthy();
    expect(screen.getByText("Importação assistida")).toBeTruthy();
  });

  it("retries a dashboard error", async () => {
    const overview = vi.fn<() => Promise<Response>>()
      .mockResolvedValueOnce(new Response(null, { status: 503 }))
      .mockResolvedValueOnce(Response.json(emptyOverview));
    vi.stubGlobal("fetch", vi.fn(async (path: string) => path === "/actuator/health"
      ? Response.json({ status: "UP" }) : overview()));
    render(<Home />);
    await screen.findByRole("alert");
    fireEvent.click(screen.getByRole("button", { name: "Tentar novamente" }));
    await screen.findByText("Nenhuma oportunidade importada.");
    expect(screen.queryByRole("alert")).toBeNull();
  });

  it("uses only explicit fields and an exact platform domain", () => {
    expect(assisted("Título: Revisar API\nCategoria: Integração\nDescrição: Primeira linha\nOrçamento a combinar"))
      .toEqual({ title: "Revisar API", category: "Integração", description: "Primeira linha\nOrçamento a combinar" });
    expect(assisted("Texto sem estrutura")).toEqual({ description: "Texto sem estrutura" });
    expect(sourceFor("https://www.99freelas.com.br/project/sintetico")).toBe("99freelas");
    expect(sourceFor("https://workana.com.outro.invalid/")).toBe("manual");
    expect(safeLink("javascript:alert(1)")).toBeNull();
    expect(safeLink("https://user:secret@example.invalid")).toBeNull();
  });

  it("reviews pasted data locally before requesting import and reports errors without losing input", async () => {
    const fetch = vi.fn(async (path: string, init?: RequestInit) => {
      if (path === "/api/v1/sources") return Response.json([manual]);
      expect(path).toBe("/api/v1/opportunities/import");
      expect(JSON.parse(String(init?.body))).toEqual({
        sourceCode: "manual", originalUrl: "https://example.invalid/job", title: "Sintético", description: "Texto.",
      });
      return new Response(JSON.stringify({ detail: "Link recusado." }), {
        status: 400, headers: { "content-type": "application/problem+json" },
      });
    });
    vi.stubGlobal("fetch", fetch);
    render(<ImportPage />);
    await screen.findByRole("option", { name: "Outra origem" });
    fireEvent.change(screen.getByLabelText("Link do anúncio"), { target: { value: "https://example.invalid/job" } });
    fireEvent.change(screen.getByLabelText("Texto copiado"), { target: { value: "Título: Sintético\nDescrição: Texto." } });
    fireEvent.click(screen.getByRole("button", { name: "Preparar revisão" }));
    expect(fetch).toHaveBeenCalledTimes(1);
    fireEvent.click(screen.getByRole("button", { name: "Importar oportunidade" }));
    await screen.findByText("Link recusado.");
    expect((screen.getByLabelText("Título") as HTMLInputElement).value).toBe("Sintético");
  });

  it("persists selected theme and marks active navigation", () => {
    render(<Shell><p>Conteúdo</p></Shell>);
    expect(screen.getByRole("link", { name: "Visão geral" }).getAttribute("aria-current")).toBe("page");
    fireEvent.change(screen.getByRole("combobox", { name: "Tema" }), { target: { value: "dark" } });
    expect(document.documentElement.dataset.theme).toBe("dark");
    expect(localStorage.getItem("eifreela-theme")).toBe("dark");
  });
});
