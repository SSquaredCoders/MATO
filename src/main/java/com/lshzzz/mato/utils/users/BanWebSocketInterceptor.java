package com.lshzzz.mato.utils.users;

import com.lshzzz.mato.exception.CustomException;
import com.lshzzz.mato.service.users.AccountAccessService;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

@Component
@RequiredArgsConstructor
public class BanWebSocketInterceptor implements HandshakeInterceptor, ChannelInterceptor {
    private static final String CLIENT_IP = "clientIp";
    private final AccountAccessService accountAccessService;

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
        WebSocketHandler handler, Map<String, Object> attributes) {
        if (!(request instanceof ServletServerHttpRequest servletRequest)) {
            throw new IllegalStateException("Servlet WebSocket handshake required");
        }
        try {
            String ip = ClientIpResolver.resolve(servletRequest.getServletRequest());
            accountAccessService.checkIp(ip);
            attributes.put(CLIENT_IP, ip);
            return true;
        } catch (CustomException exception) {
            response.setStatusCode(exception.getStatus());
            return false;
        }
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
        WebSocketHandler handler, Exception exception) {
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null
            || accessor.getCommand() == StompCommand.DISCONNECT) {
            return message;
        }
        try {
            Map<String, Object> attributes = accessor.getSessionAttributes();
            if (attributes != null && attributes.get(CLIENT_IP) instanceof String ip) {
                accountAccessService.checkIp(ip);
            }
            if (accessor.getCommand() == StompCommand.CONNECT) {
                String authorization = accessor.getFirstNativeHeader("Authorization");
                if (authorization != null) {
                    if (!authorization.startsWith("Bearer ")) {
                        throw new CustomException(com.lshzzz.mato.exception.ErrorCode.UNAUTHORIZED);
                    }
                    accessor.setUser(accountAccessService.authenticate(authorization.substring(7)));
                }
            }
            if (accessor.getUser() != null) {
                accountAccessService.requireActiveUser(accessor.getUser().getName());
            }
            return message;
        } catch (CustomException exception) {
            throw new MessageDeliveryException(message,
                exception.getErrorCode().getCode() + ": " + exception.getErrorCode().getMessage(), exception);
        }
    }
}
