package com.docledger.crypto;

import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFPictureData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Extracts canonical content from DOCX documents using Apache POI.
 *
 * A DOCX file is a ZIP archive containing XML files. We extract:
 *
 * EXTRACTS (hashed):
 * - word/document.xml content (paragraphs, tables, text)
 * - word/media/* (embedded images)
 * - Style names referenced by content
 *
 * IGNORES (not hashed — these change across OS/apps):
 * - docProps/core.xml (author, modified date, revision count)
 * - docProps/app.xml (application name, version, company)
 * - [Content_Types].xml (MIME type registry — varies by app)
 * - _rels/.rels (relationship metadata)
 */
public class DocxCanonicalExtractor {

    private static final Logger log = LoggerFactory.getLogger(DocxCanonicalExtractor.class);

    /**
     * Extract canonical content from DOCX bytes.
     * Reads only the document content (word/document.xml) and embedded media,
     * ignoring all application/OS metadata in docProps/.
     */
    public CanonicalContent extract(byte[] docxBytes) throws IOException {
        try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(docxBytes))) {

            // 1. Extract text content from paragraphs and tables
            StringBuilder textBuilder = new StringBuilder();

            // Extract paragraphs
            for (XWPFParagraph paragraph : document.getParagraphs()) {
                String text = paragraph.getText();
                if (text != null && !text.trim().isEmpty()) {
                    // Include style name as part of canonical content
                    // (detects formatting-swap attacks: changing a heading to body text)
                    String style = paragraph.getStyle();
                    if (style != null) {
                        textBuilder.append("[").append(style).append("]");
                    }
                    textBuilder.append(text.trim()).append("\n");
                }
            }

            // Extract tables
            for (XWPFTable table : document.getTables()) {
                textBuilder.append("[TABLE]\n");
                for (XWPFTableRow row : table.getRows()) {
                    for (XWPFTableCell cell : row.getTableCells()) {
                        textBuilder.append(cell.getText().trim()).append("\t");
                    }
                    textBuilder.append("\n");
                }
                textBuilder.append("[/TABLE]\n");
            }

            byte[] normalizedText = normalizeText(textBuilder.toString());

            // 2. Extract embedded images
            List<byte[]> images = extractImages(document);

            // 3. Build structure fingerprint
            String structureFingerprint = buildStructureFingerprint(document);

            log.info("DOCX canonical extraction: {} paragraphs, {} tables, {} images",
                    document.getParagraphs().size(), document.getTables().size(), images.size());

            return new CanonicalContent(normalizedText, images, structureFingerprint, "DOCX");
        }
    }

    /**
     * Normalize text for cross-platform consistency.
     */
    private byte[] normalizeText(String rawText) {
        String normalized = rawText
                .replace("\r\n", "\n")
                .replace("\r", "\n")
                .replaceAll("[ \\t]+", " ")
                .replaceAll("\\n\\s*\\n", "\n")
                .trim();

        return normalized.getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Extract all embedded images (word/media/*).
     * Sorted by content hash for deterministic ordering.
     */
    private List<byte[]> extractImages(XWPFDocument document) {
        List<byte[]> images = new ArrayList<>();

        for (XWPFPictureData pictureData : document.getAllPictures()) {
            images.add(pictureData.getData());
        }

        // Sort by content hash for determinism
        images.sort(Comparator.comparing(HashUtil::sha256Hex));

        return images;
    }

    /**
     * Build structure fingerprint for the DOCX.
     */
    private String buildStructureFingerprint(XWPFDocument document) {
        return "paragraphs=" + document.getParagraphs().size() + ";" +
                "tables=" + document.getTables().size() + ";" +
                "images=" + document.getAllPictures().size() + ";";
    }
}
