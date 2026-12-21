package com.iqkv.foundation.auditservice.infrastructure.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;

import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Servlet filter that ensures a {@code correlationId} is present for every request.
 *
 * <p>If the {@code X-Correlation-ID} header is missing, a new random UUID is generated.
 * The ID is added to the SLF4J MDC and included in the {@code X-Correlation-ID}
 * response header.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdFilter extends OncePerRequestFilter {

  private static final String CORRELATION_ID_HEADER = "X-Correlation-ID";
  private static final String MDC_KEY = "correlationId";

  @Override
  protected void doFilterInternal(final HttpServletRequest request,
                                  final HttpServletResponse response,
                                  final FilterChain filterChain)
      throws ServletException, IOException {

    final String correlationId = resolveCorrelationId(request);

    try {
      MDC.put(MDC_KEY, correlationId);
      response.setHeader(CORRELATION_ID_HEADER, correlationId);
      filterChain.doFilter(request, response);
    } finally {
      MDC.remove(MDC_KEY);
    }
  }

  private String resolveCorrelationId(final HttpServletRequest request) {
    final String headerId = request.getHeader(CORRELATION_ID_HEADER);
    return (headerId != null && !headerId.isBlank())
        ? headerId
        : UUID.randomUUID().toString();
  }
}
