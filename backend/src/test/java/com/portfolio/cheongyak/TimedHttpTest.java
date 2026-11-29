package com.portfolio.cheongyak;

import com.portfolio.service.StubServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 헤더는 왔는데 본문이 멈춘 응답. HttpRequest.timeout 은 헤더까지만 잰다
class TimedHttpTest {

    private static final Duration LIMIT = Duration.ofMillis(500);

    private final HttpClient http = HttpClient.newHttpClient();
    private StubServer stub;

    @BeforeEach
    void setUp() throws Exception {
        stub = new StubServer();
        stub.onStall("/stall");
        stub.on("/ok", q -> new Object[]{200, "{\"a\":1}"});
    }

    @AfterEach
    void tearDown() {
        stub.close();
    }

    private HttpRequest req(String path) {
        return HttpRequest.newBuilder(URI.create(stub.url() + path)).GET().build();
    }

    @Test
    @Timeout(10)
    @DisplayName("send — 본문이 상한 안에 안 끝나면 HttpTimeoutException")
    void bodyStallTimesOut() {
        assertThatThrownBy(() -> TimedHttp.send(http, req("/stall"), HttpResponse.BodyHandlers.ofString(), LIMIT))
                .isInstanceOf(HttpTimeoutException.class);
    }

    @Test
    @Timeout(10)
    @DisplayName("send — 제때 온 응답은 그대로 돌려준다")
    void normalResponse() throws Exception {
        HttpResponse<String> res = TimedHttp.send(http, req("/ok"), HttpResponse.BodyHandlers.ofString(), LIMIT);
        assertThat(res.statusCode()).isEqualTo(200);
        assertThat(res.body()).isEqualTo("{\"a\":1}");
    }

    @Test
    @Timeout(10)
    @DisplayName("readWithin — 읽다가 멈추면 스트림을 닫아 끊고 HttpTimeoutException")
    void readStallTimesOut() throws Exception {
        HttpResponse<InputStream> res = http.send(req("/stall"), HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = res.body()) {
            assertThatThrownBy(() -> TimedHttp.readWithin(in, LIMIT, InputStream::readAllBytes))
                    .isInstanceOf(HttpTimeoutException.class);
        }
    }

    @Test
    @Timeout(10)
    @DisplayName("readWithin — 제때 읽으면 읽은 값을 돌려준다")
    void readNormal() throws Exception {
        HttpResponse<InputStream> res = http.send(req("/ok"), HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = res.body()) {
            assertThat(new String(TimedHttp.readWithin(in, LIMIT, InputStream::readAllBytes))).isEqualTo("{\"a\":1}");
        }
    }
}
