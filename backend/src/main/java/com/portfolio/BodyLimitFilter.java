package com.portfolio;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * 요청 본문의 크기 상한.
 * 길이를 밝힌 요청은 읽기 전에 413 으로 돌려보내고, 안 밝힌 요청은 읽은 바이트를 세다가 상한에서 끊는다.
 * 경로를 가리지 않는다 — MVC 는 인코딩·;매개변수를 푼 경로로 맞춰서 날것 URI 로 거르면 비켜 간다.
 * 폼 본문을 통째로 읽는 FormContentFilter 보다 먼저 돌아야 해서 맨 앞에 선다
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class BodyLimitFilter extends OncePerRequestFilter {

    static final int MAX_BYTES = 256 * 1024;

    private static final String TOO_LARGE = "{\"code\":\"PAYLOAD_TOO_LARGE\",\"message\":\"요청 본문이 256KB 를 넘는다\"}";
    private static final String MULTIPART = "{\"code\":\"UNSUPPORTED_MEDIA_TYPE\",\"message\":\"multipart 본문은 받지 않는다\"}";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String type = request.getContentType();
        // 서블릿 컨테이너가 multipart 를 원본 스트림에서 직접 읽어 계수 래퍼를 안 거친다. 받는 엔드포인트도 없다
        if (type != null && type.toLowerCase(Locale.ROOT).startsWith("multipart/")) {
            reject(response, HttpServletResponse.SC_UNSUPPORTED_MEDIA_TYPE, MULTIPART);
            return;
        }
        if (request.getContentLengthLong() > MAX_BYTES) {
            reject(response, HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE, TOO_LARGE);
            return;
        }
        chain.doFilter(new Limited(request), response);
    }

    private static void reject(HttpServletResponse response, int status, String body) throws IOException {
        response.setStatus(status);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("application/json");
        response.getWriter().write(body);
    }

    /** 본문을 어느 쪽으로 읽든 같은 계수 스트림을 거치게 한다 */
    private static final class Limited extends HttpServletRequestWrapper {

        private ServletInputStream stream;
        private BufferedReader reader;

        Limited(HttpServletRequest request) {
            super(request);
        }

        @Override
        public ServletInputStream getInputStream() throws IOException {
            if (stream == null) {
                stream = new Counting(super.getInputStream());
            }
            return stream;
        }

        @Override
        public BufferedReader getReader() throws IOException {
            if (reader == null) {
                String enc = getCharacterEncoding();
                Charset charset = enc == null ? StandardCharsets.UTF_8 : Charset.forName(enc);
                reader = new BufferedReader(new InputStreamReader(getInputStream(), charset));
            }
            return reader;
        }
    }

    private static final class Counting extends ServletInputStream {

        private final ServletInputStream in;
        private long count;

        Counting(ServletInputStream in) {
            this.in = in;
        }

        @Override
        public int read() throws IOException {
            int b = in.read();
            if (b >= 0) {
                add(1);
            }
            return b;
        }

        @Override
        public int read(byte[] buf, int off, int len) throws IOException {
            int n = in.read(buf, off, len);
            if (n > 0) {
                add(n);
            }
            return n;
        }

        @Override
        public boolean isFinished() {
            return in.isFinished();
        }

        @Override
        public boolean isReady() {
            return in.isReady();
        }

        @Override
        public void setReadListener(ReadListener listener) {
            in.setReadListener(listener);
        }

        @Override
        public void close() throws IOException {
            in.close();
        }

        private void add(int n) throws IOException {
            count += n;
            if (count > MAX_BYTES) {
                throw new IOException("요청 본문이 상한을 넘었다");
            }
        }
    }
}
