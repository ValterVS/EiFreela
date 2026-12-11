# Arquitetura

O backend é um monólito modular com Spring Boot e PostgreSQL. A aplicação web Next.js usa a API na mesma origem por meio de rotas de proxy explícitas. O Compose publica somente o frontend no loopback. A API não oferece CORS para origens externas. A autenticação fica pendente antes de qualquer exposição pública.

| Módulo | Responsabilidade |
| --- | --- |
| `source` | Catálogo e política de fontes. O cadastro das plataformas permite identificar uma importação manual sem habilitar aquisição. |
| `opportunity` | Oportunidades, consultas paginadas e snapshots. |
| `ingestion` | Adaptação da entrada manual, normalização, resolução de identidade, gravação transacional e auditoria. |
| `shared` | Formato de páginas e respostas de erro. |

O Flyway cria `sources`, `opportunities`, `opportunity_snapshots` e `import_records`. UUIDs identificam os registros. A oportunidade guarda dados atuais em colunas tipadas. O snapshot guarda uma cópia JSONB do estado relevante na primeira observação e quando esse estado muda. A publicação informada está separada da observação UTC pelo EiFreela. Orçamentos usam `numeric(14,2)` e `BigDecimal`. Campos desconhecidos ficam nulos.

A entrada manual fornece o conteúdo e é validada antes de virar um `ImportCandidate`. A ingestão aceita esse contrato sem depender de HTML e consulta a política de fonte antes de processar o candidato. Uma aquisição futura precisa verificar a autorização **antes** de realizar qualquer acesso. Esta versão não possui cliente de aquisição, agendador ou endpoint de coleta automática. Os links são dados, sem requisição efetuada pelo backend.

O fluxo abre uma transação e bloqueia a linha da fonte para serializar importações da mesma origem. Procura primeiro o identificador externo, depois o URL normalizado. Restrições únicas por fonte protegem ambas as chaves. Chaves conflitantes retornam erro. A forma normalizada usa esquema e host em minúsculas, remove a porta padrão e parâmetros comuns de rastreamento, e mantém parâmetros funcionais e fragmentos de rota. O URL é obrigatório, de modo que não há deduplicação aproximada por conteúdo. Uma alteração de URL fica associada à mesma oportunidade quando o identificador externo confere. URLs antigas não são mantidas como chaves adicionais.

Dados opcionais ausentes preservam valores anteriores. Se uma moeda conhecida mudar, reenvie os valores já conhecidos para evitar misturar orçamentos de moedas diferentes. Repetições atualizam a última observação sem gerar uma cópia redundante. Sucessos e duplicidades são auditados na transação da gravação. Falhas de processamento de uma origem conhecida são auditadas após rollback, com código sanitizado. Requisições inválidas rejeitadas antes da ingestão e origens desconhecidas não geram registros.

O frontend renderiza descrições como texto. Links aceitos são HTTP(S), sem credenciais e, em fontes cadastradas, vinculados ao domínio especificado. A entrada JSON e os campos têm limites de tamanho. O banco não publica porta no Compose.

## Espaço pessoal

A migração `V2` adiciona favoritos e arquivamento às oportunidades existentes. Separa a organização pessoal do estado importado, preservando snapshots e datas de observação. A edição explícita valida identidade e revisão temporal, usa o mesmo bloqueio de origem da ingestão e registra uma nova versão apenas quando há mudança de conteúdo. O dashboard agrega dados no banco. Contagens de abertas e favoritas consideram oportunidades ativas. O total e a distribuição incluem arquivadas.

O perfil é único neste ambiente pessoal. O PostgreSQL armazena o agregado validado de dados, idiomas, preferências e competências em JSONB. O portfólio usa registros individuais com UUID, revisão e datas, com funcionalidades planejadas e implementadas em campos distintos. As gravações de perfil e projetos usam versão otimista. A migração inicializa a identidade conhecida e as competências sugeridas sem atribuir níveis, disponibilidade ou valores. As sugestões de projetos são rascunhos selecionáveis na interface.

A interface usa rotas próprias para visão geral, oportunidades, perfil, portfólio e fontes. DM Sans é servida localmente e a preferência de tema fica no navegador. A importação assistida interpreta rótulos explícitos no texto e sugere a origem pelo domínio, sem buscar o URL nem preencher valores desconhecidos. O proxy Next.js verifica o host local e a origem do navegador. O backend também rejeita hosts e origens externos e requisições do navegador marcadas como cross-site. A rede interna do Compose permite o encaminhamento para o serviço `backend`.

## Inteligência e propostas

A V3 adiciona configurações, análises por snapshot, registro de consumo, exemplos e propostas com versões imutáveis. A análise preserva a revisão do perfil, portfólio e critérios. A visão `latest_matching` sinaliza divergências e filtra pontuações desatualizadas. Identidades de cache incluem snapshot, trecho, configuração do modelo e protocolo. Alterar pesos recalcula a análise localmente e pode reaproveitar a extração equivalente.

O `matching-v1` usa pesos iniciais 30/25/20/10/10/5. Cada fator avaliável contribui com peso × nota. A soma ponderada é dividida pela soma dos pesos avaliados, e essa soma também é a cobertura. Níveis ausentes ficam desconhecidos. Requisitos explícitos verificáveis geram impedimentos quando os dados do perfil comprovam incompatibilidade. Requisitos livres ficam pendentes. O portfólio só pontua projetos com status informado, implementação e evidência, excluindo planejados. Atratividade comercial e contagem de propostas são informações separadas. Esforço e custos exibem faixa e origem estimada. Valores sugeridos vêm de horas × taxa e respeitam o mínimo do perfil.

O backend usa o contrato HTTP oficial de Responses com Structured Outputs, endpoint fixo, saída tipada, instruções separadas, sem ferramentas e `store: false`. Fatos exigem que a evidência esteja no texto autorizado e que o fato esteja literalmente na evidência. A IA escolhe tópicos e ações da proposta dentro do esquema. A aplicação monta o texto no idioma escolhido, adiciona referências já registradas e inclui oferta, prazo ou links sob as respectivas confirmações. O arquivamento preserva a revisão. Uma edição após aprovação volta a rascunho.

O banco registra uma reserva de tokens antes da chamada. Um bloqueio transacional serializa a reserva e a chave única impede chamadas equivalentes simultâneas. Os limites UTC usam contagem observada ou reserva quando desconhecida. Chamadas executam sob demanda com timeout e sem retentativa paga automática. Uma operação interrompida expira e fica registrada, permitindo nova tentativa explícita. A aprovação e a cópia ocorrem dentro do fluxo local.

## Operações comerciais

A V4 registra fila por snapshot, eventos de candidatura e notificações no PostgreSQL. A ingestão e o enfileiramento compartilham a transação do snapshot. Trabalhadores Spring reivindicam tarefas com bloqueio e prazo de retomada. A análise automática é local. A extração externa continua exigindo autorização por conteúdo. Análises autorizadas voltam à fila para avaliação de relevância com os dados mais recentes.

O `matching-v2` conserva a média sobre fatores avaliáveis e calcula uma segunda medida. **Requisitos conhecidos** representa itens verificáveis sobre tecnologias identificadas e requisitos obrigatórios reconhecidos. A geração automática exige os pisos de nota, cobertura e requisitos conhecidos, além de resolver impedimentos e pendências. O histórico mantém o algoritmo original, e a V4 sinaliza as análises anteriores como desatualizadas.

Candidatura é um registro comercial por oportunidade, independente do favorito e do estado da proposta. Cada gravação verifica a revisão e preserva um evento. Envio e contratação são transições comerciais explícitas. O funil usa oportunidades observadas no período, classificadas pelos eventos registrados até o fim desse período. Agregações em moedas diferentes permanecem separadas.

O Telegram usa somente a Bot API de saída para o chat configurado. Eventos e mensagens usam chaves de deduplicação e reservas de entrega. O canal começa desabilitado e exige inscrição local. Sem confirmação do provedor, a entrega fica incerta e não é reenviada automaticamente. Relatórios de mercado usam menções reconhecidas no texto, agregadas de forma determinística, com evidência por oportunidade. Ausência de cadastro ou nível no perfil gera uma sugestão de confirmação.

## Controles revisados na homologação

A API usa Spring Boot 4.0.10 com Java 21 e o módulo de compatibilidade Jackson 2 do Spring Boot. O frontend e o backend mantêm o contrato JSON existente. O módulo é transitório e está depreciado na linha 4. Os testes cobrem persistência JSONB, Problem Details e migrações até a V4. [Compatibilidade Jackson no Spring Boot](https://docs.spring.io/spring-boot/reference/features/json.html)

As preferências de notificação são lidas com bloqueio compartilhado durante a reserva e o despacho. A entrega confere a autorização, o modo, a janela silenciosa e a validade da reserva imediatamente antes de chamar o Telegram. O transporte temporariamente desconfigurado pausa as entradas pendentes. Uma revogação explícita cancela alertas pendentes, novas tentativas e reservas ainda abertas. Resumos agrupam entradas da mesma janela dentro do limite de texto da Bot API. Links locais e links com parâmetros de credenciais reconhecíveis ficam fora das mensagens. [Telegram Bot API](https://core.telegram.org/bots/api#sendmessage)

Controles locais verificados incluem porta de loopback, ausência de publicação direta do banco e do backend, rejeição de origem externa, validação dos URLs e renderização de texto importado sem HTML. O servidor mantém os destinos OpenAI e Telegram fixos. Instruções da IA são separadas da entrada, a resposta está sujeita ao esquema e os fatos exigem evidência textual. Os registros de falha usam códigos operacionais. A autorização para uso externo é específica de cada conteúdo, e o armazenamento local inclui snapshots e histórico. A retenção local depende da gestão do volume e das cópias de segurança pelo proprietário.
