package com.qcby.agent.service;

import lombok.extern.slf4j.Slf4j;
import org.apache.tika.Tika;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;

@Slf4j
@Service
public class FileParseService {

    private final Tika tika = new Tika();

    /**
     * 从上传文件中提取纯文本
     * 支持 PDF/Word/Excel/HTML/文本等格式
     */
    public String extractText(MultipartFile file) {
        try {
            String text = tika.parseToString(new ByteArrayInputStream(file.getBytes()));
            // 限制最大长度，避免 prompt 过长
            int maxLen = 8000;
            if (text != null && text.length() > maxLen) {
                text = text.substring(0, maxLen) + "\n...(文档内容过长，已截断)";
            }
            log.info("Extracted text from {}: {} chars", file.getOriginalFilename(),
                    text != null ? text.length() : 0);
            return text != null ? text.trim() : "";
        } catch (Exception e) {
            log.error("Failed to parse file: {}", file.getOriginalFilename(), e);
            return "文件解析失败: " + e.getMessage();
        }
    }

    /**
     * 判断是否为图片文件
     */
    public static boolean isImage(String filename) {
        if (filename == null) return false;
        String lower = filename.toLowerCase();
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png")
                || lower.endsWith(".gif") || lower.endsWith(".webp") || lower.endsWith(".bmp");
    }

    /**
     * 判断是否为可直接读取的文本文件
     */
    public static boolean isTextFile(String filename) {
        if (filename == null) return false;
        String lower = filename.toLowerCase();
        return lower.endsWith(".txt") || lower.endsWith(".md") || lower.endsWith(".json")
                || lower.endsWith(".csv") || lower.endsWith(".log") || lower.endsWith(".xml")
                || lower.endsWith(".yaml") || lower.endsWith(".yml");
    }
}
