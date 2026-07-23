package me.deadlight.ezchestshop.data;

import me.deadlight.ezchestshop.EzChestShop;
import org.bukkit.Location;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

/**
 * Tiny persistence store for "shop lecterns": maps a lectern block location to
 * the glow colour the owner chose. Backed by {@code lecterns.yml} in the plugin
 * data folder. Only the colour is persisted; the actual glow entities are
 * ephemeral and re-spawned from this data.
 */
public class ShopLecternData {

    private static final Map<String, String> glowColors = new HashMap<>();
    private static final Map<String, String> lecternModels = new HashMap<>();
    private static final Map<String, Integer> modelRotations = new HashMap<>();
    private static File file;
    private static FileConfiguration config;

    public static void load() {
        glowColors.clear();
        lecternModels.clear();
        modelRotations.clear();
        file = new File(EzChestShop.getPlugin().getDataFolder(), "lecterns.yml");
        config = YamlConfiguration.loadConfiguration(file);
        if (config.isConfigurationSection("glow")) {
            for (String key : config.getConfigurationSection("glow").getKeys(false)) {
                String color = config.getString("glow." + key);
                if (color != null) glowColors.put(key, color);
            }
        }
        if (config.isConfigurationSection("model")) {
            for (String key : config.getConfigurationSection("model").getKeys(false)) {
                String model = config.getString("model." + key);
                if (model != null) lecternModels.put(key, model);
            }
        }
        if (config.isConfigurationSection("model-rotation")) {
            for (String key : config.getConfigurationSection("model-rotation").getKeys(false)) {
                modelRotations.put(key, config.getInt("model-rotation." + key));
            }
        }
    }

    /** Extra manual yaw (degrees) applied on top of the lectern's facing. */
    public static int getModelRotation(Location loc) {
        return modelRotations.getOrDefault(key(loc), 0);
    }

    public static void setModelRotation(Location loc, int yaw) {
        String k = key(loc);
        yaw = ((yaw % 360) + 360) % 360;
        modelRotations.put(k, yaw);
        if (config != null) config.set("model-rotation." + k, yaw);
        save();
    }

    /** All lecterns that currently have a model, mapped key -> modelId (used for self-heal). */
    public static Map<String, String> allModelLecterns() {
        return new HashMap<>(lecternModels);
    }

    /**
     * Placement offset (blocks) applied on top of the lectern centre: [x, y, z].
     * Defaults to (-0.5,-0.5,-0.5): block-display.com "Copy as /summon" exports are
     * authored with a {@code ~-0.5 ~-0.5 ~-0.5} shift, which {@code LecternModel}
     * normalises away to {@code ~ ~ ~}; this constant re-applies that shift so the
     * model sits centred on the lectern (and, once rotated per facing, stays centred).
     */
    private static final double[] DEFAULT_MODEL_OFFSET = {-0.5, 0.0, -0.5};

    public static double[] getModelOffset(Location loc) {
        String v = config == null ? null : config.getString("model-offset." + key(loc));
        if (v == null) return DEFAULT_MODEL_OFFSET.clone();
        try {
            String[] p = v.split(",");
            return new double[]{Double.parseDouble(p[0]), Double.parseDouble(p[1]), Double.parseDouble(p[2])};
        } catch (Exception e) {
            return DEFAULT_MODEL_OFFSET.clone();
        }
    }

    public static void setModelOffset(Location loc, double x, double y, double z) {
        if (config == null) return;
        if (x == 0 && y == 0 && z == 0) {
            config.set("model-offset." + key(loc), null);
        } else {
            config.set("model-offset." + key(loc), x + "," + y + "," + z);
        }
        save();
    }

    public static String getModel(Location loc) {
        return lecternModels.get(key(loc));
    }

    public static void setModel(Location loc, String modelId) {
        String k = key(loc);
        if (modelId == null) {
            lecternModels.remove(k);
            modelRotations.remove(k);
            if (config != null) {
                config.set("model." + k, null);
                config.set("model-rotation." + k, null);
                config.set("model-offset." + k, null);
            }
        } else {
            lecternModels.put(k, modelId);
            if (config != null) config.set("model." + k, modelId);
        }
        save();
    }

    private static String key(Location loc) {
        return loc.getWorld().getName() + "," + loc.getBlockX() + "," + loc.getBlockY() + "," + loc.getBlockZ();
    }

    public static String getGlowColor(Location loc) {
        return glowColors.get(key(loc));
    }

    public static void setGlowColor(Location loc, String colorName) {
        String k = key(loc);
        if (colorName == null) {
            glowColors.remove(k);
            if (config != null) config.set("glow." + k, null);
        } else {
            glowColors.put(k, colorName);
            if (config != null) config.set("glow." + k, colorName);
        }
        save();
    }

    public static Map<String, String> allGlowLecterns() {
        return new HashMap<>(glowColors);
    }

    /** Parse a stored "world,x,y,z" key back into a Location (world must be loaded). */
    public static Location keyToLocation(String key) {
        try {
            String[] parts = key.split(",");
            org.bukkit.World world = org.bukkit.Bukkit.getWorld(parts[0]);
            if (world == null) return null;
            return new Location(world, Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
        } catch (Exception e) {
            return null;
        }
    }

    private static void save() {
        if (config == null || file == null) return;
        try {
            config.save(file);
        } catch (Exception e) {
            EzChestShop.getPlugin().getLogger().warning("[ShopLectern] Could not save lecterns.yml: " + e.getMessage());
        }
    }
}
