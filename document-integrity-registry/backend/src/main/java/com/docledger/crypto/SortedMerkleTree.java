package com.docledger.crypto;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Sorted Merkle Tree implementation for batching document hashes.
 *
 * Key properties:
 * - SORTED: Leaves are sorted by documentId before tree construction.
 *   This makes the tree DETERMINISTIC — any party with the same set of
 *   documents will compute the same root, regardless of insertion order.
 *
 * - FULL BINDING: Each leaf binds the document hash to its full context
 *   (who, when, what type, which document). Changing any field produces
 *   a different leaf → different root → tamper detected.
 *
 * - EFFICIENT PROOFS: A Merkle proof for one document is O(log N) hashes.
 *   For a batch of 1000 docs, only ~10 hashes are needed to verify one.
 */
public class SortedMerkleTree {

    private static final Logger log = LoggerFactory.getLogger(SortedMerkleTree.class);

    /**
     * Input for a single document to be added to the Merkle tree.
     */
    public static class LeafInput {
        private final String contentHash;
        private final String documentId;
        private final long timestamp;
        private final String documentType;
        private final String submitterId;

        public LeafInput(String contentHash, String documentId, long timestamp,
                         String documentType, String submitterId) {
            this.contentHash = contentHash;
            this.documentId = documentId;
            this.timestamp = timestamp;
            this.documentType = documentType;
            this.submitterId = submitterId;
        }

        public String getContentHash() { return contentHash; }
        public String getDocumentId() { return documentId; }
        public long getTimestamp() { return timestamp; }
        public String getDocumentType() { return documentType; }
        public String getSubmitterId() { return submitterId; }
    }

    /**
     * A single element in a Merkle proof: a sibling hash and its position.
     */
    public static class ProofElement {
        private final String hash;
        private final Position position;

        public enum Position { LEFT, RIGHT }

        public ProofElement(String hash, Position position) {
            this.hash = hash;
            this.position = position;
        }

        public String getHash() { return hash; }
        public Position getPosition() { return position; }
    }

    /**
     * Complete Merkle proof for a single document.
     */
    public static class MerkleProofData {
        private final String leafHash;
        private final int leafIndex;
        private final List<ProofElement> elements;

        public MerkleProofData(String leafHash, int leafIndex, List<ProofElement> elements) {
            this.leafHash = leafHash;
            this.leafIndex = leafIndex;
            this.elements = elements;
        }

        public String getLeafHash() { return leafHash; }
        public int getLeafIndex() { return leafIndex; }
        public List<ProofElement> getElements() { return elements; }
    }

    /**
     * Result of building a Merkle tree.
     */
    public static class TreeResult {
        private final String merkleRoot;
        private final List<String> leafHashes;
        private final List<List<String>> treeLevels; // For proof generation
        private final Map<String, MerkleProofData> proofs; // contentHash → proof

        public TreeResult(String merkleRoot, List<String> leafHashes,
                          List<List<String>> treeLevels, Map<String, MerkleProofData> proofs) {
            this.merkleRoot = merkleRoot;
            this.leafHashes = leafHashes;
            this.treeLevels = treeLevels;
            this.proofs = proofs;
        }

        public String getMerkleRoot() { return merkleRoot; }
        public List<String> getLeafHashes() { return leafHashes; }
        public List<List<String>> getTreeLevels() { return treeLevels; }
        public Map<String, MerkleProofData> getProofs() { return proofs; }
    }

    /**
     * Compute a Merkle leaf from a document's full context.
     *
     * leaf = SHA-256(contentHash || documentId || timestamp || documentType || submitterId)
     *
     * Binding all these fields means changing ANY of them produces a different leaf.
     */
    public static String computeLeaf(LeafInput input) {
        byte[] contentHashBytes = input.getContentHash().getBytes(StandardCharsets.UTF_8);
        byte[] documentIdBytes = input.getDocumentId().getBytes(StandardCharsets.UTF_8);
        byte[] timestampBytes = ByteBuffer.allocate(8).putLong(input.getTimestamp()).array();
        byte[] docTypeBytes = input.getDocumentType().getBytes(StandardCharsets.UTF_8);
        byte[] submitterBytes = input.getSubmitterId().getBytes(StandardCharsets.UTF_8);

        // Concatenate all fields
        byte[] combined = HashUtil.concat(contentHashBytes, documentIdBytes);
        combined = HashUtil.concat(combined, timestampBytes);
        combined = HashUtil.concat(combined, docTypeBytes);
        combined = HashUtil.concat(combined, submitterBytes);

        return HashUtil.sha256Hex(combined);
    }

    /**
     * Build a sorted Merkle tree from a list of leaf inputs.
     *
     * Steps:
     * 1. Sort by documentId (lexicographic) for determinism
     * 2. Compute leaf hash for each document
     * 3. Build binary tree bottom-up
     * 4. Generate proofs for each leaf
     *
     * @param inputs List of documents to include in the batch
     * @return TreeResult containing the root, all leaf hashes, and proofs
     */
    public static TreeResult buildTree(List<LeafInput> inputs) {
        if (inputs == null || inputs.isEmpty()) {
            throw new IllegalArgumentException("Cannot build Merkle tree from empty inputs");
        }

        // 1. Sort by documentId for determinism
        List<LeafInput> sorted = inputs.stream()
                .sorted(Comparator.comparing(LeafInput::getDocumentId))
                .collect(Collectors.toList());

        // 2. Compute leaf hashes
        List<String> leafHashes = sorted.stream()
                .map(SortedMerkleTree::computeLeaf)
                .collect(Collectors.toList());

        // Special case: single leaf
        if (leafHashes.size() == 1) {
            Map<String, MerkleProofData> proofs = new HashMap<>();
            proofs.put(sorted.get(0).getContentHash(),
                    new MerkleProofData(leafHashes.get(0), 0, new ArrayList<>()));
            return new TreeResult(leafHashes.get(0), leafHashes,
                    List.of(leafHashes), proofs);
        }

        // 3. Build tree bottom-up
        List<List<String>> levels = new ArrayList<>();
        levels.add(new ArrayList<>(leafHashes));

        List<String> currentLevel = new ArrayList<>(leafHashes);

        while (currentLevel.size() > 1) {
            List<String> nextLevel = new ArrayList<>();

            for (int i = 0; i < currentLevel.size(); i += 2) {
                String left = currentLevel.get(i);
                String right;

                if (i + 1 < currentLevel.size()) {
                    right = currentLevel.get(i + 1);
                } else {
                    // Odd number: duplicate the last node
                    right = left;
                }

                // Internal node = SHA-256(left || right)
                String parent = HashUtil.sha256Hex(
                        HashUtil.concat(HashUtil.hexToBytes(left), HashUtil.hexToBytes(right))
                );
                nextLevel.add(parent);
            }

            levels.add(nextLevel);
            currentLevel = nextLevel;
        }

        String merkleRoot = currentLevel.get(0);

        // 4. Generate proofs for each leaf
        Map<String, MerkleProofData> proofs = new HashMap<>();
        for (int i = 0; i < sorted.size(); i++) {
            MerkleProofData proof = generateProof(levels, i);
            proofs.put(sorted.get(i).getContentHash(), proof);
        }

        log.info("Merkle tree built: {} leaves, {} levels, root={}",
                leafHashes.size(), levels.size(), merkleRoot.substring(0, 16) + "...");

        return new TreeResult(merkleRoot, leafHashes, levels, proofs);
    }

    /**
     * Generate a Merkle proof for the leaf at the given index.
     * The proof is the list of sibling hashes along the path from leaf to root.
     */
    private static MerkleProofData generateProof(List<List<String>> levels, int leafIndex) {
        List<ProofElement> elements = new ArrayList<>();
        int index = leafIndex;
        String leafHash = levels.get(0).get(leafIndex);

        for (int level = 0; level < levels.size() - 1; level++) {
            List<String> currentLevel = levels.get(level);
            int siblingIndex;
            ProofElement.Position position;

            if (index % 2 == 0) {
                // Current node is left child, sibling is right
                siblingIndex = index + 1;
                position = ProofElement.Position.RIGHT;
                if (siblingIndex >= currentLevel.size()) {
                    // Odd number of nodes: sibling is self (duplicated)
                    siblingIndex = index;
                }
            } else {
                // Current node is right child, sibling is left
                siblingIndex = index - 1;
                position = ProofElement.Position.LEFT;
            }

            elements.add(new ProofElement(currentLevel.get(siblingIndex), position));
            index = index / 2; // Move to parent index
        }

        return new MerkleProofData(leafHash, leafIndex, elements);
    }

    /**
     * Verify a Merkle proof against a known root.
     *
     * This can be done COMPLETELY OFFLINE — no blockchain or network access needed.
     * Given a leaf hash, proof elements, and expected root, verifies membership.
     *
     * @param leafHash     The hash of the leaf to verify
     * @param proofElements The sibling hashes along the path
     * @param expectedRoot The expected Merkle root (from on-chain)
     * @return true if the proof is valid
     */
    public static boolean verifyProof(String leafHash, List<ProofElement> proofElements, String expectedRoot) {
        byte[] current = HashUtil.hexToBytes(leafHash);

        for (ProofElement element : proofElements) {
            byte[] sibling = HashUtil.hexToBytes(element.getHash());

            if (element.getPosition() == ProofElement.Position.LEFT) {
                // Sibling is on the left
                current = HashUtil.sha256(HashUtil.concat(sibling, current));
            } else {
                // Sibling is on the right
                current = HashUtil.sha256(HashUtil.concat(current, sibling));
            }
        }

        String computedRoot = HashUtil.bytesToHex(current);
        boolean valid = computedRoot.equals(expectedRoot);

        if (!valid) {
            log.warn("Merkle proof verification FAILED: computed={}, expected={}",
                    computedRoot.substring(0, 16) + "...", expectedRoot.substring(0, 16) + "...");
        }

        return valid;
    }
}
