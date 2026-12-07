package com.auralife.api.dto;

import java.util.UUID;

public record ContactMessageResponse(UUID id, String status, String message) {
}
