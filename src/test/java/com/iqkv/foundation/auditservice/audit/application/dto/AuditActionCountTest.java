package com.iqkv.foundation.auditservice.audit.application.dto;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class AuditActionCountTest {

  @Test
  void shouldCreateAuditActionCountWithValues() {
    final AuditActionCount count = new AuditActionCount("login", 42);

    assertEquals("login", count.action());
    assertEquals(42, count.count());
  }

  @Test
  void shouldTestEquality() {
    final AuditActionCount count1 = new AuditActionCount("login", 42);
    final AuditActionCount count2 = new AuditActionCount("login", 42);
    final AuditActionCount count3 = new AuditActionCount("logout", 10);

    assertEquals(count1, count2);
    assertNotEquals(count1, count3);
  }

  @Test
  void shouldTestHashCode() {
    final AuditActionCount count1 = new AuditActionCount("login", 42);
    final AuditActionCount count2 = new AuditActionCount("login", 42);

    assertEquals(count1.hashCode(), count2.hashCode());
  }
}
