package com.iqkv.foundation.auditservice.infrastructure.config;

import java.util.UUID;
import javax.sql.DataSource;

import com.iqkv.foundation.auditservice.infrastructure.persistence.JsonbTypeHandler;
import com.iqkv.foundation.mybatis.util.UuidTypeHandler;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.type.JdbcType;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/**
 * MyBatis configuration: registers type handlers and configures mapper locations.
 *
 * <p>The {@link SqlSessionFactory} is built programmatically so that type handlers
 * ({@link UuidTypeHandler}, {@link JsonbTypeHandler}) are registered in the
 * {@link org.apache.ibatis.type.TypeHandlerRegistry} <em>before</em> mapper XML
 * files are parsed. This avoids {@code IllegalStateException: No typehandler found}
 * errors that occur when relying on {@code type-handlers-package} YAML config or
 * {@code ConfigurationCustomizer}, both of which may be applied after XML parsing.
 */
@Configuration
@MapperScan(
    basePackages = {
        "com.iqkv.foundation.auditservice.infrastructure.persistence"
    },
    annotationClass = Mapper.class
)
public class MyBatisConfig {

  @Bean
  public SqlSessionFactory sqlSessionFactory(final DataSource dataSource) throws Exception {
    final SqlSessionFactoryBean factory = new SqlSessionFactoryBean();
    factory.setDataSource(dataSource);
    factory.setMapperLocations(
        new PathMatchingResourcePatternResolver()
            .getResources("classpath:mappers/**/*.xml")
    );

    final org.apache.ibatis.session.Configuration config =
        new org.apache.ibatis.session.Configuration();
    config.setMapUnderscoreToCamelCase(true);
    config.getTypeHandlerRegistry().register(UUID.class, UuidTypeHandler.class);
    config.getTypeHandlerRegistry().register(java.util.Map.class, JdbcType.OTHER, new JsonbTypeHandler());
    factory.setConfiguration(config);

    return factory.getObject();
  }
}
