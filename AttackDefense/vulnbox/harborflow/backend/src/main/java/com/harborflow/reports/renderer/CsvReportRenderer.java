package com.harborflow.reports.renderer;

import com.harborflow.reports.entity.ReportExport;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class CsvReportRenderer implements ReportRenderer {
    @Override
    public boolean supports(ReportExport export) {
        return "CSV".equalsIgnoreCase(export.getOutputFormat())
                || export.getExportType() != null && export.getExportType().endsWith("_CSV");
    }

    @Override
    public RenderedReport render(ReportExport export) {
        String snapshot = export.getSourceSnapshot() == null ? "" : export.getSourceSnapshot().replace("\"", "\"\"");
        String content = "export_id,organization_id,export_type,target_type,target_id,source_snapshot,generated_at\n"
                + "%s,%s,%s,%s,%s,\"%s\",%s\n".formatted(export.getId(), export.getOrganizationId(), export.getExportType(), export.getTargetType(), export.getTargetId(), snapshot, Instant.now());
        return RenderedReport.text("csv", "text/csv", content);
    }
}
