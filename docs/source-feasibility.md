# Viabilidade das fontes

Em 10/12/2026, uma consulta HTTPS não autenticada por URL retornou `CONNECT 403` no proxy do ambiente. O proxy encerrou a conexão antes de qualquer resposta HTTP da plataforma. As URLs abaixo foram tentadas e seu conteúdo não pôde ser consultado. As rotas de termos são candidatas cuja validade também permanece sem verificação.

| Plataforma | Página indicada | Evidências oficiais tentadas |
| --- | --- | --- |
| 99Freelas | [Projetos](https://www.99freelas.com.br/projects?categoria=web-mobile-e-software) | [Termos](https://www.99freelas.com.br/termos-de-uso), [robots.txt](https://www.99freelas.com.br/robots.txt) |
| Workana | [Projetos](https://www.workana.com/pt/jobs?category=it-programming&language=pt) | [Termos](https://www.workana.com/pt/terms), [robots.txt](https://www.workana.com/robots.txt), [central de ajuda](https://help.workana.com/hc/pt) |

**99Freelas.** O URL indicado contém um filtro de categoria. A página, o acesso anônimo efetivo, a aplicação do filtro e a paginação ficaram sem verificação. Não foi possível confirmar identificador, título, HTML ou renderização dinâmica, descrição, link, categoria, tecnologias, datas, contagens, orçamento, prazo, experiência, status, exclusividade ou dados públicos do contratante.

**Workana.** O URL indicado contém filtros de categoria e idioma. A página, o acesso anônimo efetivo, os filtros e a paginação ficaram sem verificação, assim como o formato de renderização e os campos de projeto listados acima.

| Método | 99Freelas | Workana | Cobertura, operação e limitações |
| --- | --- | --- | --- |
| API oficial | UNVERIFIED | UNVERIFIED | Existência, licença, autenticação, custo, limites e cobertura desconhecidos. Uma API explicitamente autorizada seria a opção preferencial para monitoramento recorrente. |
| Consulta direta | UNVERIFIED | UNVERIFIED | Disponibilidade pública e autorização desconhecidas. Atualidade potencialmente alta, com dependência da estabilidade do site, limites e risco de bloqueio. Nenhum seletor ou endpoint inferido. |
| RSS ou feed oficial | UNVERIFIED | UNVERIFIED | Existência, regras e cobertura desconhecidas. Um feed autorizado poderia oferecer baixo custo operacional, com possível atraso e campos limitados. |
| Descoberta por busca | UNVERIFIED | UNVERIFIED | Uma API de busca autorizada teria custo, cotas e dependência de fornecedor. Indexação incompleta ou atrasada é possível. Seu contrato não concede direitos sobre conteúdo da plataforma. |
| Importação assistida | APPROVED_WITH_RESERVATIONS | APPROVED_WITH_RESERVATIONS | Funcionalidade local com entrada do usuário e sem acesso às plataformas. Use links, fatos e notas próprias ou material cujo armazenamento você esteja autorizado a fazer. Cobertura e atualidade dependem da revisão humana. |
| Notificação oficial por e-mail | UNVERIFIED | UNVERIFIED | Disponibilidade, preferências e cobertura não verificadas. Mecanismo complementar sujeito a autenticação, entrega e consentimento. |

A classificação da importação assistida cobre o fluxo local, sem conceder direitos sobre conteúdo das plataformas. Para ambas as plataformas, acesso público efetivo, permissão de coleta automática, retenção de conteúdo de terceiros, tratamento por IA e reutilização comercial permanecem **UNVERIFIED** separadamente. Limites, políticas de automação e orientações de robots.txt também ficaram sem confirmação. Uma resposta pública ou uma diretiva do robots.txt não constitui autorização contratual.

Nenhuma prova de conceito de aquisição foi autorizada ou executada. A aquisição automática permanece desabilitada para ambas as fontes. Para reavaliar, consulte termos e documentação oficiais de cada plataforma com acesso regular e obtenha autorização explícita para o método de aquisição e o tratamento pretendido. Validação do EiFreela usa dados sintéticos.

## Etapa 04

A configuração de rede do ambiente continuou sem novos destinos autorizados para as plataformas. As sondagens anteriores de 99Freelas e Workana não foram repetidas. A investigação de descoberta de URLs acrescentou duas rotas oficiais candidatas. Em 10/12/2026, no fuso do proprietário, o proxy recusou a conexão de ambas (HTTP CONNECT 403). Capacidade atual, termos e cobertura desses serviços ficaram **UNVERIFIED**. Uma futura API de busca precisaria de autorização própria e daria cobertura parcial. A descoberta de um link não concede direitos sobre o conteúdo do anúncio. [Brave Search API](https://api-dashboard.search.brave.com/app/documentation/web-search/get-started) · [Google Programmable Search](https://developers.google.com/custom-search/v1/overview)

O [diagnóstico local](../scripts/check-sources.ps1) testa apenas a conectividade com páginas de documentação e `robots.txt` indicados. Para confirmar autorização, compare resultados com documentação oficial acessada normalmente e registre as permissões e os limites do método. A configuração de frequência fica disponível apenas quando houver uma origem autorizada com integração real. A aquisição automática permanece desabilitada.

## Auditoria final

Em 11/12/2026, o diagnóstico PowerShell executou uma consulta HEAD por destino. As seis respostas tiveram status de origem `000`, túnel `CONNECT 403` e saída curl 56. Consultas GET para as rotas candidatas de termos também foram recusadas no túnel. O ambiente selecionado é Linux gerenciado. A rede e o computador Windows do proprietário ainda precisam ser verificados. [Script de diagnóstico](../scripts/check-sources.ps1)

| Plataforma | Documentos e caminhos sondados | Conclusão |
| --- | --- | --- |
| 99Freelas | [Rota candidata de termos](https://www.99freelas.com.br/termos-de-uso), [robots.txt](https://www.99freelas.com.br/robots.txt) | Host bloqueado no proxy. Rota canônica, anúncios públicos, APIs, feeds, notificações, frequência, retenção e autorização continuam sem confirmação. |
| Workana | [Rota candidata de termos](https://www.workana.com/terms), [central de ajuda](https://help.workana.com/hc/pt), [robots.txt](https://www.workana.com/robots.txt) | Mesma limitação. O status do proxy não fornece evidência da política da Workana. |

A investigação de descoberta de links confirmou artefatos oficiais por um caminho de acesso regular:

- **Brave Search API.** A documentação do cliente oficial descreve busca web, retorno de URLs, autenticação por chave e acesso condicionado ao plano. O [painel de documentação](https://api-dashboard.search.brave.com/app/documentation/web-search/get-started) foi bloqueado no túnel. Preço, cotas, atualização do índice, direitos de armazenamento e cobertura específica das plataformas seguem sem confirmação. [Cliente oficial da Brave](https://github.com/brave/brave-search-mcp-server)
- **Google Custom Search JSON API.** O [documento de descoberta oficial](https://github.com/googleapis/google-api-go-client/blob/main/customsearch/v1/customsearch-api.json) confirma o contrato v1, parâmetros de busca e URLs nos resultados. A [página do serviço](https://developers.google.com/custom-search/v1/overview) foi bloqueada no túnel. Disponibilidade comercial para novas contas, preços, cotas, frequência de indexação, direitos e cobertura efetiva seguem sem confirmação.

A ordem recomendada permanece API/feed oficial com autorização explícita, páginas públicas com permissão específica, APIs de descoberta de links conforme plano e licença, importação assistida, e e-mail complementar. Nenhuma consulta automatizada foi feita às páginas de anúncios. A prova de conceito com anúncios reais depende de um método autorizado. **Prospecção automatizada: BLOCKED nas duas plataformas.** A importação assistida permanece disponível para conteúdo cujo tratamento o proprietário tenha autorização para realizar.
