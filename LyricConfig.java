package dev.lyricsky.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Einstellungen, gespeichert in config/lyricsky.json. */
public final class LyricConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public boolean enabled = true;
    /** 0 = Himmel (3D), 1 = Bildschirm (fest, mittig oben). */
    public int mode = 0;
    public boolean topBar = true;
    public int preset = 0;
    /** Größen-Multiplikator (0.6 .. 1.8). */
    public float size = 1.0f;
    /** Zusätzliche Höhe am Himmel in Grad (-10 .. 25). */
    public int heightBias = 0;
    public boolean glow = true;
    /** Blöcke (Berge, Decken) blenden die Lyrics aus. */
    public boolean occlusion = true;
    public boolean onlySpotify = false;
    /** Wort für Wort einblenden (sonst ganze Zeile auf einmal). */
    public boolean wordAnim = true;
    /** Verschiebung der Lyrics in ms (positiv = früher). */
    public int syncOffsetMs = 0;

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("lyricsky.json");
    }

    public static LyricConfig load() {
        try {
            Path f = file();
            if (Files.exists(f)) {
                LyricConfig c = GSON.fromJson(Files.readString(f), LyricConfig.class);
                if (c != null) {
                    c.sanitize();
                    return c;
                }
            }
        } catch (Exception ignored) {
            // kaputte Datei -> Standardwerte
        }
        LyricConfig c = new LyricConfig();
        c.save();
        return c;
    }

    public void sanitize() {
        mode = Math.max(0, Math.min(1, mode));
        size = Math.max(0.6f, Math.min(1.8f, size));
        heightBias = Math.max(-10, Math.min(25, heightBias));
        syncOffsetMs = Math.max(-5000, Math.min(5000, syncOffsetMs));
        if (preset < 0) preset = 0;
    }

    public void save() {
        try {
            Files.writeString(file(), GSON.toJson(this));
        } catch (IOException ignored) {
            // Speichern ist best effort
        }
    }
}
