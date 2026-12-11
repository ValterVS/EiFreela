# Status do projeto

**Etapa 04 · 10/12/2026.** Branch `feat/commercial-intelligence` sobre a revisão que incorpora o PR #3 em `feat/opportunity-workspace`. A `main` ainda termina na Etapa 01.

- Compatibilidade `matching-v2`, com cobertura ponderada, proporção de requisitos conhecidos, reconhecimento de novas tecnologias e critérios para rascunho automático. Resultados anteriores continuam no histórico.
- Fila persistente por snapshot para processamento local e revisão humana. Notificações persistentes, entrega opcional por Telegram, agrupamento, silêncio e lembretes.
- CRM com histórico, transições explícitas, envio manual, Kanban e tabela. Indicadores filtráveis, valores separados por moeda e recomendações com evidência na amostra de anúncios.
- Diagnóstico manual para Windows PowerShell ou PowerShell 7 no Linux. A aquisição automática de 99Freelas e Workana continua desabilitada.

## Validação

- `mvn -B -ntp verify` com PostgreSQL 17 via Testcontainers: 39 testes. Migração V3 → V4 conservou oportunidade, snapshot e pontuação histórica.
- `npm ci`, lint, checagem de tipos, 10 testes Vitest e build Next.js.
- Docker Compose em projeto isolado e Chromium para fila, notificações internas, CRM, Kanban, tabela, mercado e Telegram desabilitado.
- PowerShell 7 no Linux com respostas curl simuladas: CONNECT 403, DNS, DNS do proxy, falha de conexão, timeout e HTTP. Windows, disponibilidade real das fontes e entregas reais por Telegram não foram testados.
- OpenAI e Telegram foram exercitados com provedores simulados nos testes. Nenhuma chamada paga ou notificação externa real foi feita.

## Pendências

A homologação real da OpenAI e do Telegram depende de configuração, acesso de rede e autorização do proprietário. As alternativas de busca não têm autorização confirmada para aquisição do conteúdo dos anúncios. A Etapa 05 de auditoria, homologação e publicação fica para revisão posterior.
