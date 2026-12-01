package com.lshzzz.mato.config;

import com.lshzzz.mato.utils.users.BanWebSocketInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

@Configuration
@EnableWebSocketMessageBroker
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {
    private final BanWebSocketInterceptor banWebSocketInterceptor;

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(banWebSocketInterceptor);
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic");
        registry.setApplicationDestinationPrefixes("/app");
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws")
            .addInterceptors(banWebSocketInterceptor)
            .setAllowedOriginPatterns(
                "http://localhost:*",
                "http://127.0.0.1:*",
                "http://112.159.76.59:*",
                "https://stoolpicker.com",
                "https://*.stoolpicker.com",
                "https://mato-game-ui.horrrrrr.chatgpt.site"
            )
            .withSockJS();

        registry.addEndpoint("/ws/game")
            .addInterceptors(banWebSocketInterceptor)
            .setAllowedOriginPatterns(
                "http://localhost:*",
                "http://127.0.0.1:*",
                "http://112.159.76.59:*",
                "https://stoolpicker.com",
                "https://*.stoolpicker.com",
                "https://mato-game-ui.horrrrrr.chatgpt.site"
            );
    }
}
