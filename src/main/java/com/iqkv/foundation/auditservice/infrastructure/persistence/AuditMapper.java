package com.iqkv.foundation.auditservice.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.iqkv.foundation.auditservice.audit.application.dto.AuditActionCount;
import com.iqkv.foundation.auditservice.audit.domain.AuditRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * MyBatis Mapper for audit logs.
 */
@Mapper
public interface AuditMapper {

  void insert(AuditRecord record);

  Optional<AuditRecord> findById(UUID id);

  List<AuditRecord> findAll(@Param("tenantKey") String tenantKey,
                            @Param("action") String action,
                            @Param("severity") String severity,
                            @Param("sortBy") String sortBy,
                            @Param("sortDir") String sortDir,
                            @Param("offset") long offset,
                            @Param("limit") int limit);

  long count(@Param("tenantKey") String tenantKey,
             @Param("action") String action,
             @Param("severity") String severity);

  List<AuditActionCount> countByAction(@Param("tenantKey") String tenantKey);
}
