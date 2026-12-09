package com.harborflow.reports.renderer;

import com.harborflow.reports.entity.ReportExport;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
public class PdfReportRenderer implements ReportRenderer {
    private static final PDFont FONT_REGULAR = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private static final PDFont FONT_BOLD = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
    private static final PDFont FONT_MONO = new PDType1Font(Standard14Fonts.FontName.COURIER);

    private static final Color BRAND = new Color(21, 44, 91);
    private static final Color BRAND_LIGHT = new Color(232, 238, 249);
    private static final Color BORDER = new Color(210, 218, 230);
    private static final Color TEXT = new Color(28, 38, 52);
    private static final Color MUTED = new Color(101, 115, 135);
    private static final Color SECTION_BG = new Color(246, 248, 252);

    private static final float PAGE_MARGIN = 48f;
    private static final float PAGE_TOP = 792f - PAGE_MARGIN;
    private static final float PAGE_BOTTOM = PAGE_MARGIN;
    private static final float CONTENT_WIDTH = 612f - PAGE_MARGIN * 2;
    private static final float HEADER_HEIGHT = 82f;
    private static final float SECTION_SPACING = 18f;
    private static final float LINE_HEIGHT = 14f;

    @Override
    public boolean supports(ReportExport export) {
        return "PDF".equalsIgnoreCase(export.getOutputFormat())
                || export.getExportType() != null && export.getExportType().endsWith("_PDF");
    }

    @Override
    public RenderedReport render(ReportExport export) {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Instant generatedAt = Instant.now();
            try (RenderContext context = new RenderContext(document)) {
                drawHeader(context, export, generatedAt);
                drawSummary(context, export, generatedAt);
                drawSnapshot(context, "Target", targetRows(export));
                drawSnapshot(context, "Source Snapshot", snapshotRows(export.getSourceSnapshot()));
            }

            drawFooter(document);
            document.save(out);
            return new RenderedReport("pdf", "application/pdf", out.toByteArray());
        } catch (IOException ex) {
            throw new IllegalStateException("Could not render PDF report", ex);
        }
    }

    private void drawHeader(RenderContext context, ReportExport export, Instant generatedAt) throws IOException {
        float yTop = context.cursorY;
        float boxY = yTop - HEADER_HEIGHT;

        context.stream.setNonStrokingColor(BRAND);
        context.stream.addRect(PAGE_MARGIN, boxY, CONTENT_WIDTH, HEADER_HEIGHT);
        context.stream.fill();

        writeText(context.stream, FONT_BOLD, 24, Color.WHITE, "HarborFlow Report", PAGE_MARGIN + 22, yTop - 32);
        writeText(context.stream, FONT_REGULAR, 11, new Color(220, 228, 244),
                normalize(export.getExportType()) + " export package",
                PAGE_MARGIN + 22,
                yTop - 52);
        writeText(context.stream, FONT_REGULAR, 10, new Color(220, 228, 244),
                "Generated " + formatInstant(generatedAt),
                PAGE_MARGIN + 22,
                yTop - 67);

        context.cursorY = boxY - SECTION_SPACING;
    }

    private void drawSummary(RenderContext context, ReportExport export, Instant generatedAt) throws IOException {
        drawSectionTitle(context, "Export Summary");

        List<InfoCell> cells = List.of(
                new InfoCell("Export ID", export.getId().toString()),
                new InfoCell("Organization ID", export.getOrganizationId().toString()),
                new InfoCell("Export Type", normalize(export.getExportType())),
                new InfoCell("Output Format", normalize(export.getOutputFormat())),
                new InfoCell("Target Type", normalize(export.getTargetType())),
                new InfoCell("Target ID", stringify(export.getTargetId())),
                new InfoCell("Status", normalize(export.getStatus())),
                new InfoCell("Generated At", formatInstant(generatedAt))
        );

        float columnGap = 12f;
        float columnWidth = (CONTENT_WIDTH - columnGap) / 2f;
        float leftX = PAGE_MARGIN;
        float rightX = PAGE_MARGIN + columnWidth + columnGap;

        for (int i = 0; i < cells.size(); i += 2) {
            ensureSpace(context, 70);
            float topY = context.cursorY;
            float leftHeight = drawInfoCell(context, cells.get(i), leftX, topY, columnWidth);
            float rightHeight = 0f;
            if (i + 1 < cells.size()) {
                rightHeight = drawInfoCell(context, cells.get(i + 1), rightX, topY, columnWidth);
            }
            context.cursorY = topY - Math.max(leftHeight, rightHeight) - 10f;
        }

        context.cursorY -= 4f;
    }

    private void drawSnapshot(RenderContext context, String title, Map<String, String> values) throws IOException {
        drawSectionTitle(context, title);
        if (values.isEmpty()) {
            ensureSpace(context, 40);
            drawValueBox(context, "No data available", "", FONT_REGULAR, false);
            return;
        }

        for (Map.Entry<String, String> entry : values.entrySet()) {
            ensureSpace(context, 42);
            drawValueBox(context, prettifyKey(entry.getKey()), normalize(entry.getValue()), FONT_MONO, true);
        }
    }

    private void drawSectionTitle(RenderContext context, String title) throws IOException {
        ensureSpace(context, 26);
        writeText(context.stream, FONT_BOLD, 14, TEXT, title, PAGE_MARGIN, context.cursorY);
        context.cursorY -= 10f;

        context.stream.setStrokingColor(BRAND_LIGHT);
        context.stream.setLineWidth(1f);
        context.stream.moveTo(PAGE_MARGIN, context.cursorY);
        context.stream.lineTo(PAGE_MARGIN + CONTENT_WIDTH, context.cursorY);
        context.stream.stroke();

        context.cursorY -= 14f;
    }

    private float drawInfoCell(RenderContext context, InfoCell cell, float x, float topY, float width) throws IOException {
        List<String> wrapped = wrap(cell.value(), FONT_REGULAR, 10, width - 20f);
        float height = 18f + 14f + wrapped.size() * LINE_HEIGHT + 10f;

        context.stream.setNonStrokingColor(SECTION_BG);
        context.stream.addRect(x, topY - height, width, height);
        context.stream.fill();

        context.stream.setStrokingColor(BORDER);
        context.stream.setLineWidth(1f);
        context.stream.addRect(x, topY - height, width, height);
        context.stream.stroke();

        writeText(context.stream, FONT_BOLD, 9, MUTED, cell.label(), x + 10f, topY - 14f);
        float textY = topY - 30f;
        for (String line : wrapped) {
            writeText(context.stream, FONT_REGULAR, 10, TEXT, line, x + 10f, textY);
            textY -= LINE_HEIGHT;
        }
        return height;
    }

    private void drawValueBox(RenderContext context, String label, String value, PDFont valueFont, boolean useMutedLabel) throws IOException {
        float width = CONTENT_WIDTH;
        List<String> wrapped = wrap(value, valueFont, 10, width - 20f);
        float height = 18f + Math.max(1, wrapped.size()) * LINE_HEIGHT + 12f;
        float topY = context.cursorY;

        context.stream.setNonStrokingColor(Color.WHITE);
        context.stream.addRect(PAGE_MARGIN, topY - height, width, height);
        context.stream.fill();

        context.stream.setStrokingColor(BORDER);
        context.stream.setLineWidth(1f);
        context.stream.addRect(PAGE_MARGIN, topY - height, width, height);
        context.stream.stroke();

        writeText(context.stream, FONT_BOLD, 9, useMutedLabel ? MUTED : TEXT, label, PAGE_MARGIN + 10f, topY - 14f);
        float textY = topY - 30f;
        if (wrapped.isEmpty()) {
            writeText(context.stream, valueFont, 10, TEXT, "-", PAGE_MARGIN + 10f, textY);
        } else {
            for (String line : wrapped) {
                writeText(context.stream, valueFont, 10, TEXT, line, PAGE_MARGIN + 10f, textY);
                textY -= LINE_HEIGHT;
            }
        }

        context.cursorY = topY - height - 10f;
    }

    private void drawFooter(PDDocument document) throws IOException {
        int totalPages = document.getNumberOfPages();
        for (int i = 0; i < totalPages; i++) {
            PDPage page = document.getPage(i);
            try (PDPageContentStream stream = new PDPageContentStream(document, page, PDPageContentStream.AppendMode.APPEND, true)) {
                stream.setStrokingColor(BORDER);
                stream.setLineWidth(0.8f);
                stream.moveTo(PAGE_MARGIN, PAGE_BOTTOM - 10f);
                stream.lineTo(PAGE_MARGIN + CONTENT_WIDTH, PAGE_BOTTOM - 10f);
                stream.stroke();
                writeText(stream, FONT_REGULAR, 9, MUTED,
                        "HarborFlow operational export",
                        PAGE_MARGIN,
                        PAGE_BOTTOM - 24f);
                writeText(stream, FONT_REGULAR, 9, MUTED,
                        "Page " + (i + 1) + " of " + totalPages,
                        PAGE_MARGIN + CONTENT_WIDTH - 56f,
                        PAGE_BOTTOM - 24f);
            }
        }
    }

    private void ensureSpace(RenderContext context, float requiredHeight) throws IOException {
        if (context.cursorY - requiredHeight < PAGE_BOTTOM + 24f) {
            context.newPage();
        }
    }

    private Map<String, String> targetRows(ReportExport export) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("targetType", normalize(export.getTargetType()));
        values.put("targetId", stringify(export.getTargetId()));
        values.put("downloadToken", normalize(export.getDownloadToken()));
        values.put("expiresAt", formatInstant(export.getExpiresAt()));
        values.put("completedAt", formatInstant(export.getCompletedAt()));
        values.put("filePath", normalize(export.getFilePath()));
        return values;
    }

    private Map<String, String> snapshotRows(String snapshot) {
        Map<String, String> values = new LinkedHashMap<>();
        if (snapshot == null || snapshot.isBlank()) {
            return values;
        }
        for (String chunk : snapshot.split(",")) {
            String trimmed = chunk.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            int separator = trimmed.indexOf('=');
            if (separator <= 0) {
                values.put("entry" + (values.size() + 1), trimmed);
                continue;
            }
            String key = trimmed.substring(0, separator).trim();
            String value = trimmed.substring(separator + 1).trim();
            values.put(key, value);
        }
        return values;
    }

    private List<String> wrap(String value, PDFont font, float fontSize, float maxWidth) throws IOException {
        List<String> lines = new ArrayList<>();
        String normalized = normalize(value);
        if (normalized.isBlank()) {
            return lines;
        }

        String[] words = normalized.split("\\s+");
        StringBuilder current = new StringBuilder();
        for (String word : words) {
            if (current.isEmpty()) {
                current.append(word);
                continue;
            }
            String candidate = current + " " + word;
            if (textWidth(candidate, font, fontSize) <= maxWidth) {
                current.setLength(0);
                current.append(candidate);
            } else {
                lines.add(current.toString());
                current.setLength(0);
                if (textWidth(word, font, fontSize) <= maxWidth) {
                    current.append(word);
                } else {
                    lines.addAll(splitLongToken(word, font, fontSize, maxWidth));
                }
            }
        }
        if (!current.isEmpty()) {
            lines.add(current.toString());
        }
        return lines;
    }

    private List<String> splitLongToken(String value, PDFont font, float fontSize, float maxWidth) throws IOException {
        List<String> parts = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (char ch : value.toCharArray()) {
            String candidate = current.toString() + ch;
            if (textWidth(candidate, font, fontSize) <= maxWidth || current.isEmpty()) {
                current.append(ch);
            } else {
                parts.add(current.toString());
                current.setLength(0);
                current.append(ch);
            }
        }
        if (!current.isEmpty()) {
            parts.add(current.toString());
        }
        return parts;
    }

    private float textWidth(String value, PDFont font, float fontSize) throws IOException {
        return font.getStringWidth(value) / 1000f * fontSize;
    }

    private void writeText(PDPageContentStream stream, PDFont font, float fontSize, Color color, String text, float x, float y) throws IOException {
        stream.beginText();
        stream.setNonStrokingColor(color);
        stream.setFont(font, fontSize);
        stream.newLineAtOffset(x, y);
        stream.showText(normalize(text));
        stream.endText();
    }

    private String normalize(Object value) {
        if (value == null) {
            return "";
        }
        return value.toString()
                .replace('\n', ' ')
                .replace('\r', ' ')
                .trim();
    }

    private String stringify(Object value) {
        return value == null ? "" : value.toString();
    }

    private String prettifyKey(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        String spaced = value.replaceAll("([a-z])([A-Z])", "$1 $2").replace('_', ' ');
        String[] parts = spaced.split("\\s+");
        StringBuilder result = new StringBuilder();
        for (String part : parts) {
            if (part.isBlank()) {
                continue;
            }
            if (!result.isEmpty()) {
                result.append(' ');
            }
            result.append(part.substring(0, 1).toUpperCase(Locale.ROOT));
            result.append(part.substring(1).toLowerCase(Locale.ROOT));
        }
        return result.toString();
    }

    private String formatInstant(Instant instant) {
        if (instant == null) {
            return "";
        }
        return DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss 'UTC'")
                .withZone(ZoneOffset.UTC)
                .format(instant);
    }

    private record InfoCell(String label, String value) {
    }

    private static final class RenderContext implements AutoCloseable {
        private final PDDocument document;
        private PDPage page;
        private PDPageContentStream stream;
        private float cursorY;

        private RenderContext(PDDocument document) throws IOException {
            this.document = document;
            newPage();
        }

        private void newPage() throws IOException {
            closeStream();
            page = new PDPage(PDRectangle.LETTER);
            document.addPage(page);
            stream = new PDPageContentStream(document, page);
            cursorY = PAGE_TOP;
        }

        private void closeStream() throws IOException {
            if (stream != null) {
                stream.close();
            }
        }

        @Override
        public void close() throws IOException {
            closeStream();
        }
    }
}
