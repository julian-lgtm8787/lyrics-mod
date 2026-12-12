package dev.lyricsky.core;

import java.util.Locale;

/** Unveränderlicher Schnappschuss des aktuell laufenden Songs. */
public record TrackInfo(String app, String title, String artist, String album,
                        long posMs, long durMs, long updMs, boolean playing) {

    /** Eindeutiger Schlüssel für Cache und Track-Wechsel. */
    public String key() {
        return (artist + "|" + title).toLowerCase(Locale.ROOT).trim();
    }

    public boolean isSpotify() {
        return app != null && app.toLowerCase(Locale.ROOT).contains("spotify");
    }

    public boolean isUsable() {
        return title != null && !title.isBlank();
    }

    /** Geschätzte Wiedergabeposition zum Zeitpunkt {@code nowMs} (Wanduhr, ms). */
    public long positionAt(long nowMs) {
        long p = posMs;
        if (playing && updMs > 0) {
            p += Math.max(0, nowMs - updMs);
        }
        if (durMs > 0 && p > durMs) p = durMs;
        return Math.max(0, p);
    }
}
