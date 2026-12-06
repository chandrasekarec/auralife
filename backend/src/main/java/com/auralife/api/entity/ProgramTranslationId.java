package com.auralife.api.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

@Embeddable
public class ProgramTranslationId implements Serializable {
    @Column(name = "program_id")
    private UUID programId;

    @Column(length = 16)
    private String locale;

    protected ProgramTranslationId() {
    }

    public ProgramTranslationId(UUID programId, String locale) {
        this.programId = programId;
        this.locale = locale;
    }

    public UUID getProgramId() {
        return programId;
    }

    public String getLocale() {
        return locale;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ProgramTranslationId that)) {
            return false;
        }
        return Objects.equals(programId, that.programId) && Objects.equals(locale, that.locale);
    }

    @Override
    public int hashCode() {
        return Objects.hash(programId, locale);
    }
}
