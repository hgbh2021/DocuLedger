package com.docledger.repository;

import com.docledger.model.MerkleBatch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface MerkleBatchRepository extends JpaRepository<MerkleBatch, String> {

    @Query("SELECT b FROM MerkleBatch b ORDER BY b.timestamp DESC")
    List<MerkleBatch> findAllOrderByTimestampDesc();

    @Query("SELECT b FROM MerkleBatch b ORDER BY b.timestamp DESC LIMIT 1")
    Optional<MerkleBatch> findLatestBatch();

    Optional<MerkleBatch> findByMerkleRoot(String merkleRoot);

    List<MerkleBatch> findBySubmitterId(String submitterId);
}
