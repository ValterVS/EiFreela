# EiFreela

Central pessoal de oportunidades freelancer de Valter da Silva. Organize projetos importados, registre seu perfil e portfólio e revise o histórico de cada oportunidade. O fluxo funciona com conteúdo fornecido pelo usuário. A aquisição automática da 99Freelas e da Workana está desabilitada.

## Executar localmente

Use Docker Engine com Compose v2 no Linux, ou Docker Desktop com contêineres Linux no Windows. A primeira construção baixa imagens e dependências.

1. Copie `.env.example` para `.env` com `cp .env.example .env` no Linux ou `Copy-Item .env.example .env` no PowerShell.
2. Preencha `DB_PASSWORD` com uma senha local.
3. Execute `docker compose up --build --wait`.
4. No navegador, acesse `http://127.0.0.1:3000`. Para outra porta local, ajuste `WEB_PORT`.

O Compose publica apenas a interface em loopback. O backend atende em `8080` e o PostgreSQL em `5432` na rede interna do Compose. A interface encaminha as requisições para o backend, mantendo a mesma origem no navegador. O volume `pgdata` conserva os dados entre reinicializações. Use `docker compose ps` e `docker compose logs backend frontend postgres` para diagnóstico, e `docker compose down` para parar os serviços.

Em **Oportunidades → Importar oportunidade**, cole um link e o texto do anúncio, prepare a revisão e confirme os campos. Para testar com dados sintéticos, use `https://example.invalid/projeto`, um título e uma descrição. A tabela permite pesquisar, filtrar, favoritar e arquivar. **Perfil profissional** inclui dados iniciais editáveis, competências e acesso ao portfólio. O controle **Tema** guarda a preferência no navegador.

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
| `GET /api/v1/overview` | Contagens, distribuição por fonte e importações recentes |
| `GET /api/v1/opportunities` | Lista paginada e filtrável. Por padrão exibe as ativas por última observação |
| `PATCH /api/v1/opportunities/{id}/organization` | Atualiza `favorite` e/ou `archived` |
| `PUT /api/v1/opportunities/{id}` | Edita dados manuais por ID. Envie `expectedUpdate` com o `updatedAt` atual e `data` no formato da importação |
| `GET\|PUT /api/v1/profile` | Consulta ou atualiza o perfil e suas competências. Para gravar, envie `revision` e `data` |
| `GET\|POST /api/v1/profile/projects` | Lista ou cadastra projetos |
| `PUT\|DELETE /api/v1/profile/projects/{id}` | Edita com `revision` e `data` ou remove com `revision` na query |
| `GET /api/v1/opportunities/{id}` | Detalhes |
| `GET /api/v1/opportunities/{id}/snapshots` | Histórico ordenado pelas observações mais recentes |

Campos opcionais da importação: `externalId`, `category`, `publishedAt` (ISO 8601 com fuso), `status` (`OPEN`, `CLOSED`, `UNKNOWN`), `budgetMin`, `budgetMax`, `currency` (ISO 4217), `deadline`, `proposalCount` e `experienceLevel`. Valores ausentes preservam dados conhecidos. As fontes aceitas são `99freelas`, `workana` e `manual`.

Listas retornam `items`, `page`, `size`, `totalElements` e `totalPages`. Use `page` a partir de zero e `size` de 1 a 100, com padrão de 20. Erros da API usam Problem Details. Conflito entre link e identificador resulta em `409`.

A listagem aceita `q`, `source`, `category`, `status`, `minBudget`, `maxBudget`, `currency`, `favorite`, `archived` e `order` (`OBSERVED`, `PUBLISHED`, `UPDATED`). Intervalos de orçamento são comparados por sobreposição com os valores conhecidos. Selecione a moeda para comparar valores dentro dela. A edição explícita pode limpar campos opcionais e preserva a data da última observação. Uma revisão desatualizada recebe `409`.

A visão geral e os filtros usam dados do PostgreSQL. O portfólio oferece sugestões editáveis, com status, evidências e funcionalidades a confirmar. A Etapa 03 acrescenta análise local, extração opcional com IA e propostas para revisão humana.

## Análise e propostas

Abra uma oportunidade e selecione **Analisar localmente**. A pontuação usa os fatores verificáveis do perfil, do anúncio e do portfólio. A cobertura informa a soma dos pesos avaliáveis. Em **Configurações → IA e estilo comercial**, ajuste os pesos (total de 100%), o idioma, o tom, as preferências, os exemplos aprovados e os critérios de rascunho automático. A tabela de oportunidades aceita ordenação por compatibilidade e filtros mínimos de compatibilidade e cobertura. Análises desatualizadas ficam fora desses filtros.

Crie um rascunho pela oportunidade e revise-o em **Propostas**. A edição cria nova versão, e a aprovação é interna. Copiar e abrir o anúncio são ações manuais.

### OpenAI opcional

- Defina `OPENAI_API_KEY`, `OPENAI_EXTRACTION_MODEL` e `OPENAI_ANALYSIS_MODEL` no ambiente do backend ou no `.env` ignorado pelo Git. Escolha modelos disponíveis na sua conta com suporte a Responses e Structured Outputs. O modelo de análise e propostas estrutura os rascunhos. Os cálculos de compatibilidade e valores são locais.
- `EIFREELA_AI_TIMEOUT_SECONDS` tem padrão de 25 s. Os padrões de `EIFREELA_AI_OPERATION_TOKENS`, `EIFREELA_AI_DAILY_TOKENS` e `EIFREELA_AI_MONTHLY_TOKENS` são 24.000, 100.000 e 500.000. `EIFREELA_AI_MAX_OUTPUT_TOKENS` tem padrão de 2.400. Informe os preços USD por milhão para entrada e saída, por modelo, nas quatro variáveis `OPENAI_EXTRACTION_*_USD_PER_MILLION` e `OPENAI_ANALYSIS_*_USD_PER_MILLION`, se conhecidos.
- Em ambiente com acesso a `api.openai.com`, reinicie o Compose, confirme os modelos em **IA e estilo comercial** e use uma oportunidade sintética que você possa compartilhar. Revise o trecho, autorize a chamada e confira fatos e evidências. Gere um rascunho e confira o registro local de consumo. Essa verificação real pode gerar cobrança.
- Sem chave ou modelo, o cálculo local, ajustes comerciais e rascunhos manuais continuam disponíveis. O rascunho automático começa desabilitado e exige autorização adicional na análise elegível.

Envie somente conteúdo cujo tratamento por terceiros esteja autorizado. Revise o trecho para remover nomes e identificadores pessoais. O servidor remove padrões de contato e credenciais detectáveis. Exemplos só entram no contexto após autorização e seleção por idioma e relevância. A API recebe `store: false`. Consulte a política de retenção aplicável à sua conta. As operações locais guardam associações, uso e respostas estruturadas validadas. A chave fica exclusivamente no backend.

[Responses API](https://platform.openai.com/docs/api-reference/responses/create) · [Structured Outputs](https://platform.openai.com/docs/guides/structured-outputs)

## Operações comerciais

- **Candidaturas** acompanha uma oportunidade no Kanban ou na tabela. Abra o registro para alterar estado, anotar valores oferecidos, negociados e contratados, vincular uma versão, definir próximo passo e agendar lembretes. **Proposta enviada** exige confirmação de envio manual na plataforma.
- **Inteligência comercial** filtra por período e fonte. As taxas dividem respostas e contratações pelos envios registrados. O recorte usa a primeira observação, no fuso configurado. As conversões consideram eventos registrados até o fim do período. Valores contratados e ticket médio são separados por moeda. O painel usa a compatibilidade atual para contar oportunidades compatíveis.
- **Mercado e portfólio** usa até os 5.000 anúncios deduplicados mais recentes do recorte, sem contar snapshots como anúncios. Exibe faixas por moeda, ausência de dados, tecnologias, categorias e referências aos anúncios que sustentam as sugestões. Exibe evolução mensal com pelo menos 10 registros e dois meses observados. Uma sugestão de cobertura descreve requisitos da amostra, sujeita a confirmação do nível.

### Notificações e fila

Cada snapshot novo entra na fila local. A fila avalia compatibilidade e direciona casos que precisam de revisão para **Notificações → Processamento**. Abra a oportunidade para revisar os dados e autorizar a extração ou o rascunho conforme as regras da Etapa 03. As autorizações são vinculadas ao trecho de cada anúncio. As configurações de notificação aplicam filtros por fonte e categoria, com limites de nota, cobertura dos fatores e requisitos conhecidos para alertas de relevância.

Para usar Telegram, abra o chat privado com seu bot e obtenha o ID numérico do chat pelo fluxo oficial. Configure `EIFREELA_TELEGRAM_ENABLED=true`, `TELEGRAM_BOT_TOKEN` e `TELEGRAM_CHAT_ID` no backend, reinicie o Compose e autorize o canal em **Configurações → Notificações e Telegram**. O padrão é entrega imediata, fuso `America/Sao_Paulo` e silêncio das 22h às 8h. A opção de resumo diário agrupa os alertas no horário escolhido. Para encaminhar o resumo de uma proposta aprovada, habilite resumos e autorize cada texto revisado no editor. O bot opera somente em saída e envia links originais validados quando disponíveis. [Telegram Bot API](https://core.telegram.org/bots/api#sendmessage)

A entrega registra estado e tentativas. Rejeições explícitas recuperáveis podem ser tentadas até três vezes. Resultados incertos ficam no histórico para evitar duplicação. As notificações internas funcionam com o canal desligado. O Compose continua acessível apenas localmente.

### Diagnóstico das fontes

No Windows, execute na raiz do repositório:

```powershell
powershell.exe -NoProfile -File .\scripts\check-sources.ps1 -OutputPath .\source-diagnostics.json
```

No Linux com PowerShell 7, use `pwsh -NoProfile -File ./scripts/check-sources.ps1 -OutputPath ./source-diagnostics.json`. O script registra uma consulta HEAD por destino de documentação ou `robots.txt`, sem redirecionamentos, autenticação ou acesso a anúncios. `DNS` e `PROXY_DNS` indicam onde a resolução falhou. `PROXY_REJECTED` registra a resposta do túnel CONNECT. `CONNECTIVITY`, `TIMEOUT` e as categorias TLS ajudam a localizar falhas de rede. `HTTP` registra uma resposta do destino, incluindo 3xx ou 405. Examine manualmente a documentação oficial para confirmar API, feeds, regras e licença. [Estado das fontes](docs/source-feasibility.md)

## Operação diária e recuperação

No Windows, abra o Docker Desktop com contêineres Linux. Na raiz do repositório, use `Copy-Item .env.example .env` na primeira execução e preencha `DB_PASSWORD`. Os comandos abaixo também se aplicam ao Linux com Compose v2.

| Ação | Comando |
| --- | --- |
| Iniciar ou atualizar na revisão aprovada | `docker compose up -d --build --wait` |
| Ver serviços e saúde | `docker compose ps`, depois `curl.exe http://127.0.0.1:3000/actuator/health` no Windows |
| Ver os últimos logs | `docker compose logs --tail 100 postgres backend frontend` |
| Reiniciar um serviço com a configuração atual | `docker compose restart backend`, depois `docker compose up -d --wait` |
| Aplicar alterações do `.env` | `docker compose up -d --wait` |
| Encerrar os serviços e preservar o banco | `docker compose down` |

A fila e os lembretes dependem de o computador e os serviços permanecerem ativos. Se o acesso falhar, confira a saúde do PostgreSQL e do backend em `docker compose ps` e nos logs. Faça um backup antes de trocar a revisão ou investigar uma migração. Guarde o `.env` separadamente em local privado.

### Backup PostgreSQL

O dump carrega os dados pessoais e as propostas. Guarde-o em uma pasta privada, fora do repositório. Os exemplos usam os padrões `eifreela` para usuário e banco. Se o seu `.env` define `DB_USER` ou `DB_NAME`, substitua os respectivos argumentos. O formato binário via `docker compose cp` funciona sem redirecionar bytes no terminal.

```powershell
$BackupPath = Join-Path $env:USERPROFILE ("eifreela-{0}.dump" -f (Get-Date -Format yyyyMMdd-HHmmss))
docker compose exec -T postgres pg_dump --format=custom --no-owner --no-privileges -U eifreela -d eifreela -f /tmp/eifreela-backup.dump
docker compose cp postgres:/tmp/eifreela-backup.dump "$BackupPath"
docker compose exec -T postgres rm /tmp/eifreela-backup.dump
```

Para restaurar, use um **nome de projeto novo**, com volume PostgreSQL vazio. Na variável `$BackupPath`, indique o arquivo que deseja recuperar. Após cada comando, confira a saída antes de prosseguir.

```powershell
docker compose -p eifreela-restauro up -d --wait postgres
docker compose -p eifreela-restauro cp "$BackupPath" postgres:/tmp/eifreela-backup.dump
docker compose -p eifreela-restauro exec -T postgres pg_restore --exit-on-error --single-transaction --no-owner --no-privileges -U eifreela -d eifreela /tmp/eifreela-backup.dump
docker compose -p eifreela-restauro exec -T postgres psql -U eifreela -d eifreela -c "select version, success from flyway_schema_history order by installed_rank"
docker compose -p eifreela-restauro exec -T postgres rm /tmp/eifreela-backup.dump
docker compose -p eifreela-restauro down
```

Compare os totais de oportunidades, snapshots, propostas e candidaturas com a origem antes de promover a recuperação. Mantenha o volume isolado até terminar a inspeção. O backup preserva a configuração armazenada no banco. Se for iniciar a interface de um banco recuperado, use outra porta de loopback e mantenha as integrações externas pausadas durante a conferência.

### Homologação das integrações

A assinatura do ChatGPT e a cobrança da OpenAI API são separadas. Para homologar a API no ambiente real, configure a chave e os dois modelos apenas no `.env` local. Confirme preços, cotas e um teto de custo antes de autorizar uma extração e uma geração de proposta com um anúncio sintético. Confira evidências, tokens, valor estimado e reaproveitamento antes de repetir chamadas.

No Telegram, crie o bot pelo BotFather, se necessário, e inicie um chat privado com ele. Configure o token e o ID numérico do chat no `.env`, com o canal pausado até revisar o destinatário. Para homologar, autorize um único alerta de teste identificado e confirme o recebimento no dispositivo. Configure a janela silenciosa e o resumo conforme o fuso selecionado. Ausência temporária de credenciais ou a chave de habilitação do backend pausam a fila. Desautorizar o canal na interface cancela alertas que ainda não foram despachados.
