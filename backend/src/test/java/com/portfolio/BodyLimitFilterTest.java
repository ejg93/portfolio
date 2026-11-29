package com.portfolio;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 컨텍스트 없이 필터만 본다. 길이를 숨긴 본문은 MockMvc 로 못 만든다
class BodyLimitFilterTest {

    private final BodyLimitFilter filter = new BodyLimitFilter();
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    private static MockHttpServletRequest post(byte[] body) {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/cheongyak/judge");
        req.setContent(body);
        return req;
    }

    /** Transfer-Encoding: chunked 처럼 길이를 안 밝힌 요청 */
    private static MockHttpServletRequest undeclared(byte[] body) {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/cheongyak/judge") {
            @Override
            public int getContentLength() {
                return -1;
            }

            @Override
            public long getContentLengthLong() {
                return -1;
            }
        };
        req.setContent(body);
        return req;
    }

    @Test
    @DisplayName("밝힌 길이가 상한을 넘으면 413 이고 컨트롤러로 안 넘긴다")
    void declaredTooBig() throws Exception {
        AtomicReference<Boolean> called = new AtomicReference<>(false);
        filter.doFilter(post(new byte[BodyLimitFilter.MAX_BYTES + 1]), response, (req, res) -> called.set(true));

        assertThat(response.getStatus()).isEqualTo(413);
        assertThat(response.getContentAsString()).contains("\"code\":\"PAYLOAD_TOO_LARGE\"");
        assertThat(response.getContentType()).startsWith("application/json");
        assertThat(called.get()).isFalse();
    }

    @Test
    @DisplayName("길이를 안 밝힌 큰 본문은 읽는 중에 끊는다")
    void undeclaredTooBig() {
        FilterChain readAll = (req, res) -> req.getInputStream().readAllBytes();
        assertThatThrownBy(() -> filter.doFilter(undeclared(new byte[BodyLimitFilter.MAX_BYTES + 1]), response, readAll))
                .isInstanceOf(IOException.class);
    }

    @Test
    @DisplayName("길이를 안 밝힌 큰 본문 — 문자로 읽어도 끊는다")
    void undeclaredTooBigByReader() {
        FilterChain readAll = (req, res) -> req.getReader().transferTo(new java.io.StringWriter());
        byte[] body = "a".repeat(BodyLimitFilter.MAX_BYTES + 1).getBytes();
        assertThatThrownBy(() -> filter.doFilter(undeclared(body), response, readAll)).isInstanceOf(IOException.class);
    }

    @Test
    @DisplayName("상한에 딱 맞는 본문은 통과한다 — 길이를 밝혔든 안 밝혔든")
    void exactLimitPasses() throws Exception {
        AtomicReference<Integer> read = new AtomicReference<>(0);
        FilterChain readAll = (req, res) -> read.set(req.getInputStream().readAllBytes().length);
        filter.doFilter(post(new byte[BodyLimitFilter.MAX_BYTES]), response, readAll);
        assertThat(read.get()).isEqualTo(BodyLimitFilter.MAX_BYTES);
        filter.doFilter(undeclared(new byte[BodyLimitFilter.MAX_BYTES]), new MockHttpServletResponse(), readAll);
        assertThat(read.get()).isEqualTo(BodyLimitFilter.MAX_BYTES);
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("본문 없는 요청과 /api 밖 경로는 그대로 넘긴다")
    void noBodyAndOtherPathsPass() throws Exception {
        AtomicReference<Integer> calls = new AtomicReference<>(0);
        FilterChain count = (req, res) -> calls.set(calls.get() + 1);
        filter.doFilter(new MockHttpServletRequest("GET", "/api/jobs"), response, count);
        filter.doFilter(new MockHttpServletRequest("POST", "/api/cheongyak/collect"), response, count);
        MockHttpServletRequest other = new MockHttpServletRequest("POST", "/elsewhere");
        other.setContent(new byte[BodyLimitFilter.MAX_BYTES + 1]);
        filter.doFilter(other, response, count);
        assertThat(calls.get()).isEqualTo(3);
        assertThat(response.getStatus()).isEqualTo(200);
    }
}
