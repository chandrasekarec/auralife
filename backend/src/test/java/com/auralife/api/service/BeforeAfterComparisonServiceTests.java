package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BeforeAfterComparisonServiceTests {
    @Test
    void calculatesImprovementUsingMetricDirection() {
        List<Map<String, Object>> results =
            BeforeAfterComparisonService.compareMetrics(
                List.of(metric("symptom", 8, 0, 10, "LOWER_IS_BETTER"),
                    metric("comfort", 4, 0, 10, "HIGHER_IS_BETTER")),
                List.of(metric("symptom", 4, 0, 10, "LOWER_IS_BETTER"),
                    metric("comfort", 7, 0, 10, "HIGHER_IS_BETTER")));

        assertEquals(-4.0, results.get(0).get("difference"));
        assertEquals(50.0, results.get(0).get("improvementPercent"));
        assertEquals("IMPROVEMENT", results.get(0).get("status"));
        assertEquals(3.0, results.get(1).get("difference"));
        assertEquals(75.0, results.get(1).get("improvementPercent"));
        assertEquals("IMPROVEMENT", results.get(1).get("status"));
    }

    @Test
    void preservesDifferenceButOmitsPercentForZeroBaseline() {
        List<Map<String, Object>> results =
            BeforeAfterComparisonService.compareMetrics(
                List.of(metric("comfort", 0, 0, 10, "HIGHER_IS_BETTER")),
                List.of(metric("comfort", 3, 0, 10, "HIGHER_IS_BETTER")));

        assertEquals(3.0, results.get(0).get("difference"));
        assertNull(results.get(0).get("improvementPercent"));
        assertEquals("IMPROVEMENT", results.get(0).get("status"));
    }

    @Test
    void marksMissingOrIncompatibleScoresAsInsufficientData() {
        List<Map<String, Object>> results =
            BeforeAfterComparisonService.compareMetrics(
                List.of(metric("symptom", 8, 0, 10, "LOWER_IS_BETTER"),
                    metric("comfort", 4, 0, 10, "HIGHER_IS_BETTER")),
                List.of(metric("symptom", 4, 1, 10, "LOWER_IS_BETTER")));

        assertEquals("INSUFFICIENT_DATA", results.get(0).get("status"));
        assertNull(results.get(0).get("difference"));
        assertNull(results.get(0).get("improvementPercent"));
        assertEquals("INSUFFICIENT_DATA", results.get(1).get("status"));
    }

    private static Map<String, Object> metric(String key, double value,
        double minimum, double maximum, String direction) {
        return Map.of("metricKey", key, "label", key,
            "value", value, "direction", direction,
            "scale", Map.of("min", minimum, "max", maximum));
    }
}
