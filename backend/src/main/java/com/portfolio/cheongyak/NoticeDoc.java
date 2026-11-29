package com.portfolio.cheongyak;

import lombok.Builder;

/**
 * 공고문 PDF 에서 뽑은 값. cheongyak_notice 의 doc_* 컬럼과 1:1(doc_fetched_at 은 저장소가 채운다).
 * status 가 OK 가 아니면 값은 전부 null 이다 — 판정은 그 항목을 「확인 필요」 로 띄운다.
 */
@Builder
public record NoticeDoc(
        String status,
        String remndrArea,
        Boolean remndrHomeless,
        Integer rewinYears,
        String regulation,
        String crspCity,
        Integer crspMonths,
        String resPriArea,
        Integer resPriMonths,
        Integer pointLe60,
        Integer pointLe85,
        Integer pointGt85
) {

    public static final String OK = "OK";
    /** 받아서 뽑았지만 컬럼에 안 들어가 저장 못 함 */
    public static final String SAVE_ERR = "SAVE_ERR";
    /** 공고 주소·리다이렉트가 청약홈 밖이거나, 주소·첨부 헤더가 깨져 요청·해석을 못 함 */
    public static final String BAD_URL = "BAD_URL";
    /** 받는 도중 예상 못 한 예외 */
    public static final String FETCH_ERR = "FETCH_ERR";
    /** 연결·읽기 실패. 상대 사정이라 다음 실행에 다시 받는다 */
    public static final String HTTP_ERR = "HTTP_ERR";
    /** 응답이 크기 상한을 넘어 읽지 않음 */
    public static final String TOO_BIG = "TOO_BIG";

    /** 다시 받으면 될 수 있는 실패인가 — 연결 실패·429·5xx. NoticeRepository 의 DOC_PENDING 과 같은 집합이다 */
    public static boolean isTransient(String status) {
        return status != null && (status.equals(HTTP_ERR) || status.equals("HTTP_429") || status.startsWith("HTTP_5"));
    }

    /** 첨부를 못 받았거나 못 읽은 경우. 값 없이 사유만 남긴다 */
    public static NoticeDoc failed(String status) {
        return NoticeDoc.builder().status(status).build();
    }
}
