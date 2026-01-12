package com.trustflow.backend.repo;

import com.trustflow.backend.model.GenerationRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface GenerationRecordRepository extends JpaRepository<GenerationRecord, Long> {
    Optional<GenerationRecord> findTopBySessionIdOrderByCreatedAtDesc(Long sessionId);

    Optional<GenerationRecord> findTopBySessionIdAndRoleOrderByCreatedAtDesc(Long sessionId, String role);

    List<GenerationRecord> findBySessionIdOrderByCreatedAtAsc(Long sessionId);

    List<GenerationRecord> findBySessionIdOrderByCreatedAtDesc(Long sessionId);

    Optional<GenerationRecord> findByTxHash(String txHash);

    Optional<GenerationRecord> findTop1ByContentHash(String contentHash);

    Optional<GenerationRecord> findTopByTxHashOrderByCreatedAtDesc(String txHash);

    List<GenerationRecord> findBySessionId(Long sessionId);

    // 新增：通过 watermark_info 模糊查询（包含）
    // 注意：对于 Postgres JSON 类型，直接用 Containing 可能有问题，这里使用原生 SQL 强制转换
    @org.springframework.data.jpa.repository.Query(value = "SELECT * FROM generation_records WHERE CAST(watermark_info AS TEXT) LIKE CONCAT('%', :watermarkInfoSnippet, '%') LIMIT 1", nativeQuery = true)
    Optional<GenerationRecord> findTopByWatermarkInfoContaining(
            @org.springframework.data.repository.query.Param("watermarkInfoSnippet") String watermarkInfoSnippet);
}
