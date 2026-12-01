package com.lshzzz.mato.utils.users;

import com.lshzzz.mato.exception.CustomException;
import com.lshzzz.mato.exception.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.net.UnknownHostException;

public final class ClientIpResolver {
    private ClientIpResolver() {
    }

    public static String resolve(HttpServletRequest request) {
        // Deployment must only accept traffic from the trusted Cloudflare Tunnel proxy.
        String ip = request.getHeader("CF-Connecting-IP");
        if (ip == null || ip.isBlank()) {
            ip = request.getHeader("X-Forwarded-For");
            if (ip != null) {
                ip = ip.split(",", -1)[0];
            }
        }
        return normalize(ip == null || ip.isBlank() ? request.getRemoteAddr() : ip);
    }

    public static String normalize(String value) {
        String ip = value == null ? "" : value.trim();
        if (ip.contains(":")) {
            if (!ip.matches("[0-9a-fA-F:.]+")) {
                throw new CustomException(ErrorCode.INVALID_IP_ADDRESS);
            }
            try {
                return InetAddress.getByName(ip).getHostAddress();
            } catch (UnknownHostException exception) {
                throw new CustomException(ErrorCode.INVALID_IP_ADDRESS);
            }
        }
        if (!ip.matches("(0|[1-9][0-9]{0,2})(\\.(0|[1-9][0-9]{0,2})){3}")) {
            throw new CustomException(ErrorCode.INVALID_IP_ADDRESS);
        }
        for (String part : ip.split("\\.")) {
            if (Integer.parseInt(part) > 255) {
                throw new CustomException(ErrorCode.INVALID_IP_ADDRESS);
            }
        }
        return ip;
    }
}
