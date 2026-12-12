package dev.lyricsky.media;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.lyricsky.core.Lyrics;
import dev.lyricsky.core.TrackInfo;
import net.fabricmc.loader.api.FabricLoader;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Lädt synchronisierte Lyrics von lrclib.net (kostenlos, ohne Account) und cached sie auf der Platte. */
public final class LyricsFetcher {
    private static final String API = "https://lrclib.net/api/";
    private static final long NOT_FOUND_RETRY_MS = 3L * 24 * 3600 * 1000;

    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "LyricSky-Fetch");
        t.setDaemon(true);
        return t;
    });
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(6))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private final Path cacheDir = FabricLoader.getInstance().getConfigDir().resolve("lyricsky").resolve("cache");

    public CompletableFuture<Lyrics> fetch(TrackInfo t) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return load(t);
            } catch (Exception e) {
                return null;
            }
        }, EXEC);
    }

    private Lyrics load(TrackInfo t) throws Exception {
        Files.createDirectories(cacheDir);
        String name = sha1(t.key());
        Path hit = cacheDir.resolve(name + ".lrc");
        Path miss = cacheDir.resolve(name + ".none");
        if (Files.exists(hit)) {
            Lyrics ly = Lyrics.parseLrc(Files.readString(hit));
            if (ly != null) return ly;
        }
        if (Files.exists(miss)) {
            FileTime ft = Files.getLastModifiedTime(miss);
            if (System.currentTimeMillis() - ft.toMillis() < NOT_FOUND_RETRY_MS) return null;
        }

        String synced = null;
        boolean reachable = true;
        String artist = t.artist() == null ? "" : t.artist();
        String title = t.title() == null ? "" : t.title();

        // 1) exakter Treffer (benötigt Album + Dauer)
        if (t.durMs() > 0 && t.album() != null && !t.album().isBlank()) {
            String url = API + "get?track_name=" + enc(title) + "&artist_name=" + enc(artist)
                    + "&album_name=" + enc(t.album()) + "&duration=" + Math.round(t.durMs() / 1000.0);
            String body = get(url);
            if (body == null) reachable = false;
            else synced = syncedOf(parseObject(body));
        }
        // 2) Suche mit bereinigtem Titel
        if (synced == null && reachable) {
            String url = API + "search?track_name=" + enc(cleanTitle(title)) + "&artist_name=" + enc(firstArtist(artist));
            synced = bestOf(get(url), t.durMs());
        }
        // 3) freie Suche
        if (synced == null && reachable) {
            String url = API + "search?q=" + enc(firstArtist(artist) + " " + cleanTitle(title));
            synced = bestOf(get(url), t.durMs());
        }

        Lyrics ly = Lyrics.parseLrc(synced);
        if (ly != null) {
            Files.writeString(hit, synced);
        } else if (reachable) {
            Files.writeString(miss, "none");
        }
        return ly;
    }

    // ------------------------------------------------------------------ HTTP

    /** Gibt den Body bei 200 zurück, "" bei 404, null bei Netzwerkfehlern. */
    private static String get(String url) {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(8))
                    .header("User-Agent", "LyricSky/1.0 (Minecraft Fabric mod)")
                    .GET().build();
            HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (res.statusCode() == 200) return res.body();
            return res.statusCode() == 404 ? "" : null;
        } catch (Exception e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ JSON

    private static JsonObject parseObject(String body) {
        try {
            JsonElement e = JsonParser.parseString(body);
            return e.isJsonObject() ? e.getAsJsonObject() : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static String syncedOf(JsonObject o) {
        if (o == null || !o.has("syncedLyrics") || o.get("syncedLyrics").isJsonNull()) return null;
        String s = o.get("syncedLyrics").getAsString();
        return s.isBlank() ? null : s;
    }

    private static String bestOf(String body, long durMs) {
        if (body == null || body.isEmpty()) return null;
        try {
            JsonElement e = JsonParser.parseString(body);
            if (!e.isJsonArray()) return null;
            JsonArray arr = e.getAsJsonArray();
            String best = null;
            double bestDiff = Double.MAX_VALUE;
            for (JsonElement el : arr) {
                if (!el.isJsonObject()) continue;
                JsonObject o = el.getAsJsonObject();
                String s = syncedOf(o);
                if (s == null) continue;
                double diff = 0;
                if (durMs > 0 && o.has("duration") && !o.get("duration").isJsonNull()) {
                    diff = Math.abs(o.get("duration").getAsDouble() - durMs / 1000.0);
                }
                if (diff < bestDiff) {
                    bestDiff = diff;
                    best = s;
                }
            }
            // Dauerabweichung > 8 s = sehr wahrscheinlich ein anderer Song/Remix
            return (durMs > 0 && bestDiff > 8) ? null : best;
        } catch (Exception ex) {
            return null;
        }
    }

    // ----------------------------------------------------------------- Helfer

    private static String enc(String s) {
        return URLEncoder.encode(s == null ? "" : s, StandardCharsets.UTF_8);
    }

    static String cleanTitle(String title) {
        String t = title == null ? "" : title;
        t = t.replaceAll("\\s*[\\(\\[][^\\)\\]]*[\\)\\]]", ""); // (feat. X), [Remix] ...
        int dash = t.indexOf(" - ");
        if (dash > 0) t = t.substring(0, dash);              // " - Remastered 2011"
        return t.trim();
    }

    static String firstArtist(String artist) {
        String a = artist == null ? "" : artist;
        int cut = a.length();
        for (String sep : new String[]{",", " & ", ";", " feat.", " ft."}) {
            int i = a.indexOf(sep);
            if (i > 0) cut = Math.min(cut, i);
        }
        return a.substring(0, cut).trim();
    }

    private static String sha1(String s) throws Exception {
        byte[] d = MessageDigest.getInstance("SHA-1").digest(s.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : d) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
