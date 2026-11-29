package com.portfolio.cheongyak;

import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 응답 본문까지 덮는 시간 상한. HttpRequest.timeout 은 응답 헤더가 올 때까지만 잰다 —
 * 헤더 뒤에 본문이 멈추면 끝없이 기다리고, 수집은 작업 스레드가 하나라 그대로 선다.
 */
public final class TimedHttp {

    /** 본문을 읽는 일. 읽은 값을 돌려준다 */
    interface Reader<T> {
        T read(InputStream in) throws IOException;
    }

    private TimedHttp() {
    }

    /** 헤더부터 본문 끝까지 limit 안에 못 받으면 요청을 취소하고 HttpTimeoutException */
    public static <T> HttpResponse<T> send(HttpClient client, HttpRequest req, HttpResponse.BodyHandler<T> handler, Duration limit)
            throws IOException, InterruptedException {
        CompletableFuture<HttpResponse<T>> f = client.sendAsync(req, handler);
        try {
            return f.get(limit.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            f.cancel(true);
            throw new HttpTimeoutException("응답이 " + limit.toSeconds() + "초 안에 끝나지 않았다");
        } catch (InterruptedException e) {
            f.cancel(true);
            throw e;
        } catch (ExecutionException e) {
            if (e.getCause() instanceof IOException io) {
                throw io;
            }
            throw new IOException(e.getCause());
        }
    }

    /** limit 이 지나면 in 을 닫아 읽기를 끊고 HttpTimeoutException */
    static <T> T readWithin(InputStream in, Duration limit, Reader<T> reader) throws IOException {
        AtomicBoolean expired = new AtomicBoolean();
        CompletableFuture<Void> watchdog = CompletableFuture.runAsync(() -> {
            expired.set(true);
            try {
                in.close();
            } catch (IOException ignored) {
                // 닫다가 난 오류는 읽는 쪽이 받는다
            }
        }, CompletableFuture.delayedExecutor(limit.toMillis(), TimeUnit.MILLISECONDS));
        try {
            return reader.read(in);
        } catch (IOException e) {
            if (expired.get()) {
                throw new HttpTimeoutException("본문이 " + limit.toSeconds() + "초 안에 끝나지 않았다");
            }
            throw e;
        } finally {
            watchdog.cancel(false);
        }
    }
}
