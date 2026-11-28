package com.example.hotdeal.support;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/** 소스 사이트 대역 로컬 서버. 테스트에서 실제 사이트를 호출하지 않기 위해 쓴다 (CONVENTIONS.md 2장). */
public final class StubHttpServer implements AutoCloseable {

    private static final int NO_BODY = -1;

    private final HttpServer server;
    private final Map<String, StubResponse> responses = new ConcurrentHashMap<>();
    private final Map<String, AtomicInteger> hits = new ConcurrentHashMap<>();
    private final AtomicBoolean closed = new AtomicBoolean();

    private StubHttpServer(HttpServer server) {
        this.server = server;
    }

    public static StubHttpServer start() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            StubHttpServer stub = new StubHttpServer(server);
            server.createContext("/", stub::handle);
            server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
            server.start();
            return stub;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public String url(String path) {
        return "http://" + server.getAddress().getHostString() + ":" + server.getAddress().getPort() + path;
    }

    public void respond(String path, int status, String body, String contentType) {
        responses.put(path, new StubResponse(status, body, contentType, Duration.ZERO));
    }

    public void respondSlowly(String path, Duration delay) {
        respondSlowly(path, "late", "text/plain", delay);
    }

    /** 정상 응답을 늦게 준다. 요청이 처리되는 동안 다른 서버가 끼어드는 상황을 만들 때 쓴다. */
    public void respondSlowly(String path, String body, String contentType, Duration delay) {
        responses.put(path, new StubResponse(200, body, contentType, delay));
    }

    public int hits(String path) {
        AtomicInteger count = hits.get(path);
        return count == null ? 0 : count.get();
    }

    private void handle(HttpExchange exchange) throws IOException {
        // 누락 복구 페이지는 쿼리만 다르므로(?page=2) 쿼리까지 포함해 구분한다
        String query = exchange.getRequestURI().getRawQuery();
        String path = exchange.getRequestURI().getRawPath() + (query == null ? "" : "?" + query);
        hits.computeIfAbsent(path, p -> new AtomicInteger()).incrementAndGet();
        StubResponse response = responses.getOrDefault(path, new StubResponse(404, "", "text/plain", Duration.ZERO));
        sleep(response.delay());
        byte[] body = response.body().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", response.contentType());
        exchange.sendResponseHeaders(response.status(), body.length == 0 ? NO_BODY : body.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(body);
        }
    }

    private static void sleep(Duration delay) {
        try {
            Thread.sleep(delay);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            server.stop(0);
        }
    }

    private record StubResponse(int status, String body, String contentType, Duration delay) {
    }
}
