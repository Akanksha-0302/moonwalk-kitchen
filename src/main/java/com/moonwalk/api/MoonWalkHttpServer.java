package com.moonwalk.api;

import com.moonwalk.service.OrderService;
import com.moonwalk.strategy.StrategyRegistry;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class MoonWalkHttpServer implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(MoonWalkHttpServer.class);

    private static final int MAX_BODY_BYTES = 1024 * 1024;

    private final HttpServer server;
    private final ExecutorService httpPool;
    private final ApiRouter router;

    public MoonWalkHttpServer(int port, OrderService orderService, StrategyRegistry strategyRegistry) throws IOException {
        this.router = new ApiRouter(orderService, strategyRegistry);
        this.server = HttpServer.create(new InetSocketAddress(port), 0);
        this.httpPool = Executors.newFixedThreadPool(8);
        this.server.setExecutor(httpPool);
        this.server.createContext("/", this::handleExchange);
    }

    public void start() {
        server.start();
        log.info("Server running at http://localhost:{}", server.getAddress().getPort());
    }

    public int getPort() {
        return server.getAddress().getPort();
    }

    private void handleExchange(HttpExchange exchange) throws IOException {
        byte[] requestBody;
        try (InputStream in = exchange.getRequestBody()) {
            requestBody = in.readNBytes(MAX_BODY_BYTES + 1);
        }
        ApiRouter.ApiResponse response;
        if (requestBody.length > MAX_BODY_BYTES) {
            response = new ApiRouter.ApiResponse(413, "application/json; charset=UTF-8",
                    "{\"error\":\"Request body too large\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } else {
            response = router.handle(
                    exchange.getRequestMethod(),
                    exchange.getRequestURI().getPath(),
                    exchange.getRequestURI().getRawQuery(),
                    requestBody
            );
        }
        exchange.getResponseHeaders().set("Content-Type", response.contentType());
        exchange.sendResponseHeaders(response.statusCode(), response.body().length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(response.body());
        }
    }

    @Override
    public void close() {
        log.info("Stopping HTTP server...");
        server.stop(1);
        httpPool.shutdown();
        try {
            if (!httpPool.awaitTermination(3, TimeUnit.SECONDS)) {
                httpPool.shutdownNow();
            }
        } catch (InterruptedException e) {
            httpPool.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
