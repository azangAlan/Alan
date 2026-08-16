package com.qcby.agent.security;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.util.Set;

@Slf4j
@Component
public class LocalhostChecker {

    private static final Set<String> LOCAL_IPS = Set.of(
            "127.0.0.1",
            "0:0:0:0:0:0:0:1",
            "[::1]",
            "localhost"
    );

    public static boolean isLocalRequest(HttpServletRequest req) {
        if (req == null) {
            return false;
        }
        try {
            String visitorIp = getVisitorIp(req);
            if (visitorIp != null && LOCAL_IPS.contains(visitorIp.trim().toLowerCase())) {
                return true;
            }
            String remoteHost = req.getRemoteHost();
            if (remoteHost != null && "localhost".equalsIgnoreCase(remoteHost.trim())) {
                return true;
            }
            String serverName = req.getServerName();
            if (serverName != null && "localhost".equalsIgnoreCase(serverName.trim())) {
                if (visitorIp != null) {
                    InetAddress addr = InetAddress.getByName(visitorIp);
                    return addr.isLoopbackAddress();
                }
            }
            if (visitorIp != null) {
                try {
                    InetAddress addr = InetAddress.getByName(visitorIp);
                    return addr.isLoopbackAddress();
                } catch (Exception ignore) {
                }
            }
            return false;
        } catch (Exception e) {
            log.warn("Localhost check failed: {}", e.getMessage());
            return false;
        }
    }

    public static String getVisitorIp(HttpServletRequest req) {
        if (req == null) {
            return null;
        }
        String[] headers = {
                "X-Forwarded-For",
                "X-Real-IP",
                "Proxy-Client-IP",
                "WL-Proxy-Client-IP",
                "HTTP_CLIENT_IP",
                "HTTP_X_FORWARDED_FOR"
        };
        for (String header : headers) {
            String ip = req.getHeader(header);
            if (ip != null && !ip.isBlank() && !"unknown".equalsIgnoreCase(ip.trim())) {
                if (ip.contains(",")) {
                    ip = ip.split(",")[0].trim();
                }
                return ip;
            }
        }
        return req.getRemoteAddr();
    }
}
