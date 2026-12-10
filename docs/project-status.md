# Status do projeto

**Etapa 03 · 10/12/2026.** Branch `feat/ai-intelligence` sobre a implementação validada do PR #2.

- Compatibilidade local `matching-v1`, fatores explicáveis, cobertura, impedimentos, filtros e desatualização por revisão.
- Extração opcional e evidenciada com Responses e Structured Outputs, análise comercial e condições manuais.
- Estilo em português ou inglês, exemplos aprovados, rascunhos manuais ou gerados, histórico, aprovação interna e cópia.
- Reserva de tokens por operação, dia e mês, cache, registros de uso e estimativas de custo com taxas configuradas.

## Validação

- `mvn -B -ntp verify` com PostgreSQL 17 via Testcontainers: 30 testes. V3 aplicada sobre V2 com dados existentes.
- `npm ci`, lint, TypeScript, 8 testes Vitest e build Next.js.
- `docker compose config --quiet` e `docker compose up --build --wait` em projeto isolado.
- Chromium com Compose sem chave: análise local, rascunho manual e aprovação. Em uma segunda instância de teste, o Chromium exercitou extração, geração automática autorizada, aprovação, cópia, edição, regeneração, histórico e registro de uso com provedor simulado e PostgreSQL. Nenhuma chamada paga foi feita.

## Pendências

A homologação real da OpenAI depende da autorização do proprietário, da configuração dos modelos e de acesso a `api.openai.com`. A aquisição automática da 99Freelas e da Workana segue desabilitada. A investigação das fontes continua pendente em ambiente com acesso regular. A instalação permanece local.

A Etapa 04 cobre notificações e inteligência comercial após revisão.
