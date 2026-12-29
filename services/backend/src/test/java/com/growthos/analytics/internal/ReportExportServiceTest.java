package com.growthos.analytics.internal;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ReportExportServiceTest {

    @Test
    void neutralizesSpreadsheetFormulaInjectionAndQuotesCommas() {
        assertThat(ReportExportService.escapeCsvCell("=CMD|' /C calc'!A0")).startsWith("'");
        assertThat(ReportExportService.escapeCsvCell("+1+2")).isEqualTo("'+1+2");
        assertThat(ReportExportService.escapeCsvCell("hello,world")).isEqualTo("\"hello,world\"");
        assertThat(ReportExportService.escapeCsvCell("safe_metric")).isEqualTo("safe_metric");
    }
}
