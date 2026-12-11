"use client";

import Link from "next/link";
import { useState } from "react";
import { api, message } from "../api";
import type { Application } from "../commercial-model";

export function TrackOpportunity({ id }: { id: string }) {
  const [application, setApplication] = useState<Application | null>(null);
  const [error, setError] = useState("");
  const [working, setWorking] = useState(false);
  async function track() {
    setWorking(true);
    setError("");
    try { setApplication(await api<Application>(`/api/v1/commercial/applications/opportunity/${id}`, { method: "POST" })); }
    catch (cause) { setError(message(cause)); }
    finally { setWorking(false); }
  }
  return <div className="row">
    {application ? <Link href={`/applications/${application.id}`} className="btn">Abrir candidatura</Link>
      : <button className="btn" disabled={working} onClick={track}>{working ? "Buscando candidatura…" : "Acompanhar candidatura"}</button>}
    {error && <p className="error" role="alert">{error}</p>}
  </div>;
}
