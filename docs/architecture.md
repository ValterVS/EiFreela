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
