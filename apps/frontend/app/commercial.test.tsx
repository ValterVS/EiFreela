import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import ApplicationsPage from "./applications/page";
import CommercialPage from "./commercial/page";

afterEach(()=>{cleanup();vi.unstubAllGlobals();});

it("offers the same candidature from Kanban and table",async()=>{
  vi.stubGlobal("fetch",vi.fn(async()=>Response.json({items:[{
    id:"test",title:"Projeto sintético",state:"NEGOTIATING",updatedAt:"2026-01-01T12:00:00Z",data:{nextStep:"Revisar escopo"},
  }],page:0,more:false})));
  render(<ApplicationsPage />);
  expect((await screen.findByRole("link",{name:"Projeto sintético"})).getAttribute("href")).toBe("/applications/test");
  expect(screen.getByRole("region",{name:"Quadro de candidaturas"})).toBeTruthy();
  fireEvent.click(screen.getByRole("button",{name:"Tabela"}));
  expect(screen.getByRole("table")).toBeTruthy();
  expect(screen.getByText("Revisar escopo")).toBeTruthy();
});

it("keeps unknown rates separate from numeric results and labels the market sample",async()=>{
  vi.stubGlobal("fetch",vi.fn(async(path:string)=>{
    if (path.includes("/sources")) return Response.json([]);
    if (path.includes("/market")) return Response.json({from:"2026-01-01",to:"2026-01-02",size:0,insufficient:true});
    return Response.json({from:"2026-01-01",to:"2026-01-02",totals:{
      observed:1,compatible:0,evaluated:0,prepared:1,sent:0,responded:0,negotiating:0,hired:0,completed:0,
      missingValue:0,responseRate:null,hireRate:null,
    },contracts:[],categories:[],sources:[]});
  }));
  render(<CommercialPage />);
  await screen.findByText("Propostas preparadas");
  expect(screen.getAllByText("Sem base")).toHaveLength(3);
  fireEvent.click(screen.getByRole("button",{name:"Mercado e portfólio"}));
  await screen.findByText("Nenhum anúncio neste período.");
  expect(screen.getByText(/Amostra pequena/)).toBeTruthy();
});
