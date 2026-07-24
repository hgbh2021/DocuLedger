package com.docledger.crypto;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.contentstream.PDFStreamEngine;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDResources;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Extracts canonical content from PDF documents using Apache PDFBox.
 *
 * EXTRACTS (hashed):
 * - Raw text content (all pages, in reading order)
 * - Embedded image bytes (sorted by hash for determinism)
 * - Page structure (page count, dimensions)
 *
 * IGNORES (not hashed — these change across OS/apps):
 * - Document Information Dictionary (Author, ModDate, Producer, CreationDate)
 * - XMP metadata (dc:creator, dc:date, xmp:CreatorTool)
 * - File-level metadata (OS timestamps, encoding headers)
 * - PDF version header
 */
public class PdfCanonicalExtractor {

    private static final Logger log = LoggerFactory.getLogger(PdfCanonicalExtractor.class);

    /**
     * Extract canonical content from PDF bytes.
     * The output is deterministic — same logical PDF always produces the same CanonicalContent
     * regardless of which application saved it or which OS metadata was added.
     */
    public CanonicalContent extract(byte[] pdfBytes) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdfBytes)) {

            // 1. Extract text content (all pages, reading order)
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true); // Ensure consistent reading order
            String rawText = stripper.getText(document);

            // Normalize text for cross-platform consistency
            byte[] normalizedText = normalizeText(rawText);

            // 2. Extract embedded images
            List<byte[]> images = extractImages(document);

            // 3. Build structure fingerprint
            String structureFingerprint = buildStructureFingerprint(document);

            log.info("PDF canonical extraction: {} pages, {} chars, {} images",
                    document.getNumberOfPages(), rawText.length(), images.size());

            return new CanonicalContent(normalizedText, images, structureFingerprint, "PDF");
        }
    }

    /**
     * Normalize text for cross-platform consistency:
     * - UTF-8 encoding
     * - Normalize line endings to \n (Windows \r\n → \n)
     * - Collapse multiple consecutive whitespace to single space
     * - Trim leading/trailing whitespace per line
     */
    private byte[] normalizeText(String rawText) {
        String normalized = rawText
                .replace("\r\n", "\n")   // Windows → Unix line endings
                .replace("\r", "\n")     // Old Mac → Unix
                .replaceAll("[ \\t]+", " ")  // Collapse horizontal whitespace
                .replaceAll("\\n\\s*\\n", "\n")  // Collapse blank lines
                .trim();

        return normalized.getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Extract all embedded images from the PDF.
     * Images are sorted by their content hash for deterministic ordering
     * (page order can vary between PDF producers).
     */
    private List<byte[]> extractImages(PDDocument document) {
        List<byte[]> images = new ArrayList<>();

        for (PDPage page : document.getPages()) {
            PDResources resources = page.getResources();
            if (resources == null) continue;

            for (COSName name : resources.getXObjectNames()) {
                try {
                    if (resources.isImageXObject(name)) {
                        PDImageXObject image = (PDImageXObject) resources.getXObject(name);
                        ByteArrayOutputStream baos = new ByteArrayOutputStream();
                        // Get raw image data (not rendered — raw bytes for consistency)
                        image.createInputStream().transferTo(baos);
                        images.add(baos.toByteArray());
                    }
                } catch (IOException e) {
                    log.warn("Failed to extract image '{}', skipping", name.getName(), e);
                }
            }
        }

        // Sort images by their SHA-256 hash for deterministic ordering
        images.sort(Comparator.comparing(HashUtil::sha256Hex));

        return images;
    }

    /**
     * Build a structural fingerprint: page count and page dimensions.
     * This detects structural tampering (adding/removing pages, resizing).
     */
    private String buildStructureFingerprint(PDDocument document) {
        StringBuilder sb = new StringBuilder();
        sb.append("pages=").append(document.getNumberOfPages()).append(";");

        for (int i = 0; i < document.getNumberOfPages(); i++) {
            PDRectangle mediaBox = document.getPage(i).getMediaBox();
            sb.append("p").append(i).append("=")
                    .append(Math.round(mediaBox.getWidth())).append("x")
                    .append(Math.round(mediaBox.getHeight())).append(";");
        }

        return sb.toString();
    }
}
