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
