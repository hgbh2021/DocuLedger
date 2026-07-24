package com.docledger.crypto;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.security.*;

/**
 * ECDSA P-256 digital signature for Merkle roots.
 *
 * Purpose: Non-repudiation — the signer cannot deny publishing a batch.
 * The signature is stored alongside the Merkle root and can be verified
 * OFFLINE without any blockchain or network access.
 *
 * This is distinct from Fabric's transaction signatures:
 * - Fabric signature: proves this transaction was submitted by an authorized participant (network-level)
 * - Our ECDSA signature: proves who specifically committed this batch (portable, offline-verifiable)
 */
@Component
public class MerkleRootSigner {

    private static final Logger log = LoggerFactory.getLogger(MerkleRootSigner.class);

    private final KeyPair keyPair;

    public MerkleRootSigner(KeyPair ecdsaKeyPair) {
        this.keyPair = ecdsaKeyPair;
    }

    /**
     * Sign a Merkle root hash with the ECDSA P-256 private key.
     *
     * @param merkleRootHex The Merkle root as a hex string
     * @return The signature as a hex string
     */
    public String signRoot(String merkleRootHex) {
        try {
            Signature sig = Signature.getInstance("SHA256withECDSA", "BC");
            sig.initSign(keyPair.getPrivate());
            sig.update(HashUtil.hexToBytes(merkleRootHex));
            byte[] signature = sig.sign();

            String signatureHex = HashUtil.bytesToHex(signature);
            log.info("Merkle root signed: root={}..., sig={}...",
                    merkleRootHex.substring(0, 16), signatureHex.substring(0, 16));
            return signatureHex;
        } catch (Exception e) {
            throw new RuntimeException("Failed to sign Merkle root", e);
        }
    }

    /**
     * Verify an ECDSA signature on a Merkle root.
     *
     * @param merkleRootHex The Merkle root as a hex string
     * @param signatureHex  The signature as a hex string
     * @return true if the signature is valid
     */
    public boolean verifySignature(String merkleRootHex, String signatureHex) {
        try {
            Signature sig = Signature.getInstance("SHA256withECDSA", "BC");
            sig.initVerify(keyPair.getPublic());
            sig.update(HashUtil.hexToBytes(merkleRootHex));
            boolean valid = sig.verify(HashUtil.hexToBytes(signatureHex));

            if (!valid) {
                log.warn("ECDSA signature verification FAILED for root: {}...",
                        merkleRootHex.substring(0, 16));
            }
            return valid;
        } catch (Exception e) {
            log.error("Signature verification error", e);
            return false;
        }
    }

    /**
     * Get the public key as a hex-encoded string (for audit certificates).
     * This allows external parties to verify signatures without our system.
     */
    public String getPublicKeyHex() {
        return HashUtil.bytesToHex(keyPair.getPublic().getEncoded());
    }

    /**
     * Get the public key algorithm description.
     */
    public String getAlgorithmDescription() {
        return "SHA256withECDSA (P-256 / secp256r1)";
    }
}
