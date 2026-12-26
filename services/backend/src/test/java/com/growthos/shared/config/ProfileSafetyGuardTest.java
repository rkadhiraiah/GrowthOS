package com.growthos.shared.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProfileSafetyGuardTest {

    @Test
    void blocksDevAuthInProdProfile() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");
        GrowthOsProperties props = new GrowthOsProperties(
                "0.1.0", false, "mock", "whatsapp-cloud", "meta-ads", "meta-social", true,
                new GrowthOsProperties.Cors(List.of("https://app.growthos.example"))
        );
        ProfileSafetyGuard guard = new ProfileSafetyGuard(env, props);

        assertThatThrownBy(guard::validate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("dev-auth-enabled");
    }

    @Test
    void blocksMockAdaptersInProdProfile() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");
        GrowthOsProperties props = new GrowthOsProperties(
                "0.1.0", false, "mock", "mock", "meta-ads", "meta-social", false,
                new GrowthOsProperties.Cors(List.of("https://app.growthos.example"))
        );
        ProfileSafetyGuard guard = new ProfileSafetyGuard(env, props);

        assertThatThrownBy(guard::validate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Mock external adapters");
    }

    @Test
    void allowsMockAdaptersInDevProfile() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("dev");
        GrowthOsProperties props = new GrowthOsProperties(
                "0.1.0", false, "mock", "mock", "mock", "mock", true,
                new GrowthOsProperties.Cors(List.of("http://localhost:5173"))
        );
        ProfileSafetyGuard guard = new ProfileSafetyGuard(env, props);

        assertThatCode(guard::validate).doesNotThrowAnyException();
    }
}
