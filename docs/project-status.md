# Status do projeto

**Etapa 02 · 10/12/2026.** Branch `feat/opportunity-workspace`, baseada na fundação validada do PR #1.

- Visão geral com dados do PostgreSQL, tema claro/escuro persistente e navegação responsiva.
- Perfil, competências e portfólio editáveis. Valores, níveis e informações de projetos ficam a confirmar pelo proprietário.
- Pesquisa, filtros, favoritos, arquivo, detalhes, edição e snapshots de oportunidades. A importação assistida interpreta dados explícitos colados pelo usuário.
- Configurações exibem permissões e estado das fontes, com aquisição automática desabilitada.

## Validação

- `mvn -B -ntp verify` com PostgreSQL via Testcontainers: 20 testes passaram. O caso de migração aplicou V2 sobre V1 com dados sintéticos e verificou a retenção de oportunidades, snapshots e auditoria.
- `npm ci`, lint, TypeScript, 5 testes Vitest e build Next.js passaram.
- `docker compose config --quiet` e `docker compose up --build --wait` validados em projeto isolado. O build na nuvem usou caches do BuildKit alimentados pelo host.
- Chromium headless exercitou a interface sobre a API e o banco, com dados sintéticos, nas dimensões desktop e mobile.

## Pendências

As permissões da 99Freelas e da Workana seguem sem verificação. A rede atual mantém a política restrita da Etapa 01 e não apresentou um novo canal autorizado. Perfil inicial e sugestões devem ser revisados pelo proprietário. A aplicação permanece local, com autenticação pendente para uma eventual exposição. A execução foi validada no Linux.

A próxima etapa cobre compatibilidade e propostas, após revisão da Etapa 02.
