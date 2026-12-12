package dev.lyricsky.core;

import java.util.Random;

/** Eine Lyrics-Zeile, die an einer festen Stelle am Himmel hängt. */
public final class SkyLine {
    public final int index;
    public final long start;
    public final long sungDur;
    public final long fadeStart;
    public final String[] words;
    public final float[] wordFrac;
    public final float[] centerX;   // Wortmitte relativ zur Zeilenmitte, in Font-Pixeln
    public final float[] width;     // Wortbreite in Font-Pixeln
    public final double s;          // Ebenen-Einheit pro Font-Pixel
    public final double halfW;      // halbe Zeilenbreite in Ebenen-Einheiten
    public final double tilt;       // Rad
    public final double curve;      // -1..1
    private final double[] dir = new double[3], eh = new double[3], ev = new double[3];

    public SkyLine(int index, Lyrics ly, float[] widths, float spaceW,
                   double viewYaw, double viewPitch, double sizeMul, double heightBias, Random rnd) {
        this.index = index;
        this.start = ly.times[index];
        this.sungDur = ly.sungDuration(index);
        this.fadeStart = ly.visibleEnd(index);
        this.words = Lyrics.splitWords(ly.texts[index]);
        this.wordFrac = Lyrics.wordStartFractions(words);
        this.width = widths;
        this.centerX = new float[words.length];

        float total = 0;
        for (int i = 0; i < words.length; i++) {
            centerX[i] = total + widths[i] / 2f;
            total += widths[i] + spaceW;
        }
        total -= spaceW;
        for (int i = 0; i < words.length; i++) centerX[i] -= total / 2f;

        double chars = ly.texts[index].length();
        double ang = Math.min(1.15, Math.max(0.38, chars * 0.021)) * sizeMul;
        this.s = ang / Math.max(1f, total);
        this.halfW = ang / 2.0;

        double viewElev = -viewPitch;
        double side = (index % 2 == 0 ? -1 : 1) * (8 + rnd.nextDouble() * 22);
        double az = viewYaw + side;
        double el = clamp(Math.max(viewElev, 4) + 8 + rnd.nextDouble() * 12 + heightBias, 12, 66);
        double t = (rnd.nextDouble() * 2 - 1) * 14;
        if (rnd.nextDouble() < 0.2) t = (rnd.nextBoolean() ? 1 : -1) * (22 + rnd.nextDouble() * 10);
        this.tilt = Math.toRadians(t);
        this.curve = (rnd.nextDouble() * 2 - 1) * 0.8;

        SkyMath.direction(az, el, dir);
        SkyMath.tangents(az, dir, eh, ev);
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /**
     * Berechnet Bildschirmposition, Drehung und Skalierung eines Wortes.
     * out = {sx, sy, angle, scale, tmpX, tmpY}
     */
    public boolean placeWord(SkyMath cam, int i, double risePx, double[] out) {
        double u = centerX[i] * s;
        double ratio = halfW <= 0 ? 0 : u / halfW;
        double v = curve * ratio * ratio * halfW * 0.25 + risePx * s;
        double lt = tilt + Math.atan(curve * 0.5 * ratio);
        double ct = Math.cos(tilt), st = Math.sin(tilt);
        double uu = u * ct - v * st, vv = u * st + v * ct;
        double px = dir[0] + uu * eh[0] + vv * ev[0];
        double py = dir[1] + uu * eh[1] + vv * ev[1];
        double pz = dir[2] + uu * eh[2] + vv * ev[2];
        if (!cam.project(px, py, pz, out, 0)) return false;
        double delta = 20 * s, cl = Math.cos(lt), sl = Math.sin(lt);
        double qx = px + delta * (cl * eh[0] + sl * ev[0]);
        double qy = py + delta * (cl * eh[1] + sl * ev[1]);
        double qz = pz + delta * (cl * eh[2] + sl * ev[2]);
        if (!cam.project(qx, qy, qz, out, 4)) return false;
        double dx = out[4] - out[0], dy = out[5] - out[1];
        out[2] = Math.atan2(dy, dx);
        out[3] = Math.sqrt(dx * dx + dy * dy) / 20.0;
        return out[3] > 0.05 && out[3] < 8;
    }

    /** Ungefährer Richtungsvektor des Zeilenzentrums (für Sichtprüfung). */
    public double[] direction() {
        return dir;
    }
}
