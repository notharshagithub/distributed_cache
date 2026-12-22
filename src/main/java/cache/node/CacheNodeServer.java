package cache.node;

import cache.eviction.LRUEvictionPolicy;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

/**
 * Serves one node over HTTP: {@code GET|PUT|DELETE /entry?key=k} and {@code GET /keys}.
 * It has no authentication, so it belongs on a private network only.
 */
public final class CacheNodeServer implements AutoCloseable {

    private final HttpServer server;
    private final ExecutorService executor = Executors.newFixedThreadPool(8);

    public CacheNodeServer(int port, CacheNode<String, String> node) throws IOException {
        server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/entry", exchange -> entry(exchange, node));
        server.createContext("/keys", exchange -> respond(exchange, 200, node.keys().stream()
                .map(k -> URLEncoder.encode(k, StandardCharsets.UTF_8))
                .collect(Collectors.joining("\n"))));
        server.setExecutor(executor);
        server.start();
    }

    public int port() { return server.getAddress().getPort(); }

    private static void entry(HttpExchange exchange, CacheNode<String, String> node) throws IOException {
        String query = exchange.getRequestURI().getRawQuery();
        if (query == null || !query.startsWith("key=")) {
            respond(exchange, 400, "missing key");
            return;
        }
        String key = URLDecoder.decode(query.substring(4), StandardCharsets.UTF_8);
        switch (exchange.getRequestMethod()) {
            case "GET" -> {
                var value = node.get(key);
                respond(exchange, value.isPresent() ? 200 : 404, value.orElse(""));
            }
            case "PUT" -> {
                node.put(key, new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                respond(exchange, 200, "");
            }
            case "DELETE" -> {
                node.remove(key);
                respond(exchange, 200, "");
            }
            default -> respond(exchange, 405, "method not allowed");
        }
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    @Override
    public void close() {
        server.stop(0);
        executor.shutdown();
    }

    /** Args: port [capacity] [ttlSeconds] */
    public static void main(String[] args) throws IOException {
        int port = Integer.parseInt(args[0]);
        int capacity = args.length > 1 ? Integer.parseInt(args[1]) : 10_000;
        long ttlMillis = args.length > 2 ? Long.parseLong(args[2]) * 1000 : 0;
        new CacheNodeServer(port, new LocalCacheNode<>("node-" + port, capacity,
                new LRUEvictionPolicy<>(capacity), ttlMillis, System::currentTimeMillis));
        System.out.println("Cache node listening on port " + port);
    }
}
