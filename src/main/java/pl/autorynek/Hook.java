package pl.autorynek;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Webhook Discord (w tle, nie blokuje gry). */
public final class Hook {
    private Hook() {}

    private static final HttpClient CLIENT = HttpClient.newHttpClient();
    private static final ExecutorService EX = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "autorynek-webhook");
        t.setDaemon(true);
        return t;
    });

    public static void send(String url, String title, String desc, int color) {
        if (url == null || url.isBlank()) return;
        JsonObject e = new JsonObject();
        e.addProperty("title", title);
        e.addProperty("description", desc.length() > 3800 ? desc.substring(0, 3800) : desc);
        e.addProperty("color", color);
        JsonArray a = new JsonArray();
        a.add(e);
        JsonObject b = new JsonObject();
        b.add("embeds", a);
        String body = b.toString();
        EX.submit(() -> {
            try {
                HttpRequest r = HttpRequest.newBuilder(URI.create(url))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
                CLIENT.send(r, HttpResponse.BodyHandlers.discarding());
                Thread.sleep(400);
            } catch (Exception ignored) {
            }
        });
    }
}
