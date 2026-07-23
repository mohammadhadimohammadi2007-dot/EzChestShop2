package me.deadlight.ezchestshop.utils;

import me.deadlight.ezchestshop.EzChestShop;
import me.deadlight.ezchestshop.data.ShopLecternData;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Colored glow around a shop lectern, rendered with an ephemeral glowing
 * {@link BlockDisplay} (needs 1.19.4+). This class must only be touched when
 * {@link #isSupported()} returns true, so it never loads on older servers.
 */
public final class LecternGlow {

    private LecternGlow() {}

    private static final Map<String, UUID> active = new HashMap<>();
    private static final NamespacedKey MARK = new NamespacedKey(EzChestShop.DATA_NAMESPACE, "lectern_glow");

    /** True if the running server has the BlockDisplay API. */
    public static boolean isSupported() {
        try {
            Class.forName("org.bukkit.entity.BlockDisplay");
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static String key(Location loc) {
        return loc.getWorld().getName() + "," + loc.getBlockX() + "," + loc.getBlockY() + "," + loc.getBlockZ();
    }

    /** Apply (or replace) a glow of the given color on the lectern block. Null color = remove. */
    public static void apply(Block lectern, Color color) {
        clear(lectern);
        if (color == null) return;
        try {
            Location loc = lectern.getLocation();
            BlockDisplay disp = lectern.getWorld().spawn(loc, BlockDisplay.class, d -> {
                d.setBlock(lectern.getBlockData());
                d.setGlowing(true);
                d.setGlowColorOverride(color);
                d.setPersistent(false);
                d.getPersistentDataContainer().set(MARK, PersistentDataType.BYTE, (byte) 1);
            });
            active.put(key(loc), disp.getUniqueId());
        } catch (Throwable t) {
            EzChestShop.getPlugin().getLogger().warning("[LecternGlow] apply failed: " + t.getMessage());
        }
    }

    /** Remove the glow entity for a lectern (tracked + any marked display nearby). */
    public static void clear(Block lectern) {
        try {
            UUID id = active.remove(key(lectern.getLocation()));
            if (id != null) {
                Entity e = Bukkit.getEntity(id);
                if (e != null) e.remove();
            }
            Location c = lectern.getLocation().add(0.5, 0.5, 0.5);
            for (Entity e : lectern.getWorld().getNearbyEntities(c, 1.0, 1.5, 1.0)) {
                if (e.getPersistentDataContainer().has(MARK, PersistentDataType.BYTE)) {
                    e.remove();
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** Re-spawn glows for all stored lecterns whose chunk is currently loaded. */
    public static void spawnFromData() {
        for (Map.Entry<String, String> en : ShopLecternData.allGlowLecterns().entrySet()) {
            try {
                Location loc = ShopLecternData.keyToLocation(en.getKey());
                if (loc == null || loc.getWorld() == null) continue;
                if (!loc.getChunk().isLoaded()) continue;
                if (loc.getBlock().getType() != Material.LECTERN) continue;
                if (active.containsKey(en.getKey())) continue;
                Color color = colorFromName(en.getValue());
                if (color != null) apply(loc.getBlock(), color);
            } catch (Throwable ignored) {
            }
        }
    }

    public static Color colorFromName(String name) {
        if (name == null) return null;
        switch (name.toUpperCase()) {
            case "RED": return Color.RED;
            case "ORANGE": return Color.ORANGE;
            case "YELLOW": return Color.YELLOW;
            case "LIME": return Color.LIME;
            case "GREEN": return Color.GREEN;
            case "AQUA": case "CYAN": return Color.AQUA;
            case "BLUE": return Color.BLUE;
            case "PURPLE": return Color.PURPLE;
            case "MAGENTA": case "PINK": case "FUCHSIA": return Color.FUCHSIA;
            case "WHITE": return Color.WHITE;
            case "BLACK": return Color.BLACK;
            case "GRAY": case "GREY": return Color.GRAY;
            default: return null;
        }
    }
}
