package com.novasys.school.tracking;

import com.novasys.school.entity.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.messaging.converter.SimpleMessageConverter;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import java.lang.reflect.Type;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Live updates over a real WebSocket to a running server: who may connect, what they may listen
 * to, and that nobody can publish. Rows are committed (the server runs on other threads), so they
 * are deleted after each test.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = "novasys.jwt.secret=" + TrackingSecurityTests.TEST_SECRET)
class TrackingWebSocketSecurityTests {

    @Autowired private ApplicationContext context;
    @Autowired private Environment environment;

    private TrackingTestData data;
    private WebSocketStompClient client;
    private String tripTopic;

    @BeforeEach
    void setUp() {
        data = new TrackingTestData(context);
        client = new WebSocketStompClient(new StandardWebSocketClient());
        client.setMessageConverter(new SimpleMessageConverter());
        tripTopic = "/topic/trips/" + data.trip.getId();
    }

    @AfterEach
    void tearDown() {
        client.stop();
        data.deleteAll();
    }

    @Test
    void connectingNeedsAValidLoginToken() throws Exception {
        assertThat(new Listener(null).nextError()).contains("Login required");
        assertThat(new Listener("Bearer not-a-token").nextError()).contains("invalid or has expired");
    }

    @Test
    void aParentReceivesTheirBusLiveWhenTheDriverSendsGps() throws Exception {
        Listener parent = connect(data.amaraParent);
        parent.subscribe(tripTopic + "/location");

        String update = sendGpsUntilReceived(parent);

        assertThat(update).contains("\"latitude\":6.9").contains("\"tripId\":" + data.trip.getId());
    }

    @Test
    void theDriverReceivesArrivals() throws Exception {
        Listener driver = connect(data.driverUser);
        driver.subscribe(tripTopic + "/geofence");
        Thread.sleep(300); // an arrival is announced once, so the subscription must be in place first

        assertThat(sendGps()).isEqualTo(201);

        assertThat(driver.messages.poll(5, TimeUnit.SECONDS)).contains("ARRIVAL").contains("Amara home");
    }

    @Test
    void outsidersCannotFollowTheTrip() throws Exception {
        for (User outsider : new User[] {data.outsideParent, data.otherDriverUser}) {
            Listener listener = connect(outsider);
            listener.subscribe(tripTopic + "/location");
            assertThat(listener.nextError()).contains("do not have access to this trip");
        }
    }

    /** Route and geofence messages contain every child's name and address. */
    @Test
    void parentsCannotListenToMessagesAboutOtherChildren() throws Exception {
        for (String topic : new String[] {"/route", "/geofence"}) {
            Listener parent = connect(data.amaraParent);
            parent.subscribe(tripTopic + topic);
            assertThat(parent.nextError()).contains("do not have access to this trip");
        }
    }

    @Test
    void nobodyCanListenToEveryTripAtOnce() throws Exception {
        for (String topic : new String[] {"/topic/**", "/topic/trips/*/location", "/topic/trips/{id}/location"}) {
            Listener driver = connect(data.driverUser);
            driver.subscribe(topic);
            assertThat(driver.nextError()).contains("not available");
        }
    }

    @Test
    void nobodyCanFakeABusPosition() throws Exception {
        Listener parent = connect(data.amaraParent);
        parent.subscribe(tripTopic + "/location");
        sendGpsUntilReceived(parent);
        parent.messages.clear();

        Listener attacker = connect(data.outsideParent);
        attacker.session.send(tripTopic + "/location", "{\"latitude\":1}".getBytes(StandardCharsets.UTF_8));

        assertThat(attacker.nextError()).contains("not allowed");
        assertThat(parent.messages.poll(1, TimeUnit.SECONDS)).isNull();
    }

    // ---------- helpers ----------

    private Listener connect(User user) throws Exception {
        Listener listener = new Listener(data.bearer(user));
        listener.session = listener.connected.poll(5, TimeUnit.SECONDS);
        assertThat(listener.session).as("connected").isNotNull();
        return listener;
    }

    /** The broker does not confirm subscriptions, so the driver sends until the listener hears one. */
    private String sendGpsUntilReceived(Listener listener) throws Exception {
        for (int i = 0; i < 20; i++) {
            assertThat(sendGps()).isEqualTo(201);
            String message = listener.messages.poll(250, TimeUnit.MILLISECONDS);
            if (message != null) {
                return message;
            }
        }
        throw new AssertionError("No live update arrived. Errors: " + listener.errors);
    }

    private int sendGps() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port() + "/api/tracking/location"))
                .header("Authorization", data.bearer(data.driverUser))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(data.gpsBody(6.9000, 79.8550)))
                .build();
        try (HttpClient http = HttpClient.newHttpClient()) {
            return http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
        }
    }

    private String port() {
        return environment.getRequiredProperty("local.server.port");
    }

    /** One WebSocket client, collecting what the server sends it. */
    private class Listener extends StompSessionHandlerAdapter {

        final BlockingQueue<StompSession> connected = new LinkedBlockingQueue<>();
        final BlockingQueue<String> messages = new LinkedBlockingQueue<>();
        final BlockingQueue<String> errors = new LinkedBlockingQueue<>();
        StompSession session;

        Listener(String authorization) {
            StompHeaders headers = new StompHeaders();
            if (authorization != null) {
                headers.add("Authorization", authorization);
            }
            client.connectAsync("ws://localhost:" + port() + "/ws", new WebSocketHttpHeaders(), headers, this);
        }

        void subscribe(String topic) {
            session.subscribe(topic, new StompFrameHandler() {
                @Override
                public Type getPayloadType(StompHeaders headers) {
                    return byte[].class;
                }

                @Override
                public void handleFrame(StompHeaders headers, Object payload) {
                    messages.add(new String((byte[]) payload, StandardCharsets.UTF_8));
                }
            });
        }

        String nextError() throws InterruptedException {
            String error = errors.poll(5, TimeUnit.SECONDS);
            assertThat(messages).isEmpty();
            return error;
        }

        @Override
        public void afterConnected(StompSession session, StompHeaders headers) {
            connected.add(session);
        }

        @Override
        public Type getPayloadType(StompHeaders headers) {
            return byte[].class;
        }

        /** Called for ERROR frames. */
        @Override
        public void handleFrame(StompHeaders headers, Object payload) {
            errors.add(String.valueOf(headers.getFirst("message")));
        }

        @Override
        public void handleException(StompSession session, StompCommand command, StompHeaders headers,
                                    byte[] payload, Throwable exception) {
            errors.add(String.valueOf(exception));
        }
    }
}
