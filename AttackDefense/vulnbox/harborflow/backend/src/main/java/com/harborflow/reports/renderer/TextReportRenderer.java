package com.harborflow.reports.renderer;

import com.harborflow.reports.entity.ReportExport;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class TextReportRenderer implements ReportRenderer {
    @Override
    public boolean supports(ReportExport export) {
        return true;
    }

    @Override
    public RenderedReport render(ReportExport export) {
        String content = """
                HarborFlow report
                exportId=%s
                organizationId=%s
                exportType=%s
                targetType=%s
                targetId=%s
                sourceSnapshot=%s
                generatedAt=%s
                """.formatted(export.getId(), export.getOrganizationId(), export.getExportType(), export.getTargetType(), export.getTargetId(), export.getSourceSnapshot(), Instant.now()).trim() + "\n";
        return RenderedReport.text("txt", "text/plain", content);
    }
}
