package com.qcby.agent.controller;

import com.qcby.agent.security.LocalhostChecker;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/system")
public class SystemEnvController {

    @Value("${server.port:8080}")
    private Integer serverPort;

    @GetMapping("/env")
    public Map<String, Object> getEnv(HttpServletRequest request) {
        boolean isLocalhost = LocalhostChecker.isLocalRequest(request);
        String visitorIp = LocalhostChecker.getVisitorIp(request);
        String serverHost = request.getServerName();

        Map<String, Object> result = new HashMap<>();
        result.put("isLocalhost", isLocalhost);
        result.put("visitorIp", visitorIp);
        result.put("serverHost", serverHost);
        result.put("serverPort", serverPort);
        result.put("ragAccessAllowed", isLocalhost);

        log.info("System env check: visitorIp={}, serverHost={}:{}, isLocalhost={}",
                visitorIp, serverHost, serverPort, isLocalhost);
        return result;
    }
}
