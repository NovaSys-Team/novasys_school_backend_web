package com.novasys.school.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * STOMP-over-WebSocket configuration for live GPS updates.
 *
 * <p>Message routing:
 * <ul>
 *   <li>Clients publish to <code>/app/**</code> — handled by
 *       {@code @MessageMapping} methods in controllers.</li>
 *   <li>Server broadcasts on <code>/topic/**</code> — e.g.
 *       <code>/topic/trips/{tripId}/location</code>.</li>
 * </ul>
 *
 * <p>Two endpoints are exposed on the same path:
 * <ul>
 *   <li><code>/ws</code> — plain WebSocket, for native Flutter
 *       mobile clients using a WebSocket STOMP library.</li>
 *   <li><code>/ws</code> with SockJS fallback — for browsers that
 *       cannot open a raw WebSocket (corporate proxies, old
 *       browsers). Flutter Web uses SockJS too.</li>
 * </ul>
 *
 * <p>Allowed origins come from {@code novasys.websocket.allowed-origins}
 * in application.properties.
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    /**
     * Comma-separated list of allowed origin patterns. Defaults cover
     * local dev when the property is missing (e.g. in slice tests).
     */
    @Value("${novasys.websocket.allowed-origins:http://localhost:3000,http://localhost:*}")
    private String[] allowedOrigins;

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        // Simple in-memory broker. For production scale (>1 node)
        // switch to RabbitMQ / ActiveMQ with enableStompBrokerRelay().
        registry.enableSimpleBroker("/topic");
        registry.setApplicationDestinationPrefixes("/app");
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        // Plain WebSocket endpoint for native mobile STOMP clients.
        registry.addEndpoint("/ws")
                .setAllowedOriginPatterns(allowedOrigins);

        // Same endpoint with SockJS fallback for browsers.
        registry.addEndpoint("/ws")
                .setAllowedOriginPatterns(allowedOrigins)
                .withSockJS();
    }
}
