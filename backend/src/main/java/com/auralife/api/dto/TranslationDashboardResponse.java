package com.auralife.api.dto;

import java.util.List;
import java.util.Map;

public record TranslationDashboardResponse(
    int totalKeys,
    int verifiedTranslations,
    int pendingTranslations,
    int rejectedTranslations,
    int missingTranslations,
    Map<String, Double> languageCoverage,
    List<String> qualityIssues,
    List<ModuleReport> modules
) {
    public record ModuleReport(
        String moduleName,
        int totalKeys,
        int verifiedKeys,
        int pendingKeys,
        int rejectedKeys,
        double coverage
    ) {
    }
}
