package com.auralife.api.repository;

import com.auralife.api.entity.ProgramTranslation;
import com.auralife.api.entity.ProgramTranslationId;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface ProgramTranslationRepository extends JpaRepository<ProgramTranslation, ProgramTranslationId> {
    List<ProgramTranslation> findByIdLocale(String locale);

    List<ProgramTranslation> findByIdProgramId(UUID programId);

    java.util.Optional<ProgramTranslation> findByIdProgramIdAndIdLocale(UUID programId, String locale);

    @Modifying
    @Transactional
    @Query("delete from ProgramTranslation translation where translation.id.programId = :programId")
    void deleteByProgramId(@Param("programId") UUID programId);
}
