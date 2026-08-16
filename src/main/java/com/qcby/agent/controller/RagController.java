package com.qcby.agent.controller;

import com.qcby.agent.rag.RagService;
import com.qcby.agent.security.LocalhostChecker;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@RestController
@RequestMapping("/api/rag")
public class RagController {

    @Autowired
    private RagService ragService;

    private static final Map<String, Object> FORBIDDEN_BODY =
            Map.of("error", "RAG management only accessible from localhost");

    private ResponseEntity<Map<String, Object>> forbidden() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(FORBIDDEN_BODY);
    }

    @PostMapping("/documents")
    public ResponseEntity<Map<String, Object>> uploadDocument(@RequestBody DocumentUploadRequest request,
                                                              HttpServletRequest req) {
        if (!LocalhostChecker.isLocalRequest(req)) {
            log.warn("RAG upload blocked for non-local request: ip={}", LocalhostChecker.getVisitorIp(req));
            return forbidden();
        }
        log.info("Upload document: {}, content length: {}",
                request.getDocumentName(),
                request.getContent() != null ? request.getContent().length() : 0);

        if (request.getDocumentName() == null || request.getDocumentName().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "documentName is required"));
        }
        if (request.getContent() == null || request.getContent().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "content is required"));
        }

        int chunkCount = ragService.ingestDocument(request.getDocumentName(), request.getContent());

        return ResponseEntity.ok(Map.of(
                "documentName", request.getDocumentName(),
                "chunkCount", chunkCount,
                "status", "success"
        ));
    }

    @GetMapping("/documents")
    public ResponseEntity<?> listDocuments(HttpServletRequest req) {
        if (!LocalhostChecker.isLocalRequest(req)) {
            log.warn("RAG listDocuments blocked for non-local request: ip={}", LocalhostChecker.getVisitorIp(req));
            return forbidden();
        }
        return ResponseEntity.ok(ragService.listDocuments());
    }

    @DeleteMapping("/documents/{documentName}")
    public ResponseEntity<Map<String, Object>> deleteDocument(@PathVariable String documentName,
                                                              HttpServletRequest req) {
        if (!LocalhostChecker.isLocalRequest(req)) {
            log.warn("RAG deleteDocument blocked for non-local request: ip={}", LocalhostChecker.getVisitorIp(req));
            return forbidden();
        }
        boolean deleted = ragService.deleteDocument(documentName);
        return ResponseEntity.ok(Map.of(
                "documentName", documentName,
                "deleted", deleted
        ));
    }

    @PostMapping("/search")
    public ResponseEntity<?> search(@RequestBody SearchRequest request,
                                    HttpServletRequest req) {
        if (!LocalhostChecker.isLocalRequest(req)) {
            log.warn("RAG search blocked for non-local request: ip={}", LocalhostChecker.getVisitorIp(req));
            return forbidden();
        }
        if (request.getQuery() == null || request.getQuery().isBlank()) {
            return ResponseEntity.badRequest().body(List.of());
        }

        int topK = request.getTopK() != null && request.getTopK() > 0 ? request.getTopK() : 3;
        List<RagService.RetrievalResult> results = ragService.retrieve(request.getQuery(), topK);

        List<Map<String, Object>> response = results.stream()
                .map(r -> Map.<String, Object>of(
                        "content", r.getContent(),
                        "documentName", r.getDocumentName(),
                        "score", String.format("%.4f", r.getScore())
                ))
                .collect(Collectors.toList());

        return ResponseEntity.ok(response);
    }

    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> getStats(HttpServletRequest req) {
        if (!LocalhostChecker.isLocalRequest(req)) {
            log.warn("RAG stats blocked for non-local request: ip={}", LocalhostChecker.getVisitorIp(req));
            return forbidden();
        }
        List<String> docs = ragService.listDocuments();
        boolean empty = ragService.isKnowledgeBaseEmpty();

        return ResponseEntity.ok(Map.of(
                "documentCount", docs.size(),
                "documents", docs,
                "isEmpty", empty
        ));
    }

    @Data
    public static class DocumentUploadRequest {
        private String documentName;
        private String content;
    }

    @Data
    public static class SearchRequest {
        private String query;
        private Integer topK;
    }
}
