package com.iqkv.foundation.auditservice.infrastructure.config;

import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

/**
 * Configures RabbitMQ message serialization/deserialization using Jackson 3.x.
 *
 * <p>Registers a {@link JacksonJsonMessageConverter} backed by the application's shared
 * {@link JsonMapper} bean. Spring Boot auto-configures {@code RabbitTemplate} and
 * {@code RabbitListenerContainerFactory} to use this converter when it is present in the
 * application context, replacing the default {@code SimpleMessageConverter}.
 *
 * <p>This enables automatic JSON deserialization of incoming domain events into
 * {@code Map<String, Object>} payloads consumed by
 * {@link com.iqkv.foundation.auditservice.infrastructure.messaging.AuditEventListener}.
 */
@Configuration
@ConditionalOnProperty(name = "iqkv.messaging.rabbitmq.enabled", havingValue = "true")
class RabbitMQMessageConverterConfig {

  /**
   * Jackson 3.x message converter for RabbitMQ.
   *
   * <p>Reuses the shared {@link JsonMapper} configured in {@link JacksonJsonMapperConfig}
   * to ensure consistent JSON handling across REST APIs and messaging.
   *
   * @param jsonMapper the application's Jackson 3 JsonMapper
   * @return a message converter that serializes/deserializes messages as JSON
   */
  @Bean
  MessageConverter rabbitMessageConverter(final JsonMapper jsonMapper) {
    return new JacksonJsonMessageConverter(jsonMapper);
  }
}
