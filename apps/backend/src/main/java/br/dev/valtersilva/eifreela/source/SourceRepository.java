package br.dev.valtersilva.eifreela.source;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface SourceRepository extends JpaRepository<Source, UUID> {
    List<Source> findAllByOrderByCode();
    Optional<Source> findByCode(String code);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Source s where s.code = :code")
    Optional<Source> lockByCode(String code);
}
