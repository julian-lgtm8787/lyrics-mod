package dev.lyricsky.render;

/** Farb-Stile für die Lyrics. Farben als 0xRRGGBB. */
public final class Presets {
    public record Preset(String name, int a, int b, int glow, boolean bold, boolean italic) {}

    public static final Preset[] ALL = {
            new Preset("Lavender", 0xC9A7FF, 0xFF9AD5, 0xB58CFF, false, false),
            new Preset("Dreamy",   0xFFB3E6, 0xA5C8FF, 0xFF8FD8, false, true),
            new Preset("Sunset",   0xFFD27A, 0xFF7A9E, 0xFF9A55, false, false),
            new Preset("Ice",      0xE6F7FF, 0x8FD3FF, 0x6CC4FF, false, false),
            new Preset("Royal",    0xFFE08A, 0xFFB347, 0xFFC94D, true,  false),
            new Preset("Neon",     0x7DFFB0, 0x39E6FF, 0x2BFF9A, true,  false),
            new Preset("Snow",     0xFFFFFF, 0xD8D8FF, 0xBFC8FF, false, false),
    };

    private Presets() {}

    public static Preset get(int i) {
        return ALL[Math.floorMod(i, ALL.length)];
    }

    public static int lerp(int c1, int c2, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int r = (int) (((c1 >> 16) & 255) + (((c2 >> 16) & 255) - ((c1 >> 16) & 255)) * t);
        int g = (int) (((c1 >> 8) & 255) + (((c2 >> 8) & 255) - ((c1 >> 8) & 255)) * t);
        int b = (int) ((c1 & 255) + ((c2 & 255) - (c1 & 255)) * t);
        return (r << 16) | (g << 8) | b;
    }
}
