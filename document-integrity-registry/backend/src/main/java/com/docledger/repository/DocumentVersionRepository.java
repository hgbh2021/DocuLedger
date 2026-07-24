package com.docledger.repository;

import com.docledger.model.DocumentVersion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DocumentVersionRepository extends JpaRepository<DocumentVersion, String> {

    Optional<DocumentVersion> findByContentHash(String contentHash);

    List<DocumentVersion> findByDocumentIdOrderByVersionDesc(String documentId);

    List<DocumentVersion> findByDocumentType(String documentType);

    List<DocumentVersion> findByBatchId(String batchId);

    List<DocumentVersion> findBySubmitterId(String submitterId);

    @Query("SELECT d FROM DocumentVersion d WHERE d.documentId = :documentId AND d.status = 'ACTIVE'")
    Optional<DocumentVersion> findActiveByDocumentId(String documentId);

    @Query("SELECT d FROM DocumentVersion d WHERE d.documentId = :documentId ORDER BY d.version DESC")
    List<DocumentVersion> findAllVersionsByDocumentId(String documentId);

    @Query("SELECT d FROM DocumentVersion d WHERE d.timestamp BETWEEN :from AND :to ORDER BY d.timestamp DESC")
    List<DocumentVersion> findByTimestampRange(long from, long to);

    long countByBatchId(String batchId);
}
