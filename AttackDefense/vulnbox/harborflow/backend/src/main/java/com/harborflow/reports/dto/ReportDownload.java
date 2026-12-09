package com.harborflow.reports.dto;

public record ReportDownload(String filename, String mediaType, byte[] content) {
}

