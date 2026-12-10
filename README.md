# EiFreela

Central pessoal de oportunidades freelancer de Valter da Silva. A primeira versão importa anúncios manualmente, deduplica por origem, consulta projetos e registra mudanças relevantes. A aquisição automática da 99Freelas e da Workana está desabilitada. O formulário funciona sem serviços de IA, e-mail ou mensageria.

## Executar localmente

Use Docker Engine com Compose v2 no Linux, ou Docker Desktop com contêineres Linux no Windows. A primeira construção baixa imagens e dependências.

1. Copie `.env.example` para `.env` com `cp .env.example .env` no Linux ou `Copy-Item .env.example .env` no PowerShell.
2. Preencha `DB_PASSWORD` com uma senha local.
3. Execute `docker compose up --build --wait`.
4. No navegador, acesse `http://127.0.0.1:3000`. Para outra porta local, ajuste `WEB_PORT`.

O Compose publica apenas a interface em loopback. O backend atende em `8080` e o PostgreSQL em `5432` na rede interna do Compose. A interface encaminha as requisições para o backend, mantendo a mesma origem no navegador. O volume `pgdata` conserva os dados entre reinicializações. Use `docker compose ps` e `docker compose logs backend frontend postgres` para diagnóstico, e `docker compose down` para parar os serviços.

Selecione **Outra origem**, forneça um link como `https://example.invalid/projeto`, um título e uma descrição sintéticos e importe. Abra o projeto na lista. Reimporte a mesma entrada para confirmar a deduplicação ou altere a descrição para registrar uma nova observação.

**Uso local.** A aplicação ainda não possui autenticação. Mantenha o vínculo de loopback e evite exposição via túnel ou proxy público. Informe apenas material que possa armazenar.

## Desenvolvimento e testes

| Diretório | Stack | Comandos |
| --- | --- | --- |
| `apps/backend` | Java 21, Spring Boot, Maven, JPA, Actuator, PostgreSQL e Flyway | `mvn -B -ntp verify` com Docker ativo para iniciar PostgreSQL 17 via Testcontainers |
| `apps/frontend` | Node 24, Next.js, React, TypeScript estrito e Tailwind CSS | `npm ci`, `npm run lint`, `npm run typecheck`, `npm test`, `npm run build` |
| `docs` | Registro de decisões e evidências | [Arquitetura](docs/architecture.md), [Viabilidade](docs/source-feasibility.md), [Status](docs/project-status.md) |
| `.github/workflows` | GitHub Actions | CI de backend e frontend |

Para rodar fora do Compose, use um PostgreSQL de desenvolvimento próprio, configure `DB_URL`, `DB_USER` e `DB_PASSWORD` no processo e rode `mvn spring-boot:run` em `apps/backend`. O backend escuta em `127.0.0.1:8080` por padrão. Em `apps/frontend`, rode `npm ci` e `npm run dev`. A variável `BACKEND_ORIGIN` permite trocar o destino do proxy na inicialização do servidor de desenvolvimento ou na compilação do frontend.

## API local

| Método e caminho | Resultado |
| --- | --- |
| `GET /actuator/health` | Disponibilidade do backend |
| `GET /api/v1/sources` | Origens cadastradas e estado operacional |
| `POST /api/v1/opportunities/import` | JSON com `sourceCode`, `originalUrl`, `title` e `description`. Retorna `201` para `CREATED`, ou `200` para `UPDATED` e `DUPLICATE` |
| `GET /api/v1/opportunities` | Lista ordenada pela última observação |
| `GET /api/v1/opportunities/{id}` | Detalhes |
| `GET /api/v1/opportunities/{id}/snapshots` | Histórico ordenado pelas observações mais recentes |

Campos opcionais da importação: `externalId`, `category`, `publishedAt` (ISO 8601 com fuso), `status` (`OPEN`, `CLOSED`, `UNKNOWN`), `budgetMin`, `budgetMax`, `currency` (ISO 4217), `deadline`, `proposalCount` e `experienceLevel`. Valores ausentes preservam dados conhecidos. As fontes aceitas são `99freelas`, `workana` e `manual`.

Listas retornam `items`, `page`, `size`, `totalElements` e `totalPages`. Use `page` a partir de zero e `size` de 1 a 100, com padrão de 20. Erros da API usam Problem Details. Conflito entre link e identificador resulta em `409`.

A interface cobre importação, listagem e detalhes. O histórico é consultável pela API. Captura automática, perfil, IA, propostas e notificações ficam fora desta entrega.
