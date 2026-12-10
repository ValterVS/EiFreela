import { act, cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import Home from "./page";
import type { Opportunity } from "./api";

const row: Opportunity = {
  id: "synthetic-id", sourceCode: "manual", originalUrl: "https://example.invalid/job", externalId: null,
  firstObservedAt: "2025-02-01T12:00:00Z", lastObservedAt: "2025-02-01T12:00:00Z",
  data: {
    title: "Projeto sintético", description: "<script>texto literal</script>", category: null,
    publishedAt: null, status: null, budgetMin: null, budgetMax: null, currency: null,
    deadline: null, proposalCount: null, experienceLevel: null,
  },
};

function mockApi(list: () => Promise<Response>, extra: (path: string, init?: RequestInit) => Response = () => {
  throw new Error("Unexpected test request");
}) {
  const fetch = vi.fn(async (path: string, init?: RequestInit) => {
    if (path === "/actuator/health") return Response.json({ status: "UP" });
    if (path === "/api/v1/sources") return Response.json([{ code: "manual", name: "Outra origem" }]);
    if (path.startsWith("/api/v1/opportunities?")) return list();
    return extra(path, init);
  });
  vi.stubGlobal("fetch", fetch);
  return fetch;
}

function page(items: Opportunity[] = []) {
  return Response.json({ items, page: 0, totalElements: items.length, totalPages: items.length ? 1 : 0 });
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

describe("EiFreela", () => {
  it("shows loading before the empty state and displays backend health", async () => {
    let complete!: (response: Response) => void;
    const pending = new Promise<Response>((resolve) => { complete = resolve; });
    mockApi(() => pending);
    render(<Home />);
    expect(screen.getByText("Carregando oportunidades…")).toBeTruthy();
    await screen.findByText("Backend disponível");
    await act(async () => { complete(page()); });
    expect(screen.getByText(/Nenhuma oportunidade importada/)).toBeTruthy();
  });

  it("loads a selected opportunity and renders its description as text", async () => {
    mockApi(async () => page([row]), (path) => {
      expect(path).toBe("/api/v1/opportunities/synthetic-id");
      return Response.json(row);
    });
    const { container } = render(<Home />);
    fireEvent.click(await screen.findByRole("button", { name: /Projeto sintético/ }));
    await screen.findByText("<script>texto literal</script>");
    expect(container.querySelector("script")).toBeNull();
    expect(screen.getByRole("link", { name: "Abrir anúncio original" }).getAttribute("href")).toBe(row.originalUrl);
  });

  it("retries a list error and clears it after a successful response", async () => {
    const listing = vi.fn<() => Promise<Response>>()
      .mockResolvedValueOnce(new Response(null, { status: 503 }))
      .mockResolvedValueOnce(page());
    mockApi(listing);
    render(<Home />);
    await screen.findByRole("alert");
    fireEvent.click(screen.getByRole("button", { name: "Tentar novamente" }));
    await screen.findByText(/Nenhuma oportunidade importada/);
    expect(screen.queryByRole("alert")).toBeNull();
  });

  it("keeps the form on an import error and refreshes the list on success", async () => {
    let count = 0;
    const fetch = mockApi(async () => page(count === 2 ? [row] : []), (path, init) => {
      expect(path).toBe("/api/v1/opportunities/import");
      expect(init?.method).toBe("POST");
      expect(JSON.parse(String(init?.body))).toEqual({
        sourceCode: "manual", originalUrl: row.originalUrl, title: row.data.title, description: "Descrição",
      });
      count++;
      return count === 1
        ? new Response(JSON.stringify({ detail: "O link não corresponde à plataforma." }), {
          status: 400, headers: { "Content-Type": "application/problem+json" },
        })
        : Response.json({ outcome: "CREATED", opportunity: row }, { status: 201 });
    });
    render(<Home />);
    await screen.findByRole("option", { name: "Outra origem" });
    fireEvent.change(screen.getByLabelText("Origem"), { target: { value: "manual" } });
    fireEvent.change(screen.getByLabelText("Link original"), { target: { value: row.originalUrl } });
    fireEvent.change(screen.getByLabelText("Título"), { target: { value: row.data.title } });
    fireEvent.change(screen.getByLabelText("Descrição"), { target: { value: "Descrição" } });
    const button = screen.getByRole("button", { name: "Importar oportunidade" });
    fireEvent.click(button);
    await screen.findByText("O link não corresponde à plataforma.");
    expect((screen.getByLabelText("Título") as HTMLInputElement).value).toBe(row.data.title);
    fireEvent.click(button);
    await screen.findByText("Oportunidade importada.");
    await screen.findByRole("button", { name: /Projeto sintético/ });
    await waitFor(() => expect(fetch.mock.calls.filter(([url]) => url.endsWith("/import"))).toHaveLength(2));
  });
});
