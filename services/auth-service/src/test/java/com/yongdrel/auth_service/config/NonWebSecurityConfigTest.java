package com.yongdrel.authservice.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

import static org.assertj.core.api.Assertions.assertThat;

class NonWebSecurityConfigTest {
    @Test
    void keepsPasswordEncoderAvailableWithoutCreatingServletSecurityChain() {
        new ApplicationContextRunner()
                .withUserConfiguration(SecurityConfig.class)
                .run(context -> {
                    assertThat(context).hasSingleBean(PasswordEncoder.class);
                    assertThat(context).doesNotHaveBean(SecurityFilterChain.class);
                });
    }
}
