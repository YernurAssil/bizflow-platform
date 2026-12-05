package kz.bizflow.common.web;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/** Регистрирует обработчик ошибок и описание OpenAPI (Swagger UI) с JWT-схемой. */
@AutoConfiguration
@Import(GlobalExceptionHandler.class)
public class WebAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public OpenAPI bizflowOpenApi(@Value("${spring.application.name:bizflow}") String name) {
        return new OpenAPI()
                .info(new Info().title("BizFlow API — " + name).version("1.0.0")
                        .description("REST API информационной системы поддержки бизнес-процессов МСП"))
                .components(new Components().addSecuritySchemes("bearer",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearer"));
    }
}
