package com.trustflow.backend.service;

import com.trustflow.backend.model.Document;
import com.trustflow.backend.model.DocumentChunk;
import com.trustflow.backend.repo.DocumentChunkRepository;
import com.trustflow.backend.repo.DocumentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
// import org.springframework.scheduling.annotation.Async; // 【核心修改1】删除 @Async，由 Controller 统一管理异步
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;

@Service
public class DocumentIndexingService {

    private static final Logger log = LoggerFactory.getLogger(DocumentIndexingService.class);

    private final DocumentRepository documentRepository;
    private final DocumentChunkRepository chunkRepository;
    private final DocumentParser documentParser;
    private final EmbeddingService embeddingService;
    private final TransactionTemplate transactionTemplate;

    public DocumentIndexingService(DocumentRepository documentRepository,
                                   DocumentChunkRepository chunkRepository,
                                   DocumentParser documentParser,
                                   EmbeddingService embeddingService,
                                   PlatformTransactionManager transactionManager) {
        this.documentRepository = documentRepository;
        this.chunkRepository = chunkRepository;
        this.documentParser = documentParser;
        this.embeddingService = embeddingService;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    // 【核心修改2】移除 @Async 注解，变为同步方法，由 Controller 的 CompletableFuture 线程调用
    public void indexDocument(Long docId) {
        log.info("============== [Step 1] 开始索引文档 ID: {} ==============", docId);

        Document document = documentRepository.findById(docId).orElse(null);
        if (document == null) {
            log.error("文档 ID {} 不存在，停止索引", docId);
            return;
        }

        try {
            // 1. 解析
            log.info("正在解析文件: {}", document.getFileName());
            List<DocumentParser.TextChunk> parsedChunks = documentParser.parse(
                    document.getFilePath(),
                    document.getMimeType());

            // 2. 空文件处理
            if (parsedChunks.isEmpty()) {
                log.warn("文件解析结果为空: {}", document.getFileName());
                document.setStatus("indexed");
                documentRepository.save(document);
                return;
            }

            // 3. 向量化
            log.info("正在生成向量，共 {} 个分块...", parsedChunks.size());
            List<String> texts = parsedChunks.stream().map(DocumentParser.TextChunk::getText).toList();
            List<float[]> embeddings = embeddingService.generateBatchEmbeddings(texts);

            // 4. 分批保存
            List<DocumentChunk> batchBuffer = new ArrayList<>();
            int batchSize = 50;

            for (int i = 0; i < parsedChunks.size(); i++) {
                DocumentChunk chunk = new DocumentChunk();
                chunk.setDocId(docId);
                chunk.setContentText(parsedChunks.get(i).getText());
                chunk.setPageNumber(parsedChunks.get(i).getPageNumber());
                chunk.setChunkHash(DocumentChunk.calculateChunkHash(parsedChunks.get(i).getText()));

                if (i < embeddings.size()) {
                    chunk.setEmbeddingVector(floatArrayToList(embeddings.get(i)));
                }

                batchBuffer.add(chunk);

                if (batchBuffer.size() >= batchSize) {
                    saveBatchAndVectors(batchBuffer);
                    batchBuffer.clear();
                }
            }

            if (!batchBuffer.isEmpty()) {
                saveBatchAndVectors(batchBuffer);
            }

            // 5. 成功：更新状态
            // 重新获取对象防止并发冲突
            document = documentRepository.findById(docId).orElse(document);
            document.setStatus("indexed");

            // 【核心修改3】确保如果有旧的错误哈希，将其清除
            if (document.getTxHash() != null && document.getTxHash().startsWith("Error")) {
                document.setTxHash(null);
            }

            documentRepository.save(document);
            log.info("============== [Step 1] 文档索引成功 ID: {} ==============", docId);

        } catch (Exception e) {
            log.error("!!!!!!!! 文档索引失败 ID: {} !!!!!!!!", docId, e);

            // 失败处理
            document = documentRepository.findById(docId).orElse(document);
            document.setStatus("failed");

            // 【核心修改4】千万不要把 Error 写入 TxHash！这会导致前端显示错误的绿色哈希
            // document.setTxHash("Error: " + e.getMessage()); // <--- 已删除此行

            documentRepository.save(document);

            // 抛出异常，中断后续上链流程
            throw new RuntimeException("Indexing failed: " + e.getMessage(), e);
        }
    }

    protected void saveBatchAndVectors(List<DocumentChunk> chunks) {
        transactionTemplate.executeWithoutResult(status -> {
            List<DocumentChunk> savedChunks = chunkRepository.saveAll(chunks);
            chunkRepository.flush();
            for (DocumentChunk savedChunk : savedChunks) {
                List<Float> vector = savedChunk.getEmbeddingVector();
                if (vector != null && !vector.isEmpty()) {
                    String vectorStr = formatVectorToString(vector);
                    chunkRepository.updateEmbeddingVector(savedChunk.getChunkId(), vectorStr);
                }
            }
        });
    }

    private List<Float> floatArrayToList(float[] arr) {
        List<Float> list = new ArrayList<>(arr.length);
        for (float f : arr) list.add(f);
        return list;
    }

    private String formatVectorToString(List<Float> vector) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < vector.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(vector.get(i));
        }
        sb.append("]");
        return sb.toString();
    }
}