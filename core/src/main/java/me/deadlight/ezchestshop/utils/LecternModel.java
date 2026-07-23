package me.deadlight.ezchestshop.utils;

import me.deadlight.ezchestshop.EzChestShop;
import me.deadlight.ezchestshop.data.Config;
import me.deadlight.ezchestshop.data.LecternModels;
import me.deadlight.ezchestshop.data.ShopLecternData;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Spawns and removes decorative block-display models on lecterns. A model is a
 * vanilla {@code /summon block_display ...} command; we run it via
 * {@code execute in <world> positioned <lectern> run <summon>} (so it works in
 * any world), injecting a per-lectern root tag so the whole model can later be
 * removed by recursively deleting the tagged root and its passengers. No NMS is
 * used, so this is version-safe; on servers without block_display the summon
 * simply does nothing.
 *
 * <p><b>On-demand rendering.</b> Models are not kept in the world permanently.
 * A lightweight ticking renderer spawns a lectern's model only while a player is
 * within {@code model-render-distance} and despawns it again once everyone
 * leaves. Spawned entities are marked non-persistent, so they are never written
 * to disk (no duplicates after a restart) and a clear-lag sweep costs nothing —
 * the renderer simply re-spawns them next time a player walks up. The summon is
 * dispatched through a silent command sender, so nothing is printed to console.
 *
 * <p><b>Facing.</b> If the model defines a separate command per facing
 * (north/south/east/west) the matching one is spawned as-authored with no
 * rotation. Otherwise the single command is rotated in place to match the
 * lectern's facing (plus the owner's manual offset).
 */
public final class LecternModel {

    private LecternModel() {}

    /** Location keys of lecterns whose model is currently spawned in the world. */
    private static final Set<String> spawned = ConcurrentHashMap.newKeySet();

    /** True if the server has the block-display entity (1.19.4+). */
    public static boolean isSupported() {
        try {
            Class.forName("org.bukkit.entity.BlockDisplay");
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    // ---- helpers -----------------------------------------------------------

    private static String dimensionKey(World world) {
        try {
            Object key = world.getClass().getMethod("getKey").invoke(world);
            if (key != null) return key.toString();
        } catch (Throwable ignored) {
        }
        switch (world.getEnvironment()) {
            case NETHER: return "minecraft:the_nether";
            case THE_END: return "minecraft:the_end";
            default: return "minecraft:overworld";
        }
    }

    private static String key(Location loc) {
        return loc.getWorld().getName() + "," + loc.getBlockX() + "," + loc.getBlockY() + "," + loc.getBlockZ();
    }

    private static String tagFor(Location loc) {
        String raw = loc.getWorld().getName() + "_" + loc.getBlockX() + "_" + loc.getBlockY() + "_" + loc.getBlockZ();
        return "ecs_lm_" + raw.replaceAll("[^A-Za-z0-9_]", "_");
    }

    /** Minecraft yaw (south = 0) for a horizontal blockface. */
    private static float yawOf(BlockFace face) {
        if (face == null) return 0f;
        switch (face) {
            case SOUTH: return 0f;
            case WEST: return 90f;
            case NORTH: return 180f;
            case EAST: return 270f;
            default: return 0f;
        }
    }

    private static float yawOf(String faceName) {
        try {
            return yawOf(BlockFace.valueOf(faceName.trim().toUpperCase()));
        } catch (Exception e) {
            return yawOf(BlockFace.NORTH);
        }
    }

    /** The lectern's own facing, or NORTH if it isn't a directional block. */
    private static BlockFace lecternFacing(Block block) {
        try {
            BlockData data = block.getBlockData();
            if (data instanceof Directional) return ((Directional) data).getFacing();
        } catch (Throwable ignored) {
        }
        return BlockFace.NORTH;
    }

    /**
     * Multiply every block-display transformation matrix in a summon command by a
     * uniform scale. block-display.com "Copy as /summon" emits row-major 4x4
     * matrices as {@code transformation:[16 floats]}; scaling the first three rows
     * (the 3x3 orientation/size plus the translation column, indices 0-11) scales
     * each part about the entity origin, so the whole co-located model scales
     * uniformly. The decomposed {@code transformation:{...}} form is left untouched.
     */
    private static String scaleSummon(String summon, double s) {
        try {
            java.util.regex.Matcher mt = java.util.regex.Pattern
                    .compile("transformation:\\[([^\\]]*)\\]").matcher(summon);
            StringBuffer out = new StringBuffer();
            while (mt.find()) {
                String[] tokens = mt.group(1).split(",");
                StringBuilder rebuilt = new StringBuilder();
                for (int i = 0; i < tokens.length; i++) {
                    if (i > 0) rebuilt.append(',');
                    String tok = tokens[i].trim();
                    if (i < 12 && !tok.isEmpty()) {
                        boolean f = tok.endsWith("f") || tok.endsWith("F");
                        String num = f ? tok.substring(0, tok.length() - 1) : tok;
                        try {
                            rebuilt.append(trimFloat(Double.parseDouble(num) * s)).append('f');
                        } catch (NumberFormatException e) {
                            rebuilt.append(tok);
                        }
                    } else {
                        rebuilt.append(tok);
                    }
                }
                mt.appendReplacement(out, java.util.regex.Matcher.quoteReplacement(
                        "transformation:[" + rebuilt + "]"));
            }
            mt.appendTail(out);
            return out.toString();
        } catch (Throwable t) {
            return summon;
        }
    }

    private static String trimFloat(double v) {
        if (v == Math.rint(v) && !Double.isInfinite(v)) {
            return Long.toString((long) v);
        }
        return Double.toString(v);
    }

    // ---- spawn / despawn ---------------------------------------------------

    /**
     * The yaw a single-command model is rotated by on this lectern (facing +
     * manual offset), or {@code NaN} for per-facing models (which aren't rotated).
     * Used by the admin panel to keep the fine-placement buttons world-aligned.
     */
    public static float modelYaw(Block lectern, LecternModels.Model model) {
        if (model == null || model.hasPerFacing()) return Float.NaN;
        int extra = ShopLecternData.getModelRotation(lectern.getLocation());
        return (((yawOf(lecternFacing(lectern)) - yawOf(model.facing) + extra) % 360f) + 360f) % 360f;
    }

    /** Replace the model on a lectern using the rotation stored for that lectern. */
    public static void apply(Block lectern, LecternModels.Model model) {
        apply(lectern, model, ShopLecternData.getModelRotation(lectern.getLocation()));
    }

    /** Replace the model on a lectern (removes any existing one first) with an extra manual yaw. */
    public static void apply(Block lectern, LecternModels.Model model, int extraYaw) {
        remove(lectern);
        if (model == null) return;
        try {
            BlockFace face = lecternFacing(lectern);
            String rawSummon = model.summonFor(face);
            if (rawSummon == null) return;

            String tag = tagFor(lectern.getLocation());
            // Normalise the spawn point to the lectern-block centre (~ ~ ~); the
            // owner's manual offset (nudge buttons) does the fine placement.
            String summon = rawSummon.replaceFirst(
                    "(?i)summon\\s+(minecraft:)?block_display\\s+\\S+\\s+\\S+\\s+\\S+",
                    "summon block_display ~ ~ ~");
            double sc = model.scale > 0 ? model.scale : 1.0;
            if (sc != 1.0) {
                summon = scaleSummon(summon, sc);
            }
            int brace = summon.indexOf('{');
            if (brace < 0) return;
            String tagged = summon.substring(0, brace + 1) + "Tags:[\"" + tag + "\"]," + summon.substring(brace + 1);

            World world = lectern.getWorld();

            // Yaw applied to a single-command model to match the lectern facing.
            // Per-facing models are authored per direction, so they are never rotated.
            float yaw = model.hasPerFacing()
                    ? Float.NaN
                    : (((yawOf(face) - yawOf(model.facing) + extraYaw) % 360f) + 360f) % 360f;

            // The owner's fine-placement offset is stored in the model's default
            // frame. Rotate the horizontal (X/Z) part by the same yaw as the model
            // so the model stays centred on the lectern for every facing — it turns
            // in place "as if the lectern itself is turning", instead of orbiting.
            double[] off = ShopLecternData.getModelOffset(lectern.getLocation());
            // The horizontal centring offset scales with the model (the content sits
            // `scale * 0.5` from the origin), so multiply it by the scale too.
            double ox = off[0] * sc;
            double oz = off[2] * sc;
            double rx = ox;
            double rz = oz;
            if (!Float.isNaN(yaw)) {
                double rad = Math.toRadians(yaw);
                double cos = Math.cos(rad);
                double sin = Math.sin(rad);
                rx = ox * cos - oz * sin;
                rz = ox * sin + oz * cos;
            }
            double cx = lectern.getX() + 0.5 + rx;
            double cy = lectern.getY() + off[1];
            double cz = lectern.getZ() + 0.5 + rz;
            String cmd = "execute in " + dimensionKey(world)
                    + " positioned " + cx + " " + cy + " " + cz + " run " + tagged;
            SilentCommands.dispatch(cmd);
            Location center = new Location(world, cx, cy, cz);
            for (Entity e : world.getNearbyEntities(center, 3, 3, 3)) {
                if (e.getScoreboardTags().contains(tag)) {
                    finalizeTree(e, yaw);
                }
            }
            spawned.add(key(lectern.getLocation()));
        } catch (Throwable t) {
            EzChestShop.getPlugin().getLogger().warning("[LecternModel] apply failed: " + t.getMessage());
        }
    }

    private static void finalizeTree(Entity entity, float yaw) {
        try {
            // Ephemeral: never save to disk, so restarts / clear-lag can't duplicate them.
            entity.setPersistent(false);
        } catch (Throwable ignored) {
        }
        if (!Float.isNaN(yaw)) {
            try {
                entity.setRotation(yaw, 0f);
            } catch (Throwable ignored) {
            }
        }
        for (Entity passenger : new ArrayList<>(entity.getPassengers())) {
            finalizeTree(passenger, yaw);
        }
    }

    /** Remove the model (root + all its passengers) from a lectern. */
    public static void remove(Block lectern) {
        try {
            String tag = tagFor(lectern.getLocation());
            Location center = lectern.getLocation().add(0.5, 0.5, 0.5);
            for (Entity e : lectern.getWorld().getNearbyEntities(center, 3, 3, 3)) {
                if (e.getScoreboardTags().contains(tag)) {
                    removeTree(e);
                }
            }
        } catch (Throwable ignored) {
        }
        spawned.remove(key(lectern.getLocation()));
    }

    private static void removeTree(Entity entity) {
        for (Entity passenger : new ArrayList<>(entity.getPassengers())) {
            removeTree(passenger);
        }
        entity.remove();
    }

    /**
     * Re-evaluate a single lectern right now (used by the admin panel so model /
     * offset changes preview instantly while the owner is standing there).
     */
    public static void refresh(Block lectern) {
        remove(lectern);
        String id = ShopLecternData.getModel(lectern.getLocation());
        LecternModels.Model model = LecternModels.get(id);
        if (model != null && lectern.getType() == Material.LECTERN
                && anyPlayerWithin(lectern.getLocation())) {
            apply(lectern, model);
        }
    }

    private static boolean anyPlayerWithin(Location loc) {
        double d = Config.lectern_model_render_distance;
        double distSq = d * d;
        Location center = loc.clone().add(0.5, 0.5, 0.5);
        for (Player p : loc.getWorld().getPlayers()) {
            if (p.getLocation().distanceSquared(center) <= distSq) return true;
        }
        return false;
    }

    // ---- on-demand renderer ------------------------------------------------

    /**
     * Spawn each lectern's model only while a player is within render distance,
     * and despawn it once everyone leaves. Cheap: it walks the (small) set of
     * model lecterns, skips unloaded chunks, and only touches the world when a
     * model actually needs to appear or disappear.
     */
    public static void startRenderer() {
        if (!isSupported()) return;
        new BukkitRunnable() {
            @Override
            public void run() {
                Map<String, String> lecterns = ShopLecternData.allModelLecterns();
                for (Map.Entry<String, String> entry : lecterns.entrySet()) {
                    String k = entry.getKey();
                    Location loc = ShopLecternData.keyToLocation(k);
                    if (loc == null || loc.getWorld() == null) continue;

                    boolean chunkLoaded = loc.getWorld().isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4);
                    boolean isSpawned = spawned.contains(k);

                    if (!chunkLoaded) {
                        // Entities are non-persistent, so an unloaded chunk has already dropped them.
                        if (isSpawned) spawned.remove(k);
                        continue;
                    }

                    boolean near = anyPlayerWithin(loc);
                    Block block = loc.getBlock();
                    if (near && !isSpawned) {
                        if (block.getType() != Material.LECTERN) continue;
                        LecternModels.Model model = LecternModels.get(entry.getValue());
                        if (model != null) apply(block, model);
                    } else if (!near && isSpawned) {
                        remove(block);
                    }
                }
            }
        }.runTaskTimer(EzChestShop.getPlugin(), 40L, 20L); // check ~once per second
    }

    /** Remove every currently-spawned model (called on plugin disable). */
    public static void despawnAll() {
        for (String k : new ArrayList<>(spawned)) {
            Location loc = ShopLecternData.keyToLocation(k);
            if (loc != null && loc.getWorld() != null
                    && loc.getWorld().isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) {
                remove(loc.getBlock());
            }
        }
        spawned.clear();
    }
}
