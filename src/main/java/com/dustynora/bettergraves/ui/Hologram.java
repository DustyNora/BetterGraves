package com.dustynora.bettergraves.ui;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;
import org.bukkit.persistence.PersistentDataType;
import com.dustynora.bettergraves.util.MessageAPI;


/** Bukkit TextDisplay label with configurable glow, brightness and tracking range. */
public final class Hologram {
    private static final int TEXT_DISPLAY_MARKER = 3;

    private final TextDisplay display;

    public Hologram(Location location, String text, boolean visible, boolean glowing, NamespacedKey key,
            Color glowColor, int blockBrightness, int skyBrightness, float viewRange) {
        this.display = location.getWorld().spawn(location, TextDisplay.class, entity -> {
            entity.setText(visible ? MessageAPI.colorize(text == null ? "" : text) : "");
            entity.setDefaultBackground(false);
            entity.setSeeThrough(true);
            entity.setShadowed(true);
            entity.setLineWidth(2048);
            entity.setBillboard(Display.Billboard.CENTER);
            entity.setViewRange(viewRange);
            entity.setBrightness(new Display.Brightness(blockBrightness, skyBrightness));
            entity.setGlowColorOverride(glowColor);
            entity.setGlowing(glowing);
            entity.setPersistent(true);
            entity.setInvulnerable(false);
            entity.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, TEXT_DISPLAY_MARKER);
        });
    }

    public void glow(boolean enabled, Color color) {
        if (display.isDead()) return;
        display.setGlowColorOverride(color);
        display.setGlowing(enabled);
    }

    public void kill() {
        if (!display.isDead()) display.remove();
    }
}
