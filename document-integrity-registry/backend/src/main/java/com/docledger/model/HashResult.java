package com.docledger.model;

/**
 * DTO returned by the Hashing Service.
 */
public class HashResult {
    private String contentHash;       // SHA-256 of canonical content (metadata-immune)
    private String rawFileHash;       // SHA-256 of original file (exact-byte)
    private String detectedFormat;    // PDF, DOCX, TXT
    private String textPreview;       // First 200 chars of extracted text
    private int imageCount;           // Number of embedded images extracted

    public HashResult() {}

    public HashResult(String contentHash, String rawFileHash, String detectedFormat,
                      String textPreview, int imageCount) {
        this.contentHash = contentHash;
        this.rawFileHash = rawFileHash;
        this.detectedFormat = detectedFormat;
        this.textPreview = textPreview;
        this.imageCount = imageCount;
    }

    public String getContentHash() { return contentHash; }
    public void setContentHash(String contentHash) { this.contentHash = contentHash; }

    public String getRawFileHash() { return rawFileHash; }
    public void setRawFileHash(String rawFileHash) { this.rawFileHash = rawFileHash; }

    public String getDetectedFormat() { return detectedFormat; }
    public void setDetectedFormat(String detectedFormat) { this.detectedFormat = detectedFormat; }

    public String getTextPreview() { return textPreview; }
    public void setTextPreview(String textPreview) { this.textPreview = textPreview; }

    public int getImageCount() { return imageCount; }
    public void setImageCount(int imageCount) { this.imageCount = imageCount; }
}
