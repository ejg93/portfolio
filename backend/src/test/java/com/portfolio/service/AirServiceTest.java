package com.portfolio.service;

import com.portfolio.dto.AirResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

// 서비스를 진짜로 돌리고 에어코리아만 가짜 서버로 바꿔, 응답 읽기·캐시·실패 처리를 본다
class AirServiceTest {

    private static final String PATH = "/getMsrstnAcctoRltmMesureDnsty";
    // 2026-11-29 실측 응답에서 키와 무관한 칸을 뺀 것
    private static final String OK_ROW = """
            {"pm25Grade1h":"1","pm10Value24":"21","pm10Grade1h":"1","pm10Value":"19","pm25Flag":null,\
            "pm25Value":"12","mangName":"도시대기","stationName":"중구","stationCode":"111121","pm10Flag":null,\
            "pm25Value24":"16","pm25Grade":"2","dataTime":"2026-11-29 17:00","pm10Grade":"1"}""";
    // 통신장애 시각의 결측 표기 — "-"·null·"" 가 섞인다
    private static final String MISSING_ROW = """
            {"pm25Grade1h":null,"pm10Grade1h":"","pm10Value":"-","pm25Value":null,"pm10Flag":"통신장애",\
            "pm25Flag":"통신장애","stationName":"중구","stationCode":"111121","pm25Grade":"","pm10Grade":"-",\
            "dataTime":"2026-11-29 18:00"}""";
    private static final String OK_BODY = body(OK_ROW);
    private static final String KEY_ERROR_XML = """
            <OpenAPI_ServiceResponse>
                <cmmMsgHeader>
                    <errMsg>SERVICE ERROR</errMsg>
                    <returnAuthMsg>SERVICE_KEY_IS_NOT_REGISTERED_ERROR</returnAuthMsg>
                    <returnReasonCode>30</returnReasonCode>
                </cmmMsgHeader>
            </OpenAPI_ServiceResponse>""";

    private StubServer stub;
    private AirService service;
    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-11-29T08:30:00Z"));
    // 같은 경로를 두 번 on 하면 StubServer 가 예외를 낸다. 응답은 이 칸을 바꿔 갈아끼운다
    private final AtomicReference<Object[]> answer = new AtomicReference<>(new Object[]{200, OK_BODY});

    @BeforeEach
    void setUp() throws Exception {
        stub = new StubServer();
        stub.on(PATH, q -> answer.get());
        service = new AirService();
        ReflectionTestUtils.setField(service, "serviceKey", "test-key");
        ReflectionTestUtils.setField(service, "baseUrl", stub.url());
        ReflectionTestUtils.setField(service, "station", "중구");
        ReflectionTestUtils.setField(service, "clock", (InstantSource) now::get);
    }

    @AfterEach
    void tearDown() {
        stub.close();
    }

    @Test
    @DisplayName("정상 JSON 의 문자열 값을 숫자로 읽고 1시간 등급을 싣는다")
    void ok() {
        AirResponse r = service.current();

        assertThat(r.ok()).isTrue();
        assertThat(r.reason()).isNull();
        assertThat(r.station()).isEqualTo("중구");
        assertThat(r.dataTime()).isEqualTo("2026-11-29 17:00");
        assertThat(r.pm10()).isEqualTo(19);
        assertThat(r.pm25()).isEqualTo(12);
        // 24시간 등급(pm25Grade "2")이 아니라 1시간 등급(pm25Grade1h "1")이다
        assertThat(r.pm10Grade()).isEqualTo(1);
        assertThat(r.pm25Grade()).isEqualTo(1);
        // 측정소 이름은 UTF-8 로 한 번 인코딩해 보낸다
        assertThat(stub.requests()).singleElement().satisfies(call -> assertThat(call)
                .contains("stationName=%EC%A4%91%EA%B5%AC", "serviceKey=test-key", "returnType=json", "ver=1.4",
                        "numOfRows=3"));
    }

    @Test
    @DisplayName("키가 비면 부르지 않고 KEY_NOT_SET 이다")
    void keyNotSet() {
        ReflectionTestUtils.setField(service, "serviceKey", "");

        AirResponse r = service.current();

        assertThat(r.ok()).isFalse();
        assertThat(r.reason()).isEqualTo("KEY_NOT_SET");
        assertThat(stub.requests()).isEmpty();
    }

    @Test
    @DisplayName("200 에 XML 키 오류가 오면 UPSTREAM_ERROR 다")
    void xmlKeyError() {
        answer.set(new Object[]{200, KEY_ERROR_XML});

        AirResponse r = service.current();

        assertThat(r.ok()).isFalse();
        assertThat(r.reason()).isEqualTo("UPSTREAM_ERROR");
    }

    @Test
    @DisplayName("1시간 안 두 번째 요청은 캐시로 답한다")
    void cachedWithinTtl() {
        service.current();
        now.set(now.get().plus(Duration.ofMinutes(59)));

        AirResponse r = service.current();

        assertThat(r.ok()).isTrue();
        assertThat(stub.requests()).hasSize(1);
    }

    @Test
    @DisplayName("1시간 뒤 실패면 남은 캐시, 6시간 뒤 실패면 UPSTREAM_ERROR")
    void staleThenFail() {
        service.current();
        answer.set(new Object[]{500, "점검 중"});

        now.set(now.get().plus(Duration.ofMinutes(61)));
        AirResponse stale = service.current();
        assertThat(stale.ok()).isTrue();
        assertThat(stale.pm25()).isEqualTo(12);

        now.set(now.get().plus(Duration.ofHours(5)));
        AirResponse gone = service.current();
        assertThat(gone.ok()).isFalse();
        assertThat(gone.reason()).isEqualTo("UPSTREAM_ERROR");
        assertThat(stub.requests()).hasSize(3);
    }

    @Test
    @DisplayName("실패한 뒤 10분 안에는 다시 부르지 않고, 10분이 지나면 다시 부른다")
    void backoffAfterFailure() {
        answer.set(new Object[]{200, KEY_ERROR_XML});
        service.current();
        now.set(now.get().plus(Duration.ofMinutes(9)));
        service.current();
        assertThat(stub.requests()).hasSize(1);

        answer.set(new Object[]{200, OK_BODY});
        now.set(now.get().plus(Duration.ofMinutes(2)));
        assertThat(service.current().ok()).isTrue();
        assertThat(stub.requests()).hasSize(2);
    }

    @Test
    @DisplayName("최신 행이 결측이면 값이 있는 다음 행을 쓴다")
    void skipsMissingRow() {
        answer.set(new Object[]{200, body(MISSING_ROW, OK_ROW)});

        AirResponse r = service.current();

        assertThat(r.ok()).isTrue();
        assertThat(r.dataTime()).isEqualTo("2026-11-29 17:00");
        assertThat(r.pm25()).isEqualTo(12);
    }

    @Test
    @DisplayName("모든 행이 결측이면 UPSTREAM_ERROR 다")
    void allRowsMissing() {
        answer.set(new Object[]{200, body(MISSING_ROW)});

        assertThat(service.current().reason()).isEqualTo("UPSTREAM_ERROR");
    }

    @Test
    @DisplayName("한 값만 결측이면 그 값과 등급만 null 이다")
    void oneValueMissing() {
        answer.set(new Object[]{200, body(OK_ROW.replace("\"pm10Value\":\"19\"", "\"pm10Value\":\"-\"")
                .replace("\"pm10Grade1h\":\"1\"", "\"pm10Grade1h\":\"\""))});

        AirResponse r = service.current();

        assertThat(r.ok()).isTrue();
        assertThat(r.pm10()).isNull();
        assertThat(r.pm10Grade()).isNull();
        assertThat(r.pm25()).isEqualTo(12);
    }

    @Test
    @DisplayName("모르는 측정소 이름(00 + 빈 배열)은 UPSTREAM_ERROR 다")
    void emptyItems() {
        answer.set(new Object[]{200, body()});

        assertThat(service.current().reason()).isEqualTo("UPSTREAM_ERROR");
    }

    @Test
    @DisplayName("헤더 뒤 본문이 멈추면 시간 상한에서 끊고 UPSTREAM_ERROR 다")
    void bodyStall() throws Exception {
        try (StubServer stall = new StubServer()) {
            stall.onStall(PATH);
            ReflectionTestUtils.setField(service, "baseUrl", stall.url());
            ReflectionTestUtils.setField(service, "bodyTimeout", Duration.ofMillis(500));

            AirResponse r = assertTimeoutPreemptively(Duration.ofSeconds(5), service::current);

            assertThat(r.reason()).isEqualTo("UPSTREAM_ERROR");
        }
    }

    private static String body(String... rows) {
        return "{\"response\":{\"body\":{\"totalCount\":" + rows.length + ",\"items\":[" + String.join(",", rows)
                + "],\"pageNo\":1,\"numOfRows\":3},\"header\":{\"resultMsg\":\"NORMAL_CODE\",\"resultCode\":\"00\"}}}";
    }
}
