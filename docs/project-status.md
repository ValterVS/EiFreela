# Status do projeto

**Etapa 01 · 10/12/2026.** Fundação local pronta para revisão na branch `feat/app-foundation`.

- PostgreSQL 17 e Flyway, catálogo de fontes, importação manual, auditoria, deduplicação concorrente, consultas e histórico.
- Interface inicial com disponibilidade do backend, formulário, lista, detalhes e retorno de erros. O histórico está disponível na API.
- Docker Compose publica somente a porta local do frontend. GitHub Actions valida os aplicativos sem etapa de publicação.

## Validação

- `mvn -B -ntp verify` com Java 21 e PostgreSQL via Testcontainers: 14 casos passaram.
- `npm ci`, `npm run lint`, `npm run typecheck`, `npm test` (4 casos) e `npm run build`: passaram.
- `docker compose config --quiet` e `docker compose up --build --wait` em projeto de teste isolado: os três serviços ficaram saudáveis. Foi preciso alimentar os caches do BuildKit com dependências baixadas pelo host, pois o Maven no contêiner não alcançou o registro da nuvem.
- Chromium headless no Compose: tela carregou em viewport móvel; formulário criou, abriu, reimportou e atualizou uma oportunidade sintética; API retornou dois snapshots. A oportunidade persistiu após reiniciar o PostgreSQL.

## Pendências

A rede da nuvem impediu a consulta às fontes oficiais das duas plataformas. A autorização para coleta e tratamento do conteúdo permanece não verificada e a aquisição automática está desabilitada. As instruções de Windows foram preparadas para Docker Desktop, com execução validada no host Linux. A aplicação ainda depende de isolamento local porque não há autenticação.

A próxima etapa cobre interface, perfil profissional e oportunidades, após revisão do proprietário.
