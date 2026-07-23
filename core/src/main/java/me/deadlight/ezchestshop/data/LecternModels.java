package me.deadlight.ezchestshop.data;

import me.deadlight.ezchestshop.EzChestShop;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Loads decorative block-display models for lecterns from
 * {@code shop-system/lectern-models.yml}. Each model is a vanilla
 * {@code /summon block_display ...} command (exported from block-display.com /
 * BDEngine, or the model summon out of a datapack's create.mcfunction).
 *
 * <p>A model's {@code summon} may be either a single command string (used for
 * every lectern facing, then rotated in code to match), or a section with one
 * command per facing — {@code north/south/east/west} (and an optional
 * {@code default}). When per-facing commands are supplied the plugin does NOT
 * rotate anything at runtime: it simply spawns the command that matches the
 * lectern's own facing, so the model looks exactly as the owner authored it for
 * that direction.
 */
public class LecternModels {

    public static class Model {
        public final String id;
        public final String name;
        public final Material icon;
        /** facingName(lowercase) -> summon command; may hold the single key "default". */
        public final Map<String, String> summons;
        /** The blockface a single-summon model was authored to face (for the rotation fallback). */
        public final String facing;
        /** Uniform scale multiplier applied to the whole model (1.0 = as authored). */
        public final double scale;

        public Model(String id, String name, Material icon, Map<String, String> summons, String facing, double scale) {
            this.id = id;
            this.name = name;
            this.icon = icon;
            this.summons = summons;
            this.facing = facing;
            this.scale = scale;
        }

        /** True when the owner supplied a separate command per facing (no runtime rotation needed). */
        public boolean hasPerFacing() {
            return summons.containsKey("north") || summons.containsKey("south")
                    || summons.containsKey("east") || summons.containsKey("west");
        }

        /** The summon command to use for a given lectern facing. */
        public String summonFor(BlockFace face) {
            if (face != null) {
                String s = summons.get(face.name().toLowerCase());
                if (s != null) return s;
            }
            String def = summons.get("default");
            if (def != null) return def;
            // Fall back to any authored command.
            for (String s : summons.values()) return s;
            return null;
        }
    }

    private static final List<Model> models = new ArrayList<>();

    public static List<Model> getModels() {
        return models;
    }

    public static Model get(String id) {
        if (id == null) return null;
        for (Model m : models) {
            if (m.id.equalsIgnoreCase(id)) return m;
        }
        return null;
    }

    public static void load() {
        models.clear();
        try {
            File f = new File(EzChestShop.getPlugin().getDataFolder(), "shop-system/lectern-models.yml");
            if (!f.exists() && EzChestShop.getPlugin().getResource("shop-system/lectern-models.yml") != null) {
                EzChestShop.getPlugin().saveResource("shop-system/lectern-models.yml", false);
            }
            if (!f.exists()) return;
            FileConfiguration fc = YamlConfiguration.loadConfiguration(f);
            // Global scale for every model; each model may override it with its own "scale".
            double globalScale = fc.getDouble("scale", 1.0);
            ConfigurationSection sec = fc.getConfigurationSection("models");
            if (sec == null) return;
            for (String id : sec.getKeys(false)) {
                ConfigurationSection m = sec.getConfigurationSection(id);
                if (m == null) continue;

                Map<String, String> summons = new LinkedHashMap<>();
                if (m.isConfigurationSection("summon")) {
                    // Per-facing form: summon: { north: '...', south: '...', ... }
                    ConfigurationSection ss = m.getConfigurationSection("summon");
                    for (String faceKey : ss.getKeys(false)) {
                        String cmd = ss.getString(faceKey);
                        if (cmd != null && !cmd.trim().isEmpty()) {
                            summons.put(faceKey.toLowerCase(), cmd.trim());
                        }
                    }
                } else {
                    // Single-command form: summon: '...'
                    String cmd = m.getString("summon");
                    if (cmd != null && !cmd.trim().isEmpty()) {
                        summons.put("default", cmd.trim());
                    }
                }
                if (summons.isEmpty()) continue;

                String name = me.deadlight.ezchestshop.utils.Utils.colorify(m.getString("name", id));
                Material icon;
                try {
                    icon = Material.valueOf(m.getString("icon", "LECTERN").toUpperCase());
                } catch (IllegalArgumentException e) {
                    icon = Material.LECTERN;
                }
                String facing = m.getString("facing", "north");
                double scale = m.getDouble("scale", globalScale);
                models.add(new Model(id, name, icon, summons, facing, scale));
            }
        } catch (Exception e) {
            EzChestShop.getPlugin().getLogger().warning("[LecternModels] load failed: " + e.getMessage());
        }
    }
}
