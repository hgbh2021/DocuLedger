package com.docledger.service;

import com.docledger.crypto.CanonicalContent;
import com.docledger.crypto.ContentExtractorFactory;
import com.docledger.crypto.HashUtil;
import com.docledger.model.HashResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;

/**
 * Hashing Service — stateless, can run offline.
 * Takes a raw document, extracts canonical content, returns hashes.
 */
@Service
public class HashingService {

    private static final Logger log = LoggerFactory.getLogger(HashingService.class);

    private final ContentExtractorFactory extractorFactory;

    public HashingService(ContentExtractorFactory extractorFactory) {
        this.extractorFactory = extractorFactory;
    }

    /**
     * Generate hashes for a document.
     *
     * @param fileBytes  raw file bytes
     * @param fileName   original filename (for format detection)
     * @return HashResult with content hash (metadata-immune) and raw file hash
     */
    public HashResult generateHash(byte[] fileBytes, String fileName) throws IOException {
        // 1. Extract canonical content (strips metadata)
        CanonicalContent content = extractorFactory.extract(fileBytes, fileName);

        // 2. Compute content hash (metadata-immune)
        String contentHash = HashUtil.sha256Hex(content.toCanonicalBytes());

        // 3. Compute raw file hash (exact-byte)
        String rawFileHash = HashUtil.sha256Hex(fileBytes);

        log.info("Hash generated for '{}': contentHash={}..., rawFileHash={}..., format={}",
                fileName,
                contentHash.substring(0, 16),
                rawFileHash.substring(0, 16),
                content.getDetectedFormat());

        return new HashResult(
                contentHash,
                rawFileHash,
                content.getDetectedFormat(),
                content.getTextPreview(),
                content.getEmbeddedImageBytes().size()
        );
    }

    /**
     * Compare two documents by their canonical content.
     */
    public CompareResult compare(byte[] file1Bytes, String file1Name,
                                  byte[] file2Bytes, String file2Name) throws IOException {
        HashResult hash1 = generateHash(file1Bytes, file1Name);
        HashResult hash2 = generateHash(file2Bytes, file2Name);

        return new CompareResult(
                hash1.getContentHash().equals(hash2.getContentHash()),
                hash1.getRawFileHash().equals(hash2.getRawFileHash()),
                hash1,
                hash2
        );
    }

    public static class CompareResult {
        private final boolean contentMatch;
        private final boolean rawFileMatch;
        private final HashResult file1;
        private final HashResult file2;

        public CompareResult(boolean contentMatch, boolean rawFileMatch,
                             HashResult file1, HashResult file2) {
            this.contentMatch = contentMatch;
            this.rawFileMatch = rawFileMatch;
            this.file1 = file1;
            this.file2 = file2;
        }

        public boolean isContentMatch() { return contentMatch; }
        public boolean isRawFileMatch() { return rawFileMatch; }
        public HashResult getFile1() { return file1; }
        public HashResult getFile2() { return file2; }
    }
}
