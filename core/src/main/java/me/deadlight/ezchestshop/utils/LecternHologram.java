package me.deadlight.ezchestshop.utils;

import com.github.Anon8281.universalScheduler.scheduling.tasks.MyScheduledTask;
import me.deadlight.ezchestshop.EzChestShop;
import me.deadlight.ezchestshop.data.Config;
import me.deadlight.ezchestshop.guis.LecternShopFinderGUI;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Lectern;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A floating name above a lectern that holds a signed book — it shows the name
 * the book is titled with (the shop owner), and only while that owner actually
 * has shops in range. Uses the per-player packet hologram {@link ASHologram}, so
 * there is no real entity and it works on every supported version.
 * <p>
 * Rendering is on-demand: a lightweight ticker shows the hologram only to players
 * within view distance and hides it again once they leave. Lecterns are tracked
 * as chunks load and as books are placed/removed.
 */
public final class LecternHologram {

    private LecternHologram() {}

    /** lectern key -> owner name currently displayed. */
    private static final Map<String, String> tracked = new ConcurrentHashMap<>();
    /** lectern key -> (viewer uuid -> their hologram). */
    private static final Map<String, Map<UUID, ASHologram>> shown = new ConcurrentHashMap<>();

    private static MyScheduledTask task;

    public static boolean isEnabled() {
        return Config.lectern_finder_enabled && Config.lectern_hologram_enabled;
    }

    // ---- lifecycle ---------------------------------------------------------

    public static void start() {
        stop();
        if (!isEnabled()) return;
        task = EzChestShop.getScheduler().runTaskTimer(LecternHologram::tick, 40L, 10L);
    }

    public static void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        for (Map<UUID, ASHologram> viewers : shown.values()) {
            for (ASHologram holo : viewers.values()) holo.destroy();
        }
        shown.clear();
        tracked.clear();
    }

    // ---- tracking ----------------------------------------------------------

    /** (Re)evaluate a single lectern: track it if it holds a valid book, else drop it. */
    public static void refresh(Block block) {
        if (!isEnabled() || block == null) return;
        String key = key(block.getLocation());
        String owner = validOwner(block);
        if (owner == null) {
            untrack(key);
        } else {
            tracked.put(key, owner);
        }
    }

    /** Scan a freshly loaded chunk for lecterns holding valid signed books. */
    public static void scanChunk(org.bukkit.Chunk chunk) {
        if (!isEnabled() || chunk == null) return;
        try {
            for (org.bukkit.block.BlockState state : chunk.getTileEntities()) {
                if (state instanceof Lectern) {
                    refresh(state.getBlock());
                }
            }
        } catch (Throwable ignored) {
            // Some servers throw on bulk tile-entity access; just skip the scan.
        }
    }

    /** Forget every lectern in a chunk that is about to unload. */
    public static void forgetChunk(org.bukkit.Chunk chunk) {
        if (chunk == null) return;
        String prefix = chunk.getWorld().getName() + ":";
        int cx = chunk.getX();
        int cz = chunk.getZ();
        for (String key : tracked.keySet()) {
            if (!key.startsWith(prefix)) continue;
            Location loc = keyToLocation(key);
            if (loc != null && (loc.getBlockX() >> 4) == cx && (loc.getBlockZ() >> 4) == cz) {
                untrack(key);
            }
        }
    }

    public static void untrack(Location location) {
        untrack(key(location));
    }

    private static void untrack(String key) {
        tracked.remove(key);
        Map<UUID, ASHologram> viewers = shown.remove(key);
        if (viewers != null) {
            for (ASHologram holo : viewers.values()) holo.destroy();
        }
    }

    /** Drop a leaving player's holograms so nothing lingers. */
    public static void removeViewer(UUID playerId) {
        for (Map<UUID, ASHologram> viewers : shown.values()) {
            ASHologram holo = viewers.remove(playerId);
            if (holo != null) holo.destroy();
        }
    }

    // ---- rendering ---------------------------------------------------------

    private static void tick() {
        if (!isEnabled()) {
            stop();
            return;
        }
        double distance = Config.lectern_model_render_distance;
        double distSq = distance * distance;

        for (Map.Entry<String, String> entry : tracked.entrySet()) {
            String key = entry.getKey();
            Location loc = keyToLocation(key);
            if (loc == null || loc.getWorld() == null || !loc.getWorld().isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) {
                continue;
            }
            // Re-validate: the book may have been removed or the shops may be gone.
            String owner = validOwner(loc.getBlock());
            if (owner == null) {
                untrack(key);
                continue;
            }
            if (!owner.equals(entry.getValue())) {
                tracked.put(key, owner);
                // name changed -> drop existing holograms so they respawn renamed
                Map<UUID, ASHologram> old = shown.remove(key);
                if (old != null) for (ASHologram h : old.values()) h.destroy();
            }

            Location holoLoc = loc.clone().add(0.5, 1.2, 0.5);
            String text = Utils.colorify(Config.lectern_hologram_text.replace("%owner%", owner));
            Map<UUID, ASHologram> viewers = shown.computeIfAbsent(key, k -> new ConcurrentHashMap<>());
            World world = loc.getWorld();

            for (Player player : world.getPlayers()) {
                boolean inRange = player.getLocation().distanceSquared(holoLoc) <= distSq;
                ASHologram holo = viewers.get(player.getUniqueId());
                if (inRange && holo == null) {
                    viewers.put(player.getUniqueId(), new ASHologram(player, text, holoLoc));
                } else if (!inRange && holo != null) {
                    holo.destroy();
                    viewers.remove(player.getUniqueId());
                }
            }
            // Clean up holograms for players who changed worlds / logged off.
            viewers.entrySet().removeIf(e -> {
                Player p = org.bukkit.Bukkit.getPlayer(e.getKey());
                if (p == null || !p.isOnline() || !p.getWorld().equals(world)) {
                    e.getValue().destroy();
                    return true;
                }
                return false;
            });
        }
    }

    // ---- helpers -----------------------------------------------------------

    /** The owner name to show, or null if this lectern shouldn't have a hologram. */
    private static String validOwner(Block block) {
        if (block == null || block.getType() != Material.LECTERN) return null;
        if (!(block.getState() instanceof Lectern)) return null;
        Lectern lectern = (Lectern) block.getState();
        ItemStack book = lectern.getInventory().getItem(0);
        if (book == null || !(book.getItemMeta() instanceof BookMeta)) return null;
        String title = ((BookMeta) book.getItemMeta()).getTitle();
        if (title == null || title.trim().isEmpty()) return null;
        title = title.trim();
        // Only show for books whose title matches an owner with shops in range.
        if (!LecternShopFinderGUI.hasMatchingShop(block.getLocation(), title)) return null;
        return title;
    }

    private static String key(Location loc) {
        return loc.getWorld().getName() + ":" + loc.getBlockX() + ":" + loc.getBlockY() + ":" + loc.getBlockZ();
    }

    private static Location keyToLocation(String key) {
        try {
            int i3 = key.lastIndexOf(':');
            int i2 = key.lastIndexOf(':', i3 - 1);
            int i1 = key.lastIndexOf(':', i2 - 1);
            String worldName = key.substring(0, i1);
            World world = org.bukkit.Bukkit.getWorld(worldName);
            if (world == null) return null;
            int x = Integer.parseInt(key.substring(i1 + 1, i2));
            int y = Integer.parseInt(key.substring(i2 + 1, i3));
            int z = Integer.parseInt(key.substring(i3 + 1));
            return new Location(world, x, y, z);
        } catch (Exception e) {
            return null;
        }
    }
}
