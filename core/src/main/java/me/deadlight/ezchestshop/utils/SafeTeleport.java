package me.deadlight.ezchestshop.utils;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.util.Vector;

import java.util.EnumSet;
import java.util.Set;

/**
 * Finds a safe standing location next to a shop block to teleport a player to.
 * "Safe" = two passable, non-liquid blocks (feet + head) with a solid, non-hazard
 * block underneath, and none of the three being a hazard (lava, fire, cactus,
 * powder snow, cobweb, portals, …). This keeps players from being teleported
 * inside a wall, into water/lava, or onto a trap block.
 */
public final class SafeTeleport {

    private SafeTeleport() {}

    private static final int[][] OFFSETS = {
            {1, 0}, {-1, 0}, {0, 1}, {0, -1},
            {1, 1}, {1, -1}, {-1, 1}, {-1, -1}
    };

    /** Blocks that hurt / trap the player if they stand in or on them. */
    private static final Set<Material> HAZARDS = EnumSet.noneOf(Material.class);
    static {
        addIfPresent("LAVA", "FIRE", "SOUL_FIRE", "MAGMA_BLOCK", "CACTUS", "CAMPFIRE",
                "SOUL_CAMPFIRE", "SWEET_BERRY_BUSH", "WITHER_ROSE", "POWDER_SNOW", "COBWEB",
                "NETHER_PORTAL", "END_PORTAL", "END_GATEWAY", "LAVA_CAULDRON", "POINTED_DRIPSTONE");
    }

    private static void addIfPresent(String... names) {
        for (String name : names) {
            try {
                HAZARDS.add(Material.valueOf(name));
            } catch (IllegalArgumentException ignored) {
                // Not on this MC version – skip it.
            }
        }
    }

    /**
     * @return a safe location facing the shop, or a best-effort fallback just
     *         above the shop block if nothing better is found.
     */
    public static Location findSafeSpot(Block shopBlock) {
        World world = shopBlock.getWorld();
        Location shopCenter = shopBlock.getLocation().add(0.5, 0.5, 0.5);

        for (int[] off : OFFSETS) {
            int baseX = shopBlock.getX() + off[0];
            int baseZ = shopBlock.getZ() + off[1];
            // Search a few Y levels around the shop for solid ground with 2 clear above.
            for (int dy = 1; dy >= -2; dy--) {
                int y = shopBlock.getY() + dy;
                Block ground = world.getBlockAt(baseX, y - 1, baseZ);
                Block feet = world.getBlockAt(baseX, y, baseZ);
                Block head = world.getBlockAt(baseX, y + 1, baseZ);
                if (isStandable(ground) && isClear(feet) && isClear(head)) {
                    Location spot = new Location(world, baseX + 0.5, y, baseZ + 0.5);
                    face(spot, shopCenter);
                    return spot;
                }
            }
        }

        // Fallback: stand on top of the shop block (still better than suffocating).
        Location fallback = shopBlock.getLocation().add(0.5, 1, 0.5);
        face(fallback, shopCenter);
        return fallback;
    }

    /**
     * Is this an arbitrary destination (e.g. a player-warp point) safe to arrive at?
     * Checks the feet + head blocks and the ground for hazards / liquids / suffocation.
     * Locations without a world are treated as unsafe.
     */
    public static boolean isSafeDestination(Location location) {
        if (location == null || location.getWorld() == null) return false;
        World world = location.getWorld();
        Block feet = world.getBlockAt(location.getBlockX(), location.getBlockY(), location.getBlockZ());
        Block head = feet.getRelative(0, 1, 0);
        Block ground = feet.getRelative(0, -1, 0);
        if (!isClear(feet) || !isClear(head)) return false;
        // Ground may be air (player warps can float / have a slab); only reject an
        // actively harmful block under the feet.
        return !isHazard(ground);
    }

    /** Solid block a player can stand on that won't hurt them. */
    private static boolean isStandable(Block block) {
        return block.getType().isSolid() && !isHazard(block);
    }

    /** A block the player's body can occupy: passable, not a liquid, not a hazard. */
    private static boolean isClear(Block block) {
        if (isHazard(block)) return false;
        if (isLiquid(block)) return false;
        return isPassable(block);
    }

    private static boolean isHazard(Block block) {
        return HAZARDS.contains(block.getType());
    }

    private static boolean isLiquid(Block block) {
        Material type = block.getType();
        if (type == Material.WATER || type == Material.LAVA) return true;
        try {
            return block.isLiquid();
        } catch (NoSuchMethodError old) {
            return false;
        }
    }

    private static boolean isPassable(Block block) {
        try {
            return block.isPassable();
        } catch (NoSuchMethodError old) {
            return !block.getType().isSolid();
        }
    }

    /**
     * Move the player to the destination. Paper/Folia only allow cross-region
     * teleports through the async API, so use it when it exists and fall back to
     * the plain Spigot teleport otherwise.
     */
    public static void perform(org.bukkit.entity.Player player, Location destination) {
        try {
            java.lang.reflect.Method async = player.getClass().getMethod("teleportAsync", Location.class);
            async.invoke(player, destination);
        } catch (Throwable noAsyncApi) {
            player.teleport(destination);
        }
    }

    private static void face(Location from, Location target) {
        Vector dir = target.toVector().subtract(from.toVector());
        if (dir.lengthSquared() > 0) {
            from.setDirection(dir);
        }
    }
}
