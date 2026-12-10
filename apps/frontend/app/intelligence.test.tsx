import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import { NextRequest } from "next/server";
import { proxy } from "../proxy";
import { AiReview } from "./ai-review";
import { AnalysisPanel } from "./opportunities/analysis-panel";
import type { Opportunity } from "./api";

afterEach(() => { cleanup(); vi.unstubAllGlobals(); });

it("requires explicit authorization and keeps draft and link consent separate", () => {
  const submit = vi.fn();
  render(<AiReview text="Anúncio sintético" label="Revisar com IA" busy={false} generation automatic onSubmit={submit} />);
  fireEvent.click(screen.getByRole("button", { name: "Revisar com IA" }));
  expect(submit).not.toHaveBeenCalled();
  fireEvent.click(screen.getByLabelText(/Autorizo o processamento/));
  fireEvent.change(screen.getByRole("textbox", { name: "Trecho autorizado" }), { target: { value: "Trecho autorizado" } });
  fireEvent.click(screen.getByRole("button", { name: "Revisar com IA" }));
  expect(submit).toHaveBeenCalledWith({
    excerpt: "Trecho autorizado", authorized: true, linksAuthorized: false, allowAutomaticDraft: false,
  });
});

it("keeps local analysis and manual drafts accessible when AI is unconfigured", async () => {
  const state = { snapshotId: "snap", extractionAvailable: false, proposalsAvailable: false, latest: null, commercial: null };
  const client = vi.fn(async (path: string, init?: RequestInit) => {
    if (path.endsWith("/history")) return Response.json([]);
    if (init?.method === "POST") {
      expect(JSON.parse(String(init.body))).toMatchObject({ useAi: false, authorized: false, snapshotId: "snap" });
      return Response.json({ analysis: state, automatic: { proposalId: null, warning: null } });
    }
    return Response.json(state);
  });
  vi.stubGlobal("fetch", client);
  render(<AnalysisPanel item={{ id: "synthetic", data: { title: "Título", description: "Texto" } } as Opportunity} revision={0} />);
  await screen.findByText(/Extração com IA indisponível/);
  expect(screen.getByText("Novo rascunho manual")).toBeTruthy();
  fireEvent.click(screen.getByRole("button", { name: "Analisar localmente" }));
  await screen.findByText("Análise disponível.");
  expect(screen.queryByText("Gerar sugestão de proposta")).toBeNull();
});


it("validates browser origin before forwarding to a different local backend port", () => {
  const path = "http://127.0.0.1:3101/api/v1/opportunities/test/analysis";
  const headers = { host: "127.0.0.1:3101", origin: "http://127.0.0.1:3101", "sec-fetch-site": "same-origin" };
  const permitted = proxy(new NextRequest(path, { method: "POST", headers }));
  expect(permitted.status).toBe(200);
  expect(permitted.headers.has("x-middleware-request-origin")).toBe(false);
  expect(permitted.headers.get("x-middleware-request-sec-fetch-site")).toBe("same-origin");
  expect(proxy(new NextRequest(path, { headers: { ...headers, origin: "http://127.0.0.1:3102" } })).status).toBe(403);
});
