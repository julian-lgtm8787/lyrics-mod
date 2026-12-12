package dev.lyricsky.config;

import dev.lyricsky.render.Presets;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.function.Supplier;

/** Einfaches Einstellungsmenü (Taste K). */
public final class ConfigScreen extends Screen {
    private final Screen parent;
    private final LyricConfig cfg;

    public ConfigScreen(Screen parent, LyricConfig cfg) {
        super(Component.literal("LyricSky"));
        this.parent = parent;
        this.cfg = cfg;
    }

    private void add(int col, int row, Supplier<String> label, Runnable action) {
        int w = 150, h = 20;
        int x = this.width / 2 - w - 3 + col * (w + 6);
        int y = this.height / 2 - 90 + row * 24;
        Button[] ref = new Button[1];
        ref[0] = Button.builder(Component.literal(label.get()), b -> {
            action.run();
            cfg.sanitize();
            cfg.save();
            b.setMessage(Component.literal(label.get()));
        }).bounds(x, y, w, h).build();
        this.addRenderableWidget(ref[0]);
    }

    private static String onOff(boolean v) {
        return v ? "An" : "Aus";
    }

    @Override
    protected void init() {
        add(0, 0, () -> "Lyrics: " + onOff(cfg.enabled), () -> cfg.enabled = !cfg.enabled);
        add(1, 0, () -> "Anzeige: " + (cfg.mode == 0 ? "Himmel" : "Bildschirm"), () -> cfg.mode = (cfg.mode + 1) % 2);

        add(0, 1, () -> "Stil: " + Presets.get(cfg.preset).name(), () -> cfg.preset = (cfg.preset + 1) % Presets.ALL.length);
        add(1, 1, () -> "Top-Bar: " + onOff(cfg.topBar), () -> cfg.topBar = !cfg.topBar);

        add(0, 2, () -> "Gr\u00F6\u00DFe: " + Math.round(cfg.size * 100) + "%",
                () -> cfg.size = cfg.size >= 1.79f ? 0.6f : Math.round((cfg.size + 0.1f) * 10f) / 10f);
        add(1, 2, () -> "H\u00F6he: " + (cfg.heightBias >= 0 ? "+" : "") + cfg.heightBias + "\u00B0",
                () -> cfg.heightBias = cfg.heightBias >= 25 ? -10 : cfg.heightBias + 5);

        add(0, 3, () -> "Leuchten: " + onOff(cfg.glow), () -> cfg.glow = !cfg.glow);
        add(1, 3, () -> "Wort f\u00FCr Wort: " + onOff(cfg.wordAnim), () -> cfg.wordAnim = !cfg.wordAnim);

        add(0, 4, () -> "Bl\u00F6cke verdecken: " + onOff(cfg.occlusion), () -> cfg.occlusion = !cfg.occlusion);
        add(1, 4, () -> "Nur Spotify: " + onOff(cfg.onlySpotify), () -> cfg.onlySpotify = !cfg.onlySpotify);

        add(0, 5, () -> "Sync: -100 ms", () -> cfg.syncOffsetMs -= 100);
        add(1, 5, () -> "Sync: +100 ms", () -> cfg.syncOffsetMs += 100);

        this.addRenderableWidget(Button.builder(Component.literal("Fertig"), b -> this.onClose())
                .bounds(this.width / 2 - 75, this.height / 2 - 90 + 6 * 24 + 8, 150, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        this.renderBackground(g, mouseX, mouseY, delta);
        super.render(g, mouseX, mouseY, delta);
        g.drawCenteredString(this.font, "LyricSky", this.width / 2, this.height / 2 - 90 - 26, 0xFFFFFFFF);
        String off = (cfg.syncOffsetMs >= 0 ? "+" : "") + cfg.syncOffsetMs + " ms";
        g.drawCenteredString(this.font, "Sync-Offset: " + off + "  (positiv = Lyrics fr\u00FCher)",
                this.width / 2, this.height / 2 - 90 + 6 * 24 + 34, 0xFFB0B0C0);
    }

    @Override
    public void onClose() {
        cfg.save();
        if (this.minecraft != null) this.minecraft.setScreen(parent);
    }
}
