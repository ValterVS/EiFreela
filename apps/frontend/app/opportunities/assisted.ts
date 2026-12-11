export function sourceFor(value: string) {
  try {
    const hostname = new URL(value).hostname.toLowerCase().replace(/^www\./, "");
    if (hostname === "99freelas.com.br") return "99freelas";
    if (hostname === "workana.com") return "workana";
  } catch { return ""; }
  return "manual";
}

const labels: Record<string, string> = {
  "título": "title", titulo: "title", "descrição": "description", descricao: "description",
  categoria: "category", prazo: "deadline", "id externo": "externalId", "experiência": "experienceLevel",
};

export function assisted(text: string): Record<string, string> {
  const fields: Record<string, string> = {};
  const description: string[] = [];
  const seen = new Set<string>();
  for (const line of text.replace(/\r\n?/g, "\n").split("\n")) {
    const match = /^\s*([^:]{1,24}):\s*(.*)$/.exec(line);
    const field = match && labels[match[1].trim().toLowerCase()];
    if (!field || seen.has(field)) {
      description.push(line);
      continue;
    }
    seen.add(field);
    if (field === "description") description.push(match[2]);
    else if (match[2].trim()) fields[field] = match[2].trim();
  }
  if (description.join("\n").trim()) fields.description = description.join("\n").trim();
  return fields;
}
