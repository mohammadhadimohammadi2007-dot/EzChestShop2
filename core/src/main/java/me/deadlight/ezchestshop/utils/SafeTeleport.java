package me.deadlight.ezchestshop.utils;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.util.Vector;

/**
 * Finds a safe standing location next to a shop block to teleport a player to.
 * "Safe" = two passable blocks (feet + head) with a solid block underneath, so
 * the player doesn't suffocate or fall.
 */
public final class SafeTeleport {

    private SafeTeleport() {}

    private static final int[][] OFFSETS = {
            {1, 0}, {-1, 0}, {0, 1}, {0, -1},
            {1, 1}, {1, -1}, {-1, 1}, {-1, -1}
    };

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
            // Search a few Y levels around the shop for solid ground with 2 air above.
            for (int dy = 1; dy >= -2; dy--) {
                int y = shopBlock.getY() + dy;
                Block ground = world.getBlockAt(baseX, y - 1, baseZ);
                Block feet = world.getBlockAt(baseX, y, baseZ);
                Block head = world.getBlockAt(baseX, y + 1, baseZ);
                if (isSolid(ground) && isPassable(feet) && isPassable(head)) {
                    Location spot = new Location(world, baseX + 0.5, y, baseZ + 0.5);
                    face(spot, shopCenter);
                    return spot;
                }
            }
        }

        // Fallback: stand on top of the shop block.
        Location fallback = shopBlock.getLocation().add(0.5, 1, 0.5);
        face(fallback, shopCenter);
        return fallback;
    }

    private static void face(Location from, Location target) {
        Vector dir = target.toVector().subtract(from.toVector());
        if (dir.lengthSquared() > 0) {
            from.setDirection(dir);
        }
    }

    private static boolean isSolid(Block block) {
        return block.getType().isSolid();
    }

    private static boolean isPassable(Block block) {
        try {
            return block.isPassable();
        } catch (NoSuchMethodError old) {
            // Extremely old API fallback.
            return !block.getType().isSolid();
        }
    }
}
