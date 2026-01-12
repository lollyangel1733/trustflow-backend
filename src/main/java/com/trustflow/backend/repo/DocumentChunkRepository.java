package com.trustflow.backend.repo;

import com.trustflow.backend.model.DocumentChunk;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface DocumentChunkRepository extends JpaRepository<DocumentChunk, Long> {

  // 根据文档ID查询所有分块（用于删除等操作）
  List<DocumentChunk> findByDocId(Long docId);

  // 级联删除
  @Modifying
  @Query("DELETE FROM DocumentChunk dc WHERE dc.docId = :docId")
  void deleteByDocId(@Param("docId") Long docId);

  /**
   * 【核心修复 1】手动更新向量字段
   * 因为 Entity 中 embeddingVector 字段加了 @Transient，
   * 所以必须用这个原生 SQL 方法把向量数据强制写入数据库。
   * 使用 CAST(:vectorStr AS vector) 确保 PostgreSQL 能正确识别类型。
   */
  @Modifying
  @Query(value = "UPDATE document_chunks SET embedding_vector = CAST(:vectorStr AS vector) WHERE chunk_id = :chunkId", nativeQuery = true)
  void updateEmbeddingVector(@Param("chunkId") Long chunkId, @Param("vectorStr") String vectorStr);

  /**
   * RAG 核心检索方法
   * 
   * 融合版本说明：
   * 1. 包含核心的关联查询（documents表）和状态过滤（indexed）。
   * 2. 包含 file_hash 和 chunk_hash 返回字段（来自 main 分支的需求）。
   * 3. 包含明确的字段顺序注释，便于 Service 层解析。
   * 4. 包含 cast(:queryVector as vector) 解决类型问题。
   */
  @Query(value = """
      SELECT
          c.chunk_id,      -- [0]
          c.doc_id,        -- [1]
          c.content_text,  -- [2]
          c.page_number,   -- [3]
          1 - (c.embedding_vector <=> cast(:queryVector as vector)) as similarity, -- [4]
          c.chunk_hash,    -- [5] 来自 main 分支的新增字段
          d.file_hash      -- [6] 来自 main 分支的新增字段
      FROM document_chunks c
      JOIN documents d ON c.doc_id = d.doc_id
      WHERE d.user_id = :userId
        AND d.status = 'indexed'
      ORDER BY c.embedding_vector <=> cast(:queryVector as vector) ASC
      LIMIT :limit
      """, nativeQuery = true)
  List<Object[]> findSimilarChunks(@Param("queryVector") String queryVector,
      @Param("userId") Long userId,
      @Param("limit") int limit);
}
