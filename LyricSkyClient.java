package dev.lyricsky;

import com.mojang.blaze3d.platform.InputConstants;
import dev.lyricsky.config.ConfigScreen;
import dev.lyricsky.config.LyricConfig;
import dev.lyricsky.render.SkyRenderer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

public final class LyricSkyClient implements ClientModInitializer {
    public static final String MOD_ID = "lyricsky";

    @Override
    public void onInitializeClient() {
        LyricConfig config = LyricConfig.load();
        LyricState state = new LyricState(config);

        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));
        KeyMapping open = KeyBindingHelper.registerKeyBinding(
                new KeyMapping("key.lyricsky.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, category));
        KeyMapping toggle = KeyBindingHelper.registerKeyBinding(
                new KeyMapping("key.lyricsky.toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, category));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (open.consumeClick()) {
                mc.setScreen(new ConfigScreen(mc.screen, config));
            }
            while (toggle.consumeClick()) {
                config.enabled = !config.enabled;
                config.save();
            }
            state.tick();
        });

        // addFirst: hinter Hotbar/Fadenkreuz, und auch bei F1 (HUD aus) sichtbar -> ideal für Videos
        HudElementRegistry.addFirst(Identifier.fromNamespaceAndPath(MOD_ID, "sky_lyrics"), new SkyRenderer(state));

        ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> state.shutdown());
    }
}
