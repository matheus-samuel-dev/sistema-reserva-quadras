package com.playspace.api.report;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reports")
@PreAuthorize("hasRole('ADMIN')")
public class ReportController {
    private final AnalyticsService analytics;

    public ReportController(AnalyticsService analytics) {
        this.analytics = analytics;
    }

    @GetMapping
    Map<String, Object> summary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end
    ) {
        return analytics.report(start, end);
    }

    @GetMapping("/export/pdf")
    ResponseEntity<byte[]> exportPdf(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end
    ) {
        var report = analytics.report(start, end);
        var lines = new ArrayList<String>();
        lines.add("PlaySpace - Relatório operacional");
        lines.add("Período: " + report.get("periodo"));
        lines.add("Receita aprovada: R$ " + report.get("receitaTotal"));
        lines.add("Reservas: " + report.get("reservasTotal"));
        lines.add("Ocupação geral: " + report.get("ocupacaoGeral") + "%");
        lines.add("Cancelamentos: " + report.get("cancelamentos"));
        lines.add("Reservas por modalidade");
        reservationCounts(report).forEach((name, count) -> lines.add(name + ": " + count + " reserva(s)"));

        var streamBuilder = new StringBuilder("BT\n/F1 18 Tf\n72 740 Td\n");
        for (int index = 0; index < lines.size(); index++) {
            if (index > 0) {
                streamBuilder.append("/F1 12 Tf\n0 -22 Td\n");
            }
            streamBuilder.append('(').append(escapePdfText(lines.get(index))).append(") Tj\n");
        }
        streamBuilder.append("ET");
        var stream = streamBuilder.toString();
        var content = """
                %%PDF-1.4
                1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj
                2 0 obj << /Type /Pages /Kids [3 0 R] /Count 1 >> endobj
                3 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Resources << /Font << /F1 5 0 R >> >> /Contents 4 0 R >> endobj
                4 0 obj << /Length %d >> stream
                %s
                endstream endobj
                5 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >> endobj
                trailer << /Root 1 0 R >>
                %%%%EOF
                """.formatted(stream.getBytes(StandardCharsets.ISO_8859_1).length, stream);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=playspace-relatorio.pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(content.getBytes(StandardCharsets.ISO_8859_1));
    }

    @GetMapping("/export/csv")
    ResponseEntity<byte[]> exportCsv(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end
    ) {
        var report = analytics.report(start, end);
        var csv = new StringBuilder("Indicador;Valor\n")
                .append("Período;").append(csvValue(report.get("periodo"))).append('\n')
                .append("Receita aprovada;").append(report.get("receitaTotal")).append('\n')
                .append("Reservas;").append(report.get("reservasTotal")).append('\n')
                .append("Ocupação geral;").append(report.get("ocupacaoGeral")).append("%\n")
                .append("Cancelamentos;").append(report.get("cancelamentos")).append("\n\n")
                .append("Modalidade;Reservas\n");
        reservationCounts(report).forEach((name, count) ->
                csv.append(csvValue(name)).append(';').append(count).append('\n'));
        var content = ("\uFEFF" + csv).getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=playspace-relatorio.csv")
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(content);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Long> reservationCounts(Map<String, Object> report) {
        return (Map<String, Long>) report.get("reservasPorModalidade");
    }

    private String escapePdfText(String value) {
        var encodable = new String(value.getBytes(StandardCharsets.ISO_8859_1), StandardCharsets.ISO_8859_1);
        return encodable.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)");
    }

    String csvValue(Object value) {
        var normalized = String.valueOf(value).replace("\"", "\"\"");
        var candidate = normalized.stripLeading();
        if (!candidate.isEmpty() && "=+-@".indexOf(candidate.charAt(0)) >= 0) {
            normalized = "'" + normalized;
        }
        return '"' + normalized + '"';
    }
}
