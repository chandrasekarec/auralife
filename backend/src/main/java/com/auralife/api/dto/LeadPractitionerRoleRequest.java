package com.auralife.api.dto;

import jakarta.validation.constraints.NotNull;

public record LeadPractitionerRoleRequest(@NotNull Boolean enabled) { }
