package com.iqkv.foundation.auditservice.infrastructure.messaging;

import java.util.Map;

import com.iqkv.foundation.auditservice.infrastructure.config.RabbitMQConfig;
import com.iqkv.foundation.tenancy.TenantLiquibaseRunner;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Provisions the audit service schema for a newly created tenant.
 *
 * <p>Listens on {@code iqkv.audit.tenant.provisioning} for {@code tenant.created} events
 * published by the IAM service and runs Liquibase tenant migrations against the audit database.
 * Schema provisioning is independent of IAM — this service does not update tenant status or
 * publish outcome events; those are exclusively IAM's responsibility.
 */
@Component
@ConditionalOnProperty(name = "iqkv.messaging.rabbitmq.enabled", havingValue = "true")
@ConditionalOnBean(TenantLiquibaseRunner.class)
public class TenantProvisioningConsumer {

  private static final Logger log = LoggerFactory.getLogger(TenantProvisioningConsumer.class);

  private final TenantLiquibaseRunner tenantLiquibaseRunner;

  public TenantProvisioningConsumer(final TenantLiquibaseRunner tenantLiquibaseRunner) {
    this.tenantLiquibaseRunner = tenantLiquibaseRunner;
  }

  @RabbitListener(queues = RabbitMQConfig.TENANT_PROVISIONING_QUEUE)
  public void handleTenantProvisioning(final Map<String, Object> event) {
    final String tenantKey = (String) event.get("tenantKey");
    if (tenantKey == null || tenantKey.isBlank()) {
      log.warn("Received tenant provisioning event with missing tenantKey, skipping");
      return;
    }
    log.info("Received tenant provisioning event: tenantKey={}", tenantKey);

    try {
      tenantLiquibaseRunner.runMigrationsForTenant(tenantKey);
      log.info("Audit schema provisioning succeeded: tenantKey={}", tenantKey);
    } catch (final Exception e) {
      log.error("Audit schema provisioning failed: tenantKey={}", tenantKey, e);
      // Rethrow so the message is nacked and routed to the DLQ for redelivery / inspection.
      throw new RuntimeException("Audit schema provisioning failed for tenantKey=" + tenantKey, e);
    }
  }
}
