package com.trustflow.backend.service;

import com.trustflow.backend.repo.GenerationRecordRepository;
import com.trustflow.backend.model.GenerationRecord;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.security.MessageDigest;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class WatermarkService {

    private final Map<String, String> watermarkStore = new ConcurrentHashMap<>();

    @Autowired
    private GenerationRecordRepository generationRecordRepository;

    /*
     * =========================
     * 1️⃣ mock 生成 PNG（图像生成占位）
     * =========================
     */
    public byte[] mockGeneratePng(String prompt) throws IOException {
        BufferedImage img = new BufferedImage(512, 512, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.BLACK);
        g.fillRect(0, 0, 512, 512);
        g.setColor(Color.GREEN);
        g.drawString(prompt, 20, 256);
        g.dispose();

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(img, "png", baos);
        return baos.toByteArray();
    }

    /*
     * =========================
     * 2️⃣ 嵌入水印（绑定 tx_hash）
     * =========================
     */
    public byte[] embedToPng(byte[] pngBytes, String txHash) throws IOException {
        // 👉 用图像内容指纹作为 key
        String fingerprint = sha256(pngBytes);

        // 写入“水印”
        watermarkStore.put(fingerprint, txHash);

        // Demo 阶段不修改图像像素，直接返回原图
        return pngBytes;
    }

    /*
     * =========================
     * 3️⃣ 解码水印（反查 tx_hash）
     * =========================
     */
    public ExtractResult extractFromPng(byte[] pngBytes) {
        try {
            String fingerprint = sha256(pngBytes);

            // 1. 先查内存（快）
            String txHash = watermarkStore.get(fingerprint);

            // 2. 内存没有，查数据库（持久化）
            if (txHash == null) {
                Optional<GenerationRecord> record = generationRecordRepository.findTop1ByContentHash(fingerprint);
                if (record.isPresent()) {
                    // 找到了记录，从 watermark_info 或其他字段提取 tx_hash
                    String wmInfo = record.get().getWatermarkInfo();
                    if (wmInfo != null && wmInfo.contains("tx_hash")) {
                        try {
                            // 解析 JSON 提取 tx_hash
                            // 格式示例: {"tx_hash": "0ximg_..."}
                            int keyIdx = wmInfo.indexOf("tx_hash");
                            if (keyIdx != -1) {
                                int colonIdx = wmInfo.indexOf(":", keyIdx);
                                if (colonIdx != -1) {
                                    int firstQuote = wmInfo.indexOf("\"", colonIdx);
                                    if (firstQuote != -1) {
                                        int secondQuote = wmInfo.indexOf("\"", firstQuote + 1);
                                        if (secondQuote != -1) {
                                            txHash = wmInfo.substring(firstQuote + 1, secondQuote);
                                        }
                                    }
                                }
                            }
                        } catch (Exception ignored) {
                            // 解析失败忽略
                        }
                    }

                    // 如果从 watermark_info 没提取到，尝试使用 record 中的 tx_hash
                    if (txHash == null) {
                        txHash = record.get().getTxHash();
                    }

                    // 如果还是没有，兜底生成一个 mock id
                    if (txHash == null) {
                        txHash = "record_id_" + record.get().getRecordId();
                    }

                    // 将查到的结果回填到内存，加速下次查询
                    watermarkStore.put(fingerprint, txHash);
                }
            }

            if (txHash == null) {
                return new ExtractResult(false, null, "no_watermark");
            }
            return new ExtractResult(true, txHash, "success");

        } catch (Exception e) {
            return new ExtractResult(false, null, "error");
        }
    }

    /*
     * =========================
     * 工具：SHA-256
     * =========================
     */
    private String sha256(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(data);
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException("sha256_failed", e);
        }
    }

    /*
     * =========================
     * 解码结果结构（保持你原来的）
     * =========================
     */
    public record ExtractResult(
            boolean ok,
            String payload,
            String status) {
    }
}
