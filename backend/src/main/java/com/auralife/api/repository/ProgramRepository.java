package com.auralife.api.repository;

import com.auralife.api.entity.Program;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProgramRepository extends JpaRepository<Program, UUID> {
    List<Program> findByActiveTrueAndPublishedTrueOrderBySlugAsc();

    List<Program> findAllByOrderBySlugAsc();

    Optional<Program> findBySlugAndActiveTrueAndPublishedTrue(String slug);

    boolean existsBySlug(String slug);

    boolean existsBySlugAndIdNot(String slug, UUID id);
}
