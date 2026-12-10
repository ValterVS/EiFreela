package br.dev.valtersilva.eifreela.ingestion;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface ImportRecordRepository extends JpaRepository<ImportRecord, UUID> {}
