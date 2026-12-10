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
