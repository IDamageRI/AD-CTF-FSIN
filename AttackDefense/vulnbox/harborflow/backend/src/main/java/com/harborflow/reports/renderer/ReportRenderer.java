package com.harborflow.reports.renderer;

import com.harborflow.reports.entity.ReportExport;

public interface ReportRenderer {
    boolean supports(ReportExport export);

    RenderedReport render(ReportExport export);
}
