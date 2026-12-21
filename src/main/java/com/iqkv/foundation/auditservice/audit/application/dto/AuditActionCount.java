package com.iqkv.foundation.auditservice.audit.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * DTO for audit action counts.
 */
@Schema(description = "Count of audit records for a specific action")
public record AuditActionCount(
    @Schema(description = "The audit action type", example = "login")
    String action,
    @Schema(description = "Number of occurrences", example = "42")
    long count
) {}
