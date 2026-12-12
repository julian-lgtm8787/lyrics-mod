package dev.lyricsky.render;

import dev.lyricsky.LyricState;
import dev.lyricsky.config.LyricConfig;
import dev.lyricsky.core.Lyrics;
import dev.lyricsky.core.SkyLine;
import dev.lyricsky.core.SkyMath;
import dev.lyricsky.core.TrackInfo;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Zeichnet die Lyrics.
 *
 * Performance: Es wird kein 3D-Mesh erzeugt. Jedes Wort wird mathematisch auf den Bildschirm projiziert
 * und als normaler GUI-Text mit gedrehter/skalierter Matrix gezeichnet. Pro Frame sind das nur wenige
 * Wörter (max. ~3 Zeilen), ohne Objekt-Allokationen im Hot-Path. Ist nichts aktiv, kehrt render() sofort zurück.
 */
public final class SkyRenderer implements HudElement {
    private static final float FADE_OUT_MS = 650f;
    private static final float WORD_IN_MS = 260f;
    private static final long RAY_INTERVAL_MS = 120;

    private static final class LineView {
        final SkyLine line;
        final Component[] comps;
        final int[] colors;

        LineView(SkyLine line, Component[] comps, int[] colors) {
            this.line = line;
            this.comps = comps;
            this.colors = colors;
        }
    }

    private final LyricState state;
    private final SkyMath cam = new SkyMath();
    private final double[] tmp = new double[6];
    private final Random rnd = new Random();
    private final List<LineView> lines = new ArrayList<>(4);

    private int lastIdx = -2;
    private String lastKey = "";
    private float visibility = 1f;
    private float visTarget = 1f;
    private long lastRayMs = 0;
    private long lastFrameMs = 0;
    private int lastPreset = -1;

    public SkyRenderer(LyricState state) {
        this.state = state;
    }

    @Override
    public void render(GuiGraphics g, DeltaTracker dt) {
        LyricConfig cfg = state.config;
        if (!cfg.enabled) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) return;

        TrackInfo tr = state.track();
        if (tr == null) {
            lines.clear();
            lastIdx = -2;
            return;
        }

        long now = System.currentTimeMillis();
        long pos = tr.positionAt(now) + cfg.syncOffsetMs;
        Lyrics ly = state.lyrics();

        if (cfg.topBar) drawTopBar(g, mc.font, tr, ly, pos);
        if (ly == null) {
            lines.clear();
            lastIdx = -2;
            return;
        }

        float pt = dt.getGameTimeDeltaPartialTick(false);
        float yaw = player.getViewYRot(pt);
        float pitch = player.getViewXRot(pt);
        Font font = mc.font;

        // ---- neue Zeile?
        String key = state.lyricsKey();
        int idx = ly.indexAt(pos);
        if (!key.equals(lastKey)) {
            lines.clear();
            lastKey = key;
            lastIdx = -2;
        }
        if (cfg.preset != lastPreset) {
            lastPreset = cfg.preset;
            lines.clear();
            lastIdx = -2;
        }
        if (idx != lastIdx) {
            lastIdx = idx;
            if (idx >= 0 && !ly.isBlank(idx) && pos < ly.visibleEnd(idx) + 300) {
                spawn(ly, idx, font, cfg, yaw, pitch);
            }
        }
        if (lines.isEmpty()) return;

        // ---- Sichtbarkeit (Blöcke davor?) nur im Himmel-Modus
        boolean sky = cfg.mode == 0;
        long frameDt = lastFrameMs == 0 ? 16 : Math.min(100, now - lastFrameMs);
        lastFrameMs = now;
        if (sky && cfg.occlusion) {
            if (now - lastRayMs > RAY_INTERVAL_MS) {
                lastRayMs = now;
                visTarget = blocked(mc, player, lines.get(lines.size() - 1).line, pt) ? 0f : 1f;
            }
            visibility += (visTarget - visibility) * Math.min(1f, frameDt / 120f);
        } else {
            visibility = 1f;
        }

        int gw = g.guiWidth(), gh = g.guiHeight();
        if (sky) cam.setCamera(yaw, pitch, mc.options.fov().get(), gw, gh);

        LyricConfig c = cfg;
        for (int i = 0; i < lines.size(); ) {
            LineView lv = lines.get(i);
            long age = pos - lv.line.start;
            if (age < -150 || pos > lv.line.fadeStart + FADE_OUT_MS + 50) {
                lines.remove(i);
                continue;
            }
            float fadeOut = 1f - clamp01((pos - lv.line.fadeStart) / FADE_OUT_MS);
            float alpha = fadeOut * visibility;
            if (alpha > 0.02f) drawLine(g, font, lv, c, sky, age, alpha, 1f - fadeOut, gw, gh);
            i++;
        }
    }

    // ------------------------------------------------------------------ Zeile erzeugen

    private void spawn(Lyrics ly, int idx, Font font, LyricConfig cfg, float yaw, float pitch) {
        Presets.Preset ps = Presets.get(cfg.preset);
        String[] words = Lyrics.splitWords(ly.texts[idx]);
        Component[] comps = new Component[words.length];
        float[] widths = new float[words.length];
        int[] colors = new int[words.length];
        for (int i = 0; i < words.length; i++) {
            MutableComponent c = Component.literal(words[i]);
            if (ps.bold()) c = c.withStyle(ChatFormatting.BOLD);
            if (ps.italic()) c = c.withStyle(ChatFormatting.ITALIC);
            comps[i] = c;
            widths[i] = font.width(c);
            colors[i] = Presets.lerp(ps.a(), ps.b(), words.length <= 1 ? 0f : i / (float) (words.length - 1));
        }
        SkyLine line = new SkyLine(idx, ly, widths, font.width(" "), yaw, pitch, cfg.size, cfg.heightBias, rnd);
        lines.add(new LineView(line, comps, colors));
        while (lines.size() > 3) lines.remove(0);
    }

    // ------------------------------------------------------------------ Zeichnen

    private void drawLine(GuiGraphics g, Font font, LineView lv, LyricConfig cfg, boolean sky,
                          long age, float alpha, float outProgress, int gw, int gh) {
        SkyLine l = lv.line;
        Presets.Preset ps = Presets.get(cfg.preset);
        double screenScale = 2.0 * cfg.size;
        double baseY = gh * 0.24;

        for (int i = 0; i < l.words.length; i++) {
            long wordStart = cfg.wordAnim ? (long) (l.wordFrac[i] * l.sungDur) : 0;
            float wa = clamp01((age - wordStart) / WORD_IN_MS);
            if (wa <= 0f) continue;
            float ease = 1f - (1f - wa) * (1f - wa) * (1f - wa);
            double rise = (1f - ease) * 7.0 + outProgress * 10.0;
            float pop = 1f + 0.22f * (1f - ease);

            // Aktuelles Wort kurz heller
            float hl = 1f - clamp01((age - wordStart) / 480f);
            int rgb = Presets.lerp(lv.colors[i], 0xFFFFFF, 0.65f * hl);

            double sx, sy, ang, sc;
            if (sky) {
                if (!l.placeWord(cam, i, rise, tmp)) continue;
                sx = tmp[0];
                sy = tmp[1];
                ang = tmp[2];
                sc = tmp[3];
                if (sx < -120 || sx > gw + 120 || sy < -80 || sy > gh + 80) continue; // außerhalb des Bildes
            } else {
                sx = gw / 2.0 + l.centerX[i] * screenScale;
                sy = baseY - rise * screenScale * 0.5;
                ang = 0;
                sc = screenScale;
            }

            int a = Math.round(alpha * ease * 255f);
            if (a < 8) continue; // Minecraft zeichnet Text mit Alpha < 4 sonst voll deckend
            drawWord(g, font, lv.comps[i], l.width[i], sx, sy, ang, sc * pop, a, rgb, cfg.glow ? ps.glow() : -1);
        }
    }

    private void drawWord(GuiGraphics g, Font font, Component c, float w, double sx, double sy,
                          double ang, double sc, int alpha, int rgb, int glowRgb) {
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate((float) sx, (float) sy);
        pose.rotate((float) ang);
        pose.scale((float) sc, (float) sc);
        int tx = -(int) (w / 2f);
        int ty = -font.lineHeight / 2;
        if (glowRgb >= 0) {
            int ga = (Math.round(alpha * 0.30f) << 24);
            if ((ga >>> 24) >= 8) {
                int gc = ga | (glowRgb & 0xFFFFFF);
                g.drawString(font, c, tx - 1, ty, gc, false);
                g.drawString(font, c, tx + 1, ty, gc, false);
                g.drawString(font, c, tx, ty - 1, gc, false);
                g.drawString(font, c, tx, ty + 1, gc, false);
            }
        }
        g.drawString(font, c, tx, ty, (alpha << 24) | (rgb & 0xFFFFFF), true);
        pose.popMatrix();
    }

    // ------------------------------------------------------------------ Top-Bar

    private void drawTopBar(GuiGraphics g, Font font, TrackInfo tr, Lyrics ly, long pos) {
        String head = "\u266A " + trim(tr.artist() == null || tr.artist().isBlank()
                ? tr.title() : tr.artist() + " \u2013 " + tr.title(), 44);

        String cur = "";
        float frac = 0f;
        if (ly != null) {
            int i = ly.indexAt(pos);
            if (i >= 0 && !ly.isBlank(i) && pos < ly.visibleEnd(i)) {
                cur = ly.texts[i];
                frac = clamp01((pos - ly.times[i]) / (float) ly.sungDuration(i));
            }
        } else if (state.status() == LyricState.Status.LOADING) {
            cur = "Lyrics werden geladen \u2026";
        } else if (state.status() == LyricState.Status.NONE) {
            cur = "Keine Lyrics gefunden";
        }

        int maxW = 230;
        int curW = font.width(cur);
        float curScale = curW > maxW ? maxW / (float) curW : 1f;
        int inner = Math.max(font.width(head), Math.min(curW, maxW));
        int w = inner + 20;
        int h = cur.isEmpty() ? 15 : 27;
        int x = (g.guiWidth() - w) / 2;
        int y = 4;

        // Pill: abgerundet durch zwei versetzte Rechtecke
        int bg = 0xB0101018;
        g.fill(x + 1, y, x + w - 1, y + h, bg);
        g.fill(x, y + 1, x + w, y + h - 1, bg);

        g.drawString(font, head, x + 10, y + 4, 0xFFFFFFFF, false);

        if (!cur.isEmpty()) {
            Presets.Preset ps = Presets.get(state.config.preset);
            int n = Math.round(frac * cur.length());
            String sung = cur.substring(0, Math.min(n, cur.length()));
            String rest = cur.substring(Math.min(n, cur.length()));
            var pose = g.pose();
            pose.pushMatrix();
            float tx = x + w / 2f - (curW * curScale) / 2f;
            pose.translate(tx, y + 15);
            pose.scale(curScale, curScale);
            g.drawString(font, sung, 0, 0, 0xFF000000 | ps.a(), false);
            g.drawString(font, rest, font.width(sung), 0, 0xFF8A8A99, false);
            pose.popMatrix();
        }

        // Fortschrittsbalken
        long dur = tr.durMs();
        if (dur > 0) {
            float p = clamp01((tr.positionAt(System.currentTimeMillis())) / (float) dur);
            Presets.Preset ps = Presets.get(state.config.preset);
            g.fill(x + 8, y + h - 2, x + w - 8, y + h - 1, 0x40FFFFFF);
            g.fill(x + 8, y + h - 2, x + 8 + Math.round((w - 16) * p), y + h - 1, 0xFF000000 | ps.b());
        }
    }

    // ------------------------------------------------------------------ Hilfen

    private static boolean blocked(Minecraft mc, LocalPlayer p, SkyLine line, float pt) {
        double[] d = line.direction();
        Vec3 eye = p.getEyePosition(pt);
        Vec3 end = eye.add(d[0] * 48, d[1] * 48, d[2] * 48);
        BlockHitResult hit = mc.level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        return hit.getType() != HitResult.Type.MISS;
    }

    private static String trim(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 1) + "\u2026";
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : Math.min(v, 1f);
    }
}
