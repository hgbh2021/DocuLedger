package com.docledger.config;

import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import jakarta.annotation.PostConstruct;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.security.*;
import java.security.spec.ECGenParameterSpec;

/**
 * Initializes BouncyCastle security provider and manages the ECDSA P-256 key pair
 * used for signing Merkle roots. The key pair is persisted in a Java KeyStore file
 * so it survives application restarts.
 */
@Configuration
public class CryptoConfig {

    private static final Logger log = LoggerFactory.getLogger(CryptoConfig.class);

    @Value("${docledger.crypto.keystore-path}")
    private String keystorePath;

    @Value("${docledger.crypto.keystore-password}")
    private String keystorePassword;

    @Value("${docledger.crypto.key-alias}")
    private String keyAlias;

    @PostConstruct
    public void init() {
        // Register BouncyCastle as a security provider
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(new BouncyCastleProvider());
            log.info("BouncyCastle security provider registered");
        }
    }

    @Bean
    public KeyPair ecdsaKeyPair() throws Exception {
        File keystoreFile = new File(keystorePath);

        if (keystoreFile.exists()) {
            // Load existing key pair
            log.info("Loading ECDSA key pair from keystore: {}", keystorePath);
            return loadKeyPairFromKeystore(keystoreFile);
        } else {
            // Generate new key pair and save
            log.info("Generating new ECDSA P-256 key pair");
            KeyPair keyPair = generateKeyPair();
            saveKeyPairToKeystore(keyPair, keystoreFile);
            return keyPair;
        }
    }

    private KeyPair generateKeyPair() throws Exception {
        KeyPairGenerator keyGen = KeyPairGenerator.getInstance("EC", "BC");
        keyGen.initialize(new ECGenParameterSpec("secp256r1"), new SecureRandom());
        KeyPair keyPair = keyGen.generateKeyPair();
        log.info("ECDSA P-256 key pair generated successfully");
        return keyPair;
    }

    private void saveKeyPairToKeystore(KeyPair keyPair, File keystoreFile) throws Exception {
        // Create parent directories if they don't exist
        keystoreFile.getParentFile().mkdirs();

        KeyStore keyStore = KeyStore.getInstance("PKCS12");
        keyStore.load(null, keystorePassword.toCharArray());

        // Create a self-signed certificate to wrap the key pair
        // (KeyStore requires a certificate chain for private key entries)
        java.security.cert.Certificate cert = generateSelfSignedCert(keyPair);

        keyStore.setKeyEntry(keyAlias,
                keyPair.getPrivate(),
                keystorePassword.toCharArray(),
                new java.security.cert.Certificate[]{cert});

        try (FileOutputStream fos = new FileOutputStream(keystoreFile)) {
            keyStore.store(fos, keystorePassword.toCharArray());
        }
        log.info("ECDSA key pair saved to keystore: {}", keystorePath);
    }

    private KeyPair loadKeyPairFromKeystore(File keystoreFile) throws Exception {
        KeyStore keyStore = KeyStore.getInstance("PKCS12");
        try (FileInputStream fis = new FileInputStream(keystoreFile)) {
            keyStore.load(fis, keystorePassword.toCharArray());
        }

        PrivateKey privateKey = (PrivateKey) keyStore.getKey(keyAlias, keystorePassword.toCharArray());
        java.security.cert.Certificate cert = keyStore.getCertificate(keyAlias);
        PublicKey publicKey = cert.getPublicKey();

        return new KeyPair(publicKey, privateKey);
    }

    private java.security.cert.Certificate generateSelfSignedCert(KeyPair keyPair) throws Exception {
        long now = System.currentTimeMillis();
        java.util.Date startDate = new java.util.Date(now);
        java.util.Date endDate = new java.util.Date(now + 365L * 24 * 60 * 60 * 1000); // 1 year

        org.bouncycastle.asn1.x500.X500Name dnName = new org.bouncycastle.asn1.x500.X500Name("CN=DocLedger Merkle Signer");
        java.math.BigInteger certSerialNumber = java.math.BigInteger.valueOf(now);

        org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder certBuilder =
                new org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder(
                        dnName, certSerialNumber, startDate, endDate, dnName, keyPair.getPublic());

        org.bouncycastle.operator.ContentSigner contentSigner =
                new org.bouncycastle.operator.jcajce.JcaContentSignerBuilder("SHA256withECDSA")
                        .setProvider("BC")
                        .build(keyPair.getPrivate());

        org.bouncycastle.cert.X509CertificateHolder certHolder = certBuilder.build(contentSigner);
        return new org.bouncycastle.cert.jcajce.JcaX509CertificateConverter()
                .setProvider("BC")
                .getCertificate(certHolder);
    }
}
