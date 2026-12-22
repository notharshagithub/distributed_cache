package cache.node;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * Client for a {@link CacheNodeServer}. Network failures surface as
 * {@link UncheckedIOException} so the coordinator can fail over.
 */
public final class RemoteCacheNode implements CacheNode<String, String> {

    private static final Duration TIMEOUT = Duration.ofMillis(500);

    private final String address;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();

    /** @param address host:port, also used as the node id */
    public RemoteCacheNode(String address) {
        this.address = address;
    }

    @Override
    public Optional<String> get(String key) {
        var response = send(entry(key).GET());
        return response.statusCode() == 200 ? Optional.of(response.body()) : Optional.empty();
    }

    @Override
    public void put(String key, String value) {
        send(entry(key).PUT(HttpRequest.BodyPublishers.ofString(value)));
    }

    @Override public void remove(String key) { send(entry(key).DELETE()); }

    @Override public boolean containsKey(String key) { return get(key).isPresent(); }

    @Override
    public List<String> keys() {
        String body = send(request("/keys").GET()).body();
        return body.lines().map(k -> URLDecoder.decode(k, StandardCharsets.UTF_8)).toList();
    }

    @Override public int size() { return keys().size(); }

    @Override public String getNodeId() { return address; }

    private HttpRequest.Builder entry(String key) {
        return request("/entry?key=" + URLEncoder.encode(key, StandardCharsets.UTF_8));
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://" + address + path)).timeout(TIMEOUT);
    }

    private HttpResponse<String> send(HttpRequest.Builder request) {
        try {
            var response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 400 && response.statusCode() != 404)
                throw new IOException("HTTP " + response.statusCode() + " from " + address);
            return response;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while calling " + address, e);
        }
    }
}
