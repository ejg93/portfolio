package com.portfolio.dto;

/**
 * 서울 측정소 한 곳의 최근 1시간 미세먼지. 실패도 200 본문으로 나가고 ok·reason 으로 가른다.
 * 값·등급이 결측이면 그 필드만 null 이다. 등급은 1 좋음 · 2 보통 · 3 나쁨 · 4 매우나쁨.
 */
public record AirResponse(boolean ok, String reason, String station, String dataTime,
                          Integer pm10, Integer pm25, Integer pm10Grade, Integer pm25Grade) {

    public static AirResponse fail(String reason) {
        return new AirResponse(false, reason, null, null, null, null, null, null);
    }
}
