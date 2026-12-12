package dev.lyricsky;

import dev.lyricsky.config.LyricConfig;
import dev.lyricsky.core.Lyrics;
import dev.lyricsky.core.TrackInfo;
import dev.lyricsky.media.LyricsFetcher;
import dev.lyricsky.media.MediaPoller;

/** Hält den aktuellen Song und die geladenen Lyrics. Wird einmal pro Tick aktualisiert. */
public final class LyricState {
    public enum Status { NONE, LOADING, FOUND }

    public final LyricConfig config;
    private final MediaPoller poller = new MediaPoller();
    private final LyricsFetcher fetcher = new LyricsFetcher();

    private volatile TrackInfo track;
    private volatile Lyrics lyrics;
    private volatile String lyricsKey = "";
    private volatile Status status = Status.NONE;

    public LyricState(LyricConfig config) {
        this.config = config;
        Runtime.getRuntime().addShutdownHook(new Thread(poller::stop));
    }

    public TrackInfo track() { return track; }
    public Lyrics lyrics() { return lyrics; }
    public String lyricsKey() { return lyricsKey; }
    public Status status() { return status; }

    public void tick() {
        if (!config.enabled) {
            // Ausgeschaltet = kein Hintergrundprozess, null Last
            poller.stop();
            track = null;
            return;
        }
        poller.start();

        TrackInfo t = poller.latest();
        if (t != null && (!t.isUsable() || (config.onlySpotify && !t.isSpotify()))) t = null;
        track = t;

        String key = t == null ? "" : t.key();
        if (!key.equals(lyricsKey)) {
            lyricsKey = key;
            lyrics = null;
            if (t == null) {
                status = Status.NONE;
            } else {
                status = Status.LOADING;
                fetcher.fetch(t).whenComplete((ly, err) -> {
                    if (key.equals(lyricsKey)) {
                        lyrics = err == null ? ly : null;
                        status = lyrics == null ? Status.NONE : Status.FOUND;
                    }
                });
            }
        }
    }

    public void shutdown() {
        poller.stop();
    }
}
