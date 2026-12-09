package com.harborflow.reports.renderer;

import java.nio.charset.StandardCharsets;

public record RenderedReport(String extension, String mediaType, byte[] content) {
    public static RenderedReport text(String extension, String mediaType, String content) {
        return new RenderedReport(extension, mediaType, content.getBytes(StandardCharsets.UTF_8));
    }
}
