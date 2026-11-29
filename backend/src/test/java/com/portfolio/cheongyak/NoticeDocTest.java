package com.portfolio.cheongyak;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class NoticeDocTest {

    @Test
    @DisplayName("일시 실패 — 연결 실패·429·5xx 만. 그 밖은 다시 받아도 같다")
    void isTransient() {
        for (String s : new String[] {"HTTP_ERR", "HTTP_429", "HTTP_500", "HTTP_503"}) {
            assertThat(NoticeDoc.isTransient(s)).as(s).isTrue();
        }
        for (String s : new String[] {"OK", "NO_LINK", "NO_PDF", "HTTP_404", "TOO_BIG", "FETCH_ERR", "PARSE_ERR", "SAVE_ERR", "BAD_URL"}) {
            assertThat(NoticeDoc.isTransient(s)).as(s).isFalse();
        }
        assertThat(NoticeDoc.isTransient(null)).isFalse();
    }
}
