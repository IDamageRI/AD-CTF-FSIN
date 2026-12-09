package com.harborflow.reports.renderer;

import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;

@Component
public class ReportRendererRegistry {
    private final List<ReportRenderer> renderers;

    public ReportRendererRegistry(List<ReportRenderer> renderers) {
        this.renderers = renderers.stream()
                .sorted(Comparator.comparing(renderer -> renderer instanceof TextReportRenderer))
                .toList();
    }

    public RenderedReport render(com.harborflow.reports.entity.ReportExport export) {
        return renderers.stream()
                .filter(renderer -> renderer.supports(export))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No report renderer for " + export.getExportType()))
                .render(export);
    }
}
