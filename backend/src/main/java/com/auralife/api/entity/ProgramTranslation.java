package com.auralife.api.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import java.util.List;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "program_translations")
public class ProgramTranslation {
    @EmbeddedId
    private ProgramTranslationId id;

    @MapsId("programId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "program_id", nullable = false)
    private Program program;

    @Column(nullable = false, length = 180)
    private String title;

    @Column(nullable = false, columnDefinition = "text")
    private String description;

    @Column(name = "intended_audience", columnDefinition = "text")
    private String intendedAudience;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private List<String> objectives = List.of();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "session_process", nullable = false, columnDefinition = "jsonb")
    private List<String> sessionProcess = List.of();

    protected ProgramTranslation() {
    }

    public ProgramTranslation(
        Program program,
        String locale,
        String title,
        String description,
        String intendedAudience,
        List<String> objectives,
        List<String> sessionProcess
    ) {
        this.program = program;
        this.id = new ProgramTranslationId(program.getId(), locale);
        this.title = title;
        this.description = description;
        this.intendedAudience = intendedAudience;
        this.objectives = List.copyOf(objectives);
        this.sessionProcess = List.copyOf(sessionProcess);
    }

    public Program getProgram() {
        return program;
    }

    public ProgramTranslationId getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public String getIntendedAudience() {
        return intendedAudience;
    }

    public List<String> getObjectives() {
        return objectives;
    }

    public List<String> getSessionProcess() {
        return sessionProcess;
    }
}
