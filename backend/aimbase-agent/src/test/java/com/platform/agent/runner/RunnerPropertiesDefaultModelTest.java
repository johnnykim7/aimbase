package com.platform.agent.runner;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

/** CR-213 TC-RUN-213-001: 실행기 기본 모델은 application.yml 에서 읽고 환경 값이 있으면 그 값이다(BIZ-312). */
class RunnerPropertiesDefaultModelTest {

    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(Config.class);

    @Test
    void reads_default_model_from_application_yml() {
        context.run(ctx -> assertThat(ctx.getBean(RunnerProperties.class).getDefaultModel())
                .isNotBlank()
                .isEqualTo(ctx.getEnvironment().getProperty("aimbase.runner.default-model")));
    }

    @Test
    void environment_value_wins() {
        context.withSystemProperties("aimbase.runner.default-model=claude-opus-5-5")
                .run(ctx -> assertThat(ctx.getBean(RunnerProperties.class).getDefaultModel())
                        .isEqualTo("claude-opus-5-5"));
    }

    @Configuration
    @EnableConfigurationProperties(RunnerProperties.class)
    static class Config {
    }
}
