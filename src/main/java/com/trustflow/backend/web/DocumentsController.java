package com.trustflow.backend.web;

import com.trustflow.backend.service.FileStorageService;
import com.trustflow.backend.service.DocumentIndexingService;
import com.trustflow.backend.service.ProofService;
import com.trustflow.backend.repo.DocumentRepository;
import com.trustflow.backend.repo.CitationRepository;
import com.trustflow.backend.repo.DocumentChunkRepository;
import com.trustflow.backend.repo.OnchainProofRepository;
import com.trustflow.backend.model.Document;
import com.trustflow.backend.model.DocumentChunk;
import com.trustflow.backend.core.JwtService;
import com.auth0.jwt.interfaces.DecodedJWT;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/documents")
public class DocumentsController {

    private static final Logger log = LoggerFactory.getLogger(DocumentsController.class);

    private final FileStorageService fileStorageService;
    private final DocumentRepository documentRepository;
    private final JwtService jwtService;
    private final DocumentIndexingService documentIndexingService;
    private final CitationRepository citationRepository;
    private final DocumentChunkRepository chunkRepository;
    private final ProofService proofService;
    private final OnchainProofRepository onchainProofRepository;

    public DocumentsController(FileStorageService fileStorageService,
                               DocumentRepository documentRepository,
                               JwtService jwtService,
                               DocumentIndexingService documentIndexingService,
                               CitationRepository citationRepository,
                               DocumentChunkRepository chunkRepository,
                               ProofService proofService,
                               OnchainProofRepository onchainProofRepository) {
        this.fileStorageService = fileStorageService;
        this.documentRepository = documentRepository;
        this.jwtService = jwtService;
        this.documentIndexingService = documentIndexingService;
        this.citationRepository = citationRepository;
        this.chunkRepository = chunkRepository;
        this.proofService = proofService;
        this.onchainProofRepository = onchainProofRepository;
    }

    @PostMapping("/upload")
    public ResponseEntity<Map<String, Object>> upload(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam("file") MultipartFile file) {

        // --- 鉴权 ---
        if (authorization == null || authorization.isEmpty()) return ResponseEntity.status(401).body(Map.of("error", "Unauthorized"));
        String token = authorization.startsWith("Bearer ") ? authorization.substring(7) : authorization;
        DecodedJWT jwt;
        try { jwt = jwtService.verify(token); } catch (Exception e) { return ResponseEntity.status(401).body(Map.of("error", "Invalid Token")); }
        Long userId = jwt.getClaim("user_id").asLong();

        try {
            // 1. 物理存储
            FileStorageService.FileStorageResult result = fileStorageService.storeFile(file);

            // 2. 数据库查重
            Optional<Document> existingDoc = documentRepository.findByFileHash(result.getFileHash());
            if (existingDoc.isPresent() && existingDoc.get().getUserId().equals(userId)) {
                Map<String, Object> res = new LinkedHashMap<>();
                res.put("doc_id", existingDoc.get().getDocId());
                res.put("file_name", existingDoc.get().getFileName());
                res.put("status", existingDoc.get().getStatus());
                res.put("message", "文件秒传成功");
                return ResponseEntity.ok(res);
            }

            // 3. 数据库预保存
            Document document = new Document();
            document.setUserId(userId);
            document.setFileName(result.getFileName());
            document.setMimeType(result.getMimeType());
            document.setFileSize(result.getFileSize());
            document.setFilePath(result.getFilePath());
            document.setFileHash(result.getFileHash());
            document.setUploadTime(java.time.OffsetDateTime.now());
            document.setStatus("processing");
            document.setTxHash(null);

            Document savedDoc = documentRepository.save(document);

            // ==============================================================
            // 【核心修复】异步任务编排 (串行执行)
            // ==============================================================
            CompletableFuture.runAsync(() -> {
                Long docId = savedDoc.getDocId();
                try {
                    // Step 1: 索引 (现在是同步方法，会阻塞直到完成或抛出异常)
                    documentIndexingService.indexDocument(docId);

                    // Step 2: 重新检查状态 (防止 Step 1 失败)
                    Document freshDoc = documentRepository.findById(docId).orElse(null);

                    if (freshDoc != null && "indexed".equals(freshDoc.getStatus())) {
                        log.info("============== [Step 2] 索引成功，开始上链 ID: {} ==============", docId);

                        // Step 3: 上链 (现在是同步发起，会阻塞直到交易发送成功，等待回执是后台线程)
                        proofService.submitDocumentProofAsync(
                                freshDoc.getFileHash(),
                                freshDoc.getDocId(),
                                onchainProofRepository
                        );
                    } else {
                        log.warn("文档索引未完成或失败，跳过上链。当前状态: {}", freshDoc == null ? "null" : freshDoc.getStatus());
                    }

                } catch (Exception e) {
                    // 捕获整个链路中的任何意外错误
                    log.error("❌ [Async] 后台任务链发生错误 DocId: " + docId, e);
                    try {
                        Document errorDoc = documentRepository.findById(docId).orElse(null);
                        // 如果还没标记为失败，则标记
                        if (errorDoc != null && !"indexed".equals(errorDoc.getStatus()) && !"completed".equals(errorDoc.getStatus())) {
                            errorDoc.setStatus("failed");
                            documentRepository.save(errorDoc);
                        }
                    } catch (Exception ex) { /* ignore */ }
                }
            });

            Map<String, Object> res = new LinkedHashMap<>();
            res.put("doc_id", savedDoc.getDocId());
            res.put("file_name", savedDoc.getFileName());
            res.put("status", "processing");
            res.put("message", "上传成功，后台正在解析...");
            return new ResponseEntity<>(res, HttpStatus.CREATED);

        } catch (IOException e) {
            return ResponseEntity.status(500).body(Map.of("error", "Upload failed: " + e.getMessage()));
        }
    }

    // ... list, delete, preview 等接口代码保持原样 ...
    @GetMapping
    public List<Map<String, Object>> list(@RequestHeader(value = "Authorization", required = false) String authorization) {
        if (authorization == null) return new ArrayList<>();
        String token = authorization.startsWith("Bearer ") ? authorization.substring(7) : authorization;
        try { if(jwtService.verify(token) == null) return new ArrayList<>(); } catch(Exception e) { return new ArrayList<>(); }
        Long userId = jwtService.verify(token).getClaim("user_id").asLong();

        return documentRepository.findByUserIdOrderByUploadTimeDesc(userId).stream().map(doc -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("doc_id", doc.getDocId());
            item.put("file_name", doc.getFileName());
            item.put("file_size", doc.getFileSize());
            item.put("upload_time", doc.getUploadTime());
            String status = doc.getStatus();
            if ("indexed".equals(status)) {
                status = "ready";
            }
            item.put("status", status);
            item.put("tx_hash", doc.getTxHash());
            return item;
        }).collect(Collectors.toList());
    }

    // ... (请保留 delete 和 preview 方法) ...
    @DeleteMapping("/{doc_id}")
    @org.springframework.transaction.annotation.Transactional
    public ResponseEntity<Map<String, Object>> delete(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable("doc_id") Long docId) {
        // ... 原有逻辑 ...
        if (authorization == null) return ResponseEntity.status(401).body(Map.of("error", "Unauthorized"));
        Long userId = null;
        try { userId = jwtService.verify(authorization.startsWith("Bearer ") ? authorization.substring(7) : authorization).getClaim("user_id").asLong(); } catch(Exception e) {}
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "Unauthorized"));

        Optional<Document> docOpt = documentRepository.findById(docId);
        if (docOpt.isEmpty()) return ResponseEntity.status(404).body(Map.of("error", "Not found"));
        if (!docOpt.get().getUserId().equals(userId)) return ResponseEntity.status(403).body(Map.of("error", "Access denied"));

        try {
            List<DocumentChunk> chunks = chunkRepository.findByDocId(docId);
            List<Long> chunkIds = chunks.stream().map(DocumentChunk::getChunkId).collect(Collectors.toList());

            if (!chunkIds.isEmpty()) {
                citationRepository.deleteByChunkIdIn(chunkIds);
                chunkRepository.deleteByDocId(docId);
            }
            documentRepository.deleteById(docId);
            try { fileStorageService.deleteFile(docOpt.get().getFilePath()); } catch (Exception ignored) {}

            return ResponseEntity.ok(Map.of("message", "Deleted successfully"));
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/{docId}/preview")
    public ResponseEntity<Resource> preview(@PathVariable Long docId) {
        try {
            Optional<Document> docOpt = documentRepository.findById(docId);
            if (docOpt.isEmpty()) return ResponseEntity.notFound().build();
            Document doc = docOpt.get();
            Path filePath = Paths.get(doc.getFilePath());
            Resource resource = new UrlResource(filePath.toUri());
            if (resource.exists() && resource.isReadable()) {
                String contentType = "application/octet-stream";
                if(doc.getFileName().toLowerCase().endsWith(".pdf")) contentType="application/pdf";
                else if(doc.getFileName().toLowerCase().endsWith(".txt")) contentType="text/plain";
                return ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(contentType))
                        .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + doc.getFileName() + "\"")
                        .body(resource);
            }
        } catch (Exception e) {}
        return ResponseEntity.notFound().build();
    }
}