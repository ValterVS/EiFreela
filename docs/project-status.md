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

## Etapa 05 · auditoria de 11/12/2026

A branch `fix/release-readiness` parte da revisão `c12bc4e946668ff77f4984806fa8b4f96607ab35` do PR #4. Essa revisão tem 11 commits próprios e está a um commit de merge da `main`. O PR de homologação direciona a revisão consolidada à `main`. Após aprovação do proprietário, a opção recomendada é um merge commit para preservar as revisões de todas as etapas. O PR #4 só precisa ser reavaliado após a consolidação.

### Evidências de regressão

- **Automatizada.** Maven `verify`: 43 testes com PostgreSQL 17/Testcontainers, migração V1–V4 e atualização de bancos anteriores. Frontend: instalação limpa, lint, TypeScript, 10 testes Vitest e build Next.js.
- **Com serviços simulados.** Os testes de OpenAI verificam extração estruturada, evidências, validação da resposta, recusa, limites de tokens, concorrência, reaproveitamento e geração de proposta. Os testes de Telegram cobrem deduplicação, retentativa, entrega incerta, pausa, revogação, janela silenciosa e resumo. A auditoria fez zero chamadas pagas e zero envios a chats externos.
- **Execução real no Linux gerenciado.** Compose com três serviços saudáveis e publicação restrita a `127.0.0.1:3000`. A janela Chromium percorreu importação assistida, deduplicação, atualização, snapshots, fila, análise local desatualizada após mudança de perfil, notificações internas, edição/aprovação/cópia de proposta, registro manual, CRM e indicadores. Três oportunidades identificadas como sintéticas alimentaram a amostra de mercado. A abertura do anúncio e o erro da lista foram exercitados com respostas de teste no navegador.
- **Recuperação.** Uma reserva expirada da fila voltou a `REVIEW` na segunda tentativa após reiniciar o backend, com a mesma contagem de alertas. O backup em formato custom foi restaurado em um projeto PostgreSQL separado. Contagens e hashes do conteúdo de 15 tabelas coincidiram, incluindo quatro migrações válidas.
- **Revisão visual.** Temas claro e escuro, desktop de 1440 px, mobile de 390 px, atalho de teclado, formulário, tabela, Kanban, estado vazio e falha de lista. As quatro combinações principais de cores medidas ficaram acima de 4,5:1 nos dois temas. O Kanban tem rolagem própria. A aprovação do proprietário continua pendente.
- **Dependências.** A consulta por versão ao GitHub Advisory Database encontrou 23 avisos na árvore anterior de 71 dependências Maven. A atualização para Spring Boot 4.0.10 trouxe Spring Framework 7.0.11, Tomcat 11.0.27, Jackson 2.21.8 e PostgreSQL JDBC 42.7.14. A consulta sobre as 92 dependências da árvore resultante não encontrou avisos. `npm audit` retornou zero vulnerabilidades no lockfile consultado. Jackson 2 fica temporariamente no módulo oficial de compatibilidade, que está depreciado. [GitHub Advisory Database](https://github.com/advisories)

| Critério | Classificação | Evidência ou pendência |
| --- | --- | --- |
| Desenvolvimento técnico | APPROVED_WITH_RESERVATIONS | Regressão local concluída. Jackson 2 usa o módulo de compatibilidade e as integrações externas precisam de homologação. |
| Uso pessoal local | BLOCKED | Falta executar no Windows do proprietário e colher sua revisão visual. |
| Prospecção automatizada | BLOCKED | 99Freelas e Workana sem método de aquisição autorizado e comprovado. Importação assistida disponível. |
| OpenAI | BLOCKED | Falta homologação no ambiente real, com conta, modelos e chamadas autorizadas sob limite de custo. |
| Telegram | BLOCKED | Falta um teste autorizado recebido no dispositivo do proprietário. |
| Publicação pública | BLOCKED | A aplicação é local e carece de autenticação apropriada para exposição. |
