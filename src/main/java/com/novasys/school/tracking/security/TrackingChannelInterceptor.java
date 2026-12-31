package com.novasys.school.tracking.security;

import com.novasys.school.auth.security.AuthenticatedUser;
import com.novasys.school.auth.service.JwtService;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.tracking.exception.TrackingException;
import io.jsonwebtoken.Claims;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

import java.security.Principal;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Guards what WebSocket clients send to the server.
 *
 * <ul>
 *   <li>CONNECT needs the login token in an "Authorization: Bearer &lt;token&gt;" STOMP header. (A
 *       browser cannot add headers to the WebSocket handshake itself, so /ws stays open and the
 *       token is checked here.)</li>
 *   <li>SUBSCRIBE is allowed only for one exact trip the caller may follow. Parents get the
 *       location only: the route and geofence messages cover every child on the trip. Wildcards
 *       such as /topic/** are refused, because the broker would match them to every trip.</li>
 *   <li>SEND is refused. GPS arrives over REST, and the broker would pass a client's message on
 *       /topic/** straight to other clients, so anyone could fake a bus position.</li>
 * </ul>
 */
@Component
public class TrackingChannelInterceptor implements ChannelInterceptor {

    private static final String BEARER_PREFIX = "Bearer ";
    private static final Pattern TRIP_TOPIC =
            Pattern.compile("/topic/trips/(\\d{1,18})/(location|geofence|route)");

    private final JwtService jwtService;
    private final TrackingAccessService access;

    public TrackingChannelInterceptor(JwtService jwtService, TrackingAccessService access) {
        this.jwtService = jwtService;
        this.access = access;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        StompCommand command = accessor == null ? null : accessor.getCommand();
        if (command == null) {
            return message; // heartbeat
        }

        switch (command) {
            case CONNECT, STOMP -> accessor.setUser(authenticate(message, accessor));
            case SUBSCRIBE -> authorizeSubscription(message, accessor);
            case SEND -> throw new MessagingException(message, "Sending messages is not allowed.");
            default -> { /* UNSUBSCRIBE, DISCONNECT and acknowledgements reveal nothing */ }
        }
        return message;
    }

    private Principal authenticate(Message<?> message, StompHeaderAccessor accessor) {
        String header = accessor.getFirstNativeHeader("Authorization");
        if (header == null || !header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            throw new MessagingException(message, "Login required to connect.");
        }
        AuthenticatedUser user = jwtService.validateToken(header.substring(BEARER_PREFIX.length()).trim())
                .flatMap(TrackingChannelInterceptor::toUser)
                .orElseThrow(() -> new MessagingException(message,
                        "Your login token is invalid or has expired. Please log in again."));
        return UsernamePasswordAuthenticationToken.authenticated(
                user, null, List.of(new SimpleGrantedAuthority("ROLE_" + user.role().name())));
    }

    private void authorizeSubscription(Message<?> message, StompHeaderAccessor accessor) {
        if (!(accessor.getUser() instanceof UsernamePasswordAuthenticationToken token)
                || !(token.getPrincipal() instanceof AuthenticatedUser user)) {
            throw new MessagingException(message, "Login required to subscribe.");
        }

        String destination = accessor.getDestination();
        Matcher topic = TRIP_TOPIC.matcher(destination == null ? "" : destination);
        if (!topic.matches()) {
            throw new MessagingException(message, "This topic is not available.");
        }

        Long tripId = Long.valueOf(topic.group(1));
        try {
            if (topic.group(2).equals("location")) {
                access.requireTripViewer(user, tripId);
            } else {
                access.requireTripDriver(user, tripId);
            }
        } catch (TrackingException ex) {
            throw new MessagingException(message, ex.getMessage());
        }
    }

    private static Optional<AuthenticatedUser> toUser(Claims claims) {
        try {
            return Optional.of(new AuthenticatedUser(
                    Long.valueOf(claims.getSubject()),
                    claims.get(JwtService.CLAIM_EMAIL, String.class),
                    Role.valueOf(claims.get(JwtService.CLAIM_ROLE, String.class))));
        } catch (RuntimeException ex) {
            return Optional.empty();
        }
    }
}
