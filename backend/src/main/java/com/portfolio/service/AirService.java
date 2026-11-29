package com.portfolio.service;

import com.portfolio.cheongyak.TimedHttp;
import com.portfolio.dto.AirResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 한국환경공단 에어코리아 측정소별 실시간 측정정보(data.go.kr 15073861).
 * 측정소 한 곳의 최근 1시간 값을 1시간 캐시한다. 키는 청약홈과 같은 data.go.kr 키(Decoding)를 한 번 URL 인코딩한다.
 * 예외를 던지지 않는다 — 위젯이 모든 화면에 떠서 4xx·5xx 가 화면과 e2e 를 깬다.
 */
@Slf4j
@Service
public class AirService {

    private static final String OP = "getMsrstnAcctoRltmMesureDnsty";
    // 1.0 PM2.5 · 1.3 1시간 등급 · 1.4 응답에 측정소명·코드. 앞 버전 필드도 같이 온다
    private static final String VER = "1.4";
    // 최신 행이 통신장애·점검으로 비어 있으면 그 앞 시각 행을 쓴다
    private static final String ROWS = "3";
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration FRESH = Duration.ofHours(1);
    private static final Duration STALE = Duration.ofHours(6);
    // 실패한 뒤 이 시간 안에는 다시 안 부른다. 키 오류가 이어지면 화면 요청마다 하루 한도가 샌다
    private static final Duration RETRY_AFTER_FAIL = Duration.ofMinutes(10);
    private static final Pattern REASON = Pattern.compile("<returnReasonCode>\\s*(\\w+)\\s*</returnReasonCode>");
    private static final Pattern DIGITS = Pattern.compile("\\d+");

    @Value("${data.go.kr.key:}")
    private String serviceKey;

    // 테스트가 가짜 서버로 갈아끼운다
    @Value("${air.base-url:https://apis.data.go.kr/B552584/ArpltnInforInqireSvc}")
    private String baseUrl;

    @Value("${air.station:중구}")
    private String station;

    // 테스트가 시각을 갈아끼운다. final 이면 ReflectionTestUtils 로 못 바꾼다
    private InstantSource clock = InstantSource.system();

    // 헤더 뒤에 본문이 멈춰도 이 안에 끝낸다. 잠금을 쥔 채 기다리면 모든 요청 스레드가 선다. 테스트가 줄인다
    private Duration bodyTimeout = Duration.ofSeconds(15);

    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build();
    private final AtomicReference<Cached> cache = new AtomicReference<>();
    private final AtomicReference<Instant> lastFailure = new AtomicReference<>();
    private final Object lock = new Object();

    public AirResponse current() {
        if (serviceKey == null || serviceKey.isBlank()) {
            return AirResponse.fail("KEY_NOT_SET");
        }
        Cached hit = cache.get();
        if (within(hit, FRESH, clock.instant())) {
            return hit.body();
        }
        // 만료 순간 동시에 온 요청이 다 같이 부르지 않게 갱신만 잠근다
        synchronized (lock) {
            Instant now = clock.instant();
            hit = cache.get();
            if (within(hit, FRESH, now)) {
                return hit.body();
            }
            Instant failed = lastFailure.get();
            if (failed == null || !failed.plus(RETRY_AFTER_FAIL).isAfter(now)) {
                AirResponse fresh = fetchSafely();
                if (fresh != null) {
                    cache.set(new Cached(fresh, now));
                    lastFailure.set(null);
                    return fresh;
                }
                lastFailure.set(now);
            }
            return within(hit, STALE, now) ? hit.body() : AirResponse.fail("UPSTREAM_ERROR");
        }
    }

    private record Cached(AirResponse body, Instant at) {
    }

    private static boolean within(Cached c, Duration ttl, Instant now) {
        return c != null && c.at().plus(ttl).isAfter(now);
    }

    private AirResponse fetchSafely() {
        try {
            return fetch();
        } catch (RuntimeException e) {
            log.warn("에어코리아 API 처리 실패 - {}", e.getClass().getSimpleName());
            return null;
        }
    }

    // 성공이면 응답, 아니면 null. 이유는 로그로만 남긴다
    private AirResponse fetch() {
        Map<String, String> q = new LinkedHashMap<>();
        q.put("serviceKey", serviceKey);
        q.put("returnType", "json");
        q.put("numOfRows", ROWS);
        q.put("pageNo", "1");
        q.put("stationName", station);
        q.put("dataTerm", "DAILY");
        q.put("ver", VER);
        String query = q.entrySet().stream()
                .map(e -> enc(e.getKey()) + "=" + enc(e.getValue()))
                .collect(Collectors.joining("&"));
        HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + "/" + OP + "?" + query))
                .timeout(READ_TIMEOUT).header("Accept", "application/json").GET().build();
        HttpResponse<String> res;
        try {
            res = TimedHttp.send(httpClient, req, HttpResponse.BodyHandlers.ofString(), bodyTimeout);
        } catch (IOException e) {
            // 메시지에 URL(키 포함)이 섞일 수 있어 이름만 남긴다
            log.warn("에어코리아 API 연결 실패 - {}", e.getClass().getSimpleName());
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
        if (res.statusCode() != 200) {
            log.warn("에어코리아 API - HTTP {}", res.statusCode());
            return null;
        }
        JsonNode root;
        try {
            root = mapper.readTree(res.body());
        } catch (JacksonException e) {
            // 키·한도 오류는 200 에 XML(OpenAPI_ServiceResponse)로 온다. 점검 안내 HTML 도 여기로 떨어진다
            log.warn("에어코리아 API 200 인데 본문이 JSON 이 아니다 - reason={} {}자",
                    reasonCode(res.body()), res.body().length());
            return null;
        }
        JsonNode header = root.path("response").path("header");
        String code = header.path("resultCode").asString("");
        if (!"00".equals(code)) {
            log.warn("에어코리아 API resultCode={} resultMsg={}", code, header.path("resultMsg").asString(""));
            return null;
        }
        // 모르는 측정소 이름에도 00 에 빈 배열로 답한다
        JsonNode item = null;
        for (JsonNode row : root.path("response").path("body").path("items")) {
            if (number(row.path("pm10Value")) != null || number(row.path("pm25Value")) != null) {
                item = row;
                break;
            }
        }
        if (item == null) {
            log.warn("에어코리아 API 측정소 {} 최근 행에 값이 없다", station);
            return null;
        }
        String name = text(item.path("stationName"));
        return new AirResponse(true, null, name == null ? station : name, text(item.path("dataTime")),
                number(item.path("pm10Value")), number(item.path("pm25Value")),
                grade(item.path("pm10Grade1h")), grade(item.path("pm25Grade1h")));
    }

    // 값은 문자열로 온다("19"). 결측은 "-"·null·"" 이다
    private static Integer number(JsonNode n) {
        String s = text(n);
        return s != null && DIGITS.matcher(s).matches() ? Integer.valueOf(s) : null;
    }

    private static Integer grade(JsonNode n) {
        Integer g = number(n);
        return g != null && g >= 1 && g <= 4 ? g : null;
    }

    private static String text(JsonNode n) {
        if (n.isMissingNode() || n.isNull()) {
            return null;
        }
        String s = n.asString("").trim();
        return s.isEmpty() ? null : s;
    }

    private static String reasonCode(String body) {
        Matcher m = REASON.matcher(body);
        return m.find() ? m.group(1) : "-";
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}
