package com.playspace.api.report;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ReportControllerCsvTest {
    private final ReportController controller = new ReportController(null);

    @Test
    void preventsSpreadsheetFormulaInjectionAndEscapesQuotes() {
        assertThat(controller.csvValue("=HYPERLINK(\"https://example.test\")"))
                .isEqualTo("\"'=HYPERLINK(\"\"https://example.test\"\")\"");
        assertThat(controller.csvValue("  +1+1"))
                .isEqualTo("\"'  +1+1\"");
        assertThat(controller.csvValue("Beach \"Premium\""))
                .isEqualTo("\"Beach \"\"Premium\"\"\"");
    }
}
