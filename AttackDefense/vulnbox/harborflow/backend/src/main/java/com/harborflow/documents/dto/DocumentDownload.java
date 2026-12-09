package com.harborflow.documents.dto;

public record DocumentDownload(
        String filename,
        String mediaType,
        byte[] content
) {
}
