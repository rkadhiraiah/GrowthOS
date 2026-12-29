package com.growthos.analytics.internal;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DashboardLayoutValidatorTest {

    private final DashboardLayoutValidator validator = new DashboardLayoutValidator();

    @Test
    void validatesApprovedTypesMetricsSpansAndConfigs() {
        assertThat(validator.validateWidgetType("kpi_card")).isEqualTo("KPI_CARD");
        assertThat(validator.validateMetricKey("ads.roas")).isEqualTo("ads.roas");
        assertThat(validator.validateColSpan(6)).isEqualTo(6);
        assertThat(validator.validateRowSpan(2)).isEqualTo(2);
        assertThat(validator.validateConfig(Map.of("subtitle", "Last 30d", "compact", true)))
                .containsEntry("subtitle", "Last 30d");
    }

    @Test
    void rejectsUnsafeWidgetTypesMetricsSpansAndArbitraryScriptOrSqlConfig() {
        assertThatThrownBy(() -> validator.validateWidgetType("CUSTOM_HTML"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> validator.validateMetricKey("raw.sql"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> validator.validateColSpan(13))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> validator.validateConfig(Map.of("sql", "SELECT * FROM users")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> validator.validateConfig(Map.of("script", "alert(1)")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
