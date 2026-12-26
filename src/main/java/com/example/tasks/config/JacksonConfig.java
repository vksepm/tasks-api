package com.example.tasks.config;

import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;

/**
 * Request DTOs require real JSON types: {@code title} must be a string and
 * {@code completed} must be a boolean. Jackson otherwise coerces scalars.
 * Customization pattern verified in the Spring Boot 4.0 how-to:
 * https://docs.spring.io/spring-boot/4.0/how-to/spring-mvc.html#howto.spring-mvc.customize-jackson-jsonmapper
 */
@Configuration(proxyBeanMethods = false)
public class JacksonConfig {

	@Bean
	JsonMapperBuilderCustomizer strictRequestScalarCoercion() {
		return (builder) -> {
			builder.withCoercionConfig(String.class,
					(config) -> config.setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
							.setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
							.setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail));
			builder.withCoercionConfig(Boolean.class,
					(config) -> config.setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
							.setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
							.setCoercion(CoercionInputShape.String, CoercionAction.Fail));
		};
	}

}
