package com.docledger.crypto;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Detects document format from magic bytes and dispatches to the appropriate extractor.
 * Supports PDF and DOCX. Falls back to raw text extraction for unknown formats.
 */
@Component
public class ContentExtractorFactory {

    private static final Logger log = LoggerFactory.getLogger(ContentExtractorFactory.class);

    // PDF magic bytes: %PDF
    private static final byte[] PDF_MAGIC = new byte[]{0x25, 0x50, 0x44, 0x46};
    // DOCX (ZIP) magic bytes: PK\x03\x04
    private static final byte[] ZIP_MAGIC = new byte[]{0x50, 0x4B, 0x03, 0x04};

    private final PdfCanonicalExtractor pdfExtractor = new PdfCanonicalExtractor();
    private final DocxCanonicalExtractor docxExtractor = new DocxCanonicalExtractor();

    /**
     * Detect format from file bytes and extract canonical content.
     *
     * @param fileBytes   raw file bytes
     * @param fileName    original filename (used as fallback for format detection)
     * @return canonical content with metadata stripped
     */
    public CanonicalContent extract(byte[] fileBytes, String fileName) throws IOException {
        String format = detectFormat(fileBytes, fileName);

        switch (format) {
            case "PDF":
                log.info("Detected PDF format, using PdfCanonicalExtractor");
                return pdfExtractor.extract(fileBytes);

            case "DOCX":
                log.info("Detected DOCX format, using DocxCanonicalExtractor");
                return docxExtractor.extract(fileBytes);

            case "TXT":
                log.info("Detected plain text format, using raw text extraction");
                return extractPlainText(fileBytes);

            default:
                log.warn("Unknown format '{}', falling back to raw text extraction", format);
                return extractPlainText(fileBytes);
        }
    }

    /**
     * Detect format using magic bytes first, then filename extension as fallback.
     */
    private String detectFormat(byte[] fileBytes, String fileName) {
        // Check magic bytes
        if (fileBytes.length >= 4) {
            if (startsWith(fileBytes, PDF_MAGIC)) return "PDF";
            if (startsWith(fileBytes, ZIP_MAGIC)) {
                // ZIP could be DOCX, XLSX, etc.
                if (fileName != null && fileName.toLowerCase().endsWith(".docx")) return "DOCX";
                if (fileName != null && fileName.toLowerCase().endsWith(".xlsx")) return "DOCX"; // Treat similarly
                return "DOCX"; // Default ZIP to DOCX for now
            }
        }

        // Fallback to extension
        if (fileName != null) {
            String lower = fileName.toLowerCase();
            if (lower.endsWith(".pdf")) return "PDF";
            if (lower.endsWith(".docx")) return "DOCX";
            if (lower.endsWith(".txt")) return "TXT";
        }

        return "UNKNOWN";
    }

    private boolean startsWith(byte[] data, byte[] prefix) {
        if (data.length < prefix.length) return false;
        for (int i = 0; i < prefix.length; i++) {
            if (data[i] != prefix[i]) return false;
        }
        return true;
    }

    /**
     * Fallback: treat file as plain text.
     */
    private CanonicalContent extractPlainText(byte[] fileBytes) {
        String text = new String(fileBytes, StandardCharsets.UTF_8)
                .replace("\r\n", "\n")
                .replace("\r", "\n")
                .replaceAll("[ \\t]+", " ")
                .trim();

        return new CanonicalContent(
                text.getBytes(StandardCharsets.UTF_8),
                new ArrayList<>(),
                "plaintext=true;length=" + text.length() + ";",
                "TXT"
        );
    }
}
