package com.auralife.api.dto;

import java.util.Map;

public record PublicSiteContentResponse(String contentKey, String locale, Map<String, Object> content) {
}
