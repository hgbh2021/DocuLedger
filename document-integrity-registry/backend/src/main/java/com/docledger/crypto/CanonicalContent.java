package com.docledger.crypto;

import java.util.List;

/**
 * Represents the canonical content extracted from a document.
 * Only the meaningful content (text, images, structure) — no volatile metadata.
 * This makes the hash immune to OS/SharePoint/email metadata changes.
 */
public class CanonicalContent {

    private final byte[] normalizedTextBytes;
    private final List<byte[]> embeddedImageBytes;
    private final String structureFingerprint;
    private final String detectedFormat;

    public CanonicalContent(byte[] normalizedTextBytes, List<byte[]> embeddedImageBytes,
                            String structureFingerprint, String detectedFormat) {
        this.normalizedTextBytes = normalizedTextBytes;
        this.embeddedImageBytes = embeddedImageBytes;
        this.structureFingerprint = structureFingerprint;
        this.detectedFormat = detectedFormat;
    }

    /**
     * Produces a deterministic byte representation for hashing.
     * Order: text → sorted images → structure fingerprint
     *
     * This is the canonical representation that survives metadata changes.
     */
    public byte[] toCanonicalBytes() {
        // Calculate total size
        int totalSize = normalizedTextBytes.length;
        for (byte[] img : embeddedImageBytes) {
            totalSize += img.length;
        }
        byte[] structureBytes = structureFingerprint.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        totalSize += structureBytes.length;

        // Assemble deterministically
        byte[] result = new byte[totalSize];
        int offset = 0;

        // 1. Text content
        System.arraycopy(normalizedTextBytes, 0, result, offset, normalizedTextBytes.length);
        offset += normalizedTextBytes.length;

        // 2. Embedded images (already sorted by position hash during extraction)
        for (byte[] img : embeddedImageBytes) {
            System.arraycopy(img, 0, result, offset, img.length);
            offset += img.length;
        }

        // 3. Structure fingerprint
        System.arraycopy(structureBytes, 0, result, offset, structureBytes.length);

        return result;
    }

    public byte[] getNormalizedTextBytes() {
        return normalizedTextBytes;
    }

    public List<byte[]> getEmbeddedImageBytes() {
        return embeddedImageBytes;
    }

    public String getStructureFingerprint() {
        return structureFingerprint;
    }

    public String getDetectedFormat() {
        return detectedFormat;
    }

    public String getTextPreview() {
        String text = new String(normalizedTextBytes, java.nio.charset.StandardCharsets.UTF_8);
        if (text.length() > 200) {
            return text.substring(0, 200) + "...";
        }
        return text;
    }
}
