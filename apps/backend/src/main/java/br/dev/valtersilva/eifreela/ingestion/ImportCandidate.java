package br.dev.valtersilva.eifreela.ingestion;

import br.dev.valtersilva.eifreela.opportunity.OpportunityData;

public record ImportCandidate(
    String sourceCode, ImportMethod method, String externalId, String originalUrl, OpportunityData data
) {}
