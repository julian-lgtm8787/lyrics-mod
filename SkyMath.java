package dev.lyricsky.core;

/**
 * Projiziert Richtungen am Himmel auf den Bildschirm (ohne Allokationen pro Frame).
 * Verwendet die Minecraft-Konvention: Yaw 0 = Süden (+Z), negativer Pitch = nach oben.
 */
public final class SkyMath {
    private double fx, fy, fz;   // vorwärts
    private double rx, ry, rz;   // rechts
    private double ux, uy, uz;   // oben
    private double focal, cx, cy;

    public void setCamera(double yawDeg, double pitchDeg, double vfovDeg, int guiW, int guiH) {
        double y = Math.toRadians(yawDeg), p = Math.toRadians(pitchDeg);
        double sy = Math.sin(y), cyw = Math.cos(y), sp = Math.sin(p), cp = Math.cos(p);
        fx = -sy * cp; fy = -sp; fz = cyw * cp;
        rx = -cyw; ry = 0; rz = -sy;
        ux = sy * fy; uy = cp; uz = -cyw * fy;
        focal = (guiH / 2.0) / Math.tan(Math.toRadians(vfovDeg) / 2.0);
        cx = guiW / 2.0;
        cy = guiH / 2.0;
    }

    /** Projiziert Richtung (dx,dy,dz); schreibt sx,sy nach out[0..1]. false, wenn hinter der Kamera. */
    public boolean project(double dx, double dy, double dz, double[] out, int off) {
        double z = dx * fx + dy * fy + dz * fz;
        if (z < 0.05) return false;
        double x = dx * rx + dy * ry + dz * rz;
        double y = dx * ux + dy * uy + dz * uz;
        out[off] = cx + x / z * focal;
        out[off + 1] = cy - y / z * focal;
        return true;
    }

    /** Einheitsvektor einer Himmelsrichtung (azimut in Yaw-Konvention, Elevation in Grad nach oben). */
    public static void direction(double azDeg, double elDeg, double[] out) {
        double a = Math.toRadians(azDeg), e = Math.toRadians(elDeg);
        out[0] = -Math.sin(a) * Math.cos(e);
        out[1] = Math.sin(e);
        out[2] = Math.cos(a) * Math.cos(e);
    }

    /** Tangential-Basis (rechts, oben) an einer Richtung. */
    public static void tangents(double azDeg, double[] dir, double[] eh, double[] ev) {
        double a = Math.toRadians(azDeg);
        eh[0] = -Math.cos(a); eh[1] = 0; eh[2] = -Math.sin(a);
        // ev = eh x dir
        ev[0] = eh[1] * dir[2] - eh[2] * dir[1];
        ev[1] = eh[2] * dir[0] - eh[0] * dir[2];
        ev[2] = eh[0] * dir[1] - eh[1] * dir[0];
    }
}
