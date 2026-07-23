package me.deadlight.ezchestshop.data;

import me.deadlight.ezchestshop.EzChestShop;
import me.deadlight.ezchestshop.utils.objects.EzShop;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.TileState;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Converts a player's chest shops back into plain chests when the owner has been
 * offline longer than their allowed number of days, to keep the shop count (and
 * server load) down. The allowed days per player are captured while they are
 * online (the highest matching rank permission, else the default) and stored in
 * {@code expiry.yml}. Only shops in currently-loaded chunks are converted, so no
 * chunks are force-loaded.
 */
public class ShopExpiry {

    private static final String[] KEYS = {
            "owner", "buy", "sell", "item", "msgtoggle", "dbuy", "dsell",
            "admins", "shareincome", "adminshop", "rotation"
    };

    private static final Map<UUID, Integer> allowedDays = new HashMap<>();
    private static File file;
    private static FileConfiguration config;
    private static BukkitTask task;

    public static void load() {
        allowedDays.clear();
        file = new File(EzChestShop.getPlugin().getDataFolder(), "expiry.yml");
        config = YamlConfiguration.loadConfiguration(file);
        if (config.isConfigurationSection("players")) {
            for (String key : config.getConfigurationSection("players").getKeys(false)) {
                try {
                    allowedDays.put(UUID.fromString(key), config.getInt("players." + key));
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
    }

    /** Capture the player's allowed days from their rank while they are online. */
    public static void recordPlayer(Player player) {
        if (!Config.shop_expiry_enabled) return;
        int days = Config.shop_expiry_default_days;
        for (Map.Entry<String, Integer> entry : Config.shop_expiry_ranks.entrySet()) {
            if (player.hasPermission(entry.getKey())) {
                days = Math.max(days, entry.getValue());
            }
        }
        allowedDays.put(player.getUniqueId(), days);
        if (config != null) {
            config.set("players." + player.getUniqueId(), days);
            save();
        }
    }

    private static int allowedDaysFor(UUID uuid) {
        return allowedDays.getOrDefault(uuid, Config.shop_expiry_default_days);
    }

    /** (Re)start the periodic scan according to config. */
    public static void restart() {
        stop();
        if (!Config.shop_expiry_enabled) return;
        long intervalTicks = Math.max(5, Config.shop_expiry_interval_minutes) * 60L * 20L;
        task = Bukkit.getScheduler().runTaskTimer(EzChestShop.getPlugin(), ShopExpiry::scan, intervalTicks, intervalTicks);
    }

    public static void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    /** Main-thread scan: convert expired shops in loaded chunks to plain chests. */
    public static void scan() {
        if (!Config.shop_expiry_enabled) return;
        long now = System.currentTimeMillis();
        List<Location> toConvert = new ArrayList<>();
        for (EzShop shop : ShopContainer.getShops()) {
            try {
                Location loc = shop.getLocation();
                if (loc == null || loc.getWorld() == null) continue;
                if (!loc.getChunk().isLoaded()) continue; // never force-load
                OfflinePlayer owner = Bukkit.getOfflinePlayer(shop.getOwnerID());
                if (owner.isOnline()) continue;
                long last = owner.getLastPlayed();
                if (last <= 0) continue; // unknown last-online -> leave it be
                long maxMillis = allowedDaysFor(shop.getOwnerID()) * 86_400_000L;
                if (now - last > maxMillis) {
                    toConvert.add(loc);
                }
            } catch (Exception ignored) {
            }
        }
        for (Location loc : toConvert) {
            convertToChest(loc);
        }
        if (!toConvert.isEmpty()) {
            EzChestShop.getPlugin().getLogger().info("[ShopExpiry] Converted " + toConvert.size()
                    + " inactive shop(s) back into chests.");
        }
    }

    /** Strip the shop data off the block (keeping the chest + its contents) and untrack it. */
    private static void convertToChest(Location loc) {
        try {
            Block block = loc.getBlock();
            BlockState state = block.getState();
            if (state instanceof TileState) {
                PersistentDataContainer c = ((TileState) state).getPersistentDataContainer();
                for (String k : KEYS) {
                    c.remove(new NamespacedKey(EzChestShop.DATA_NAMESPACE, k));
                }
                state.update();
            }
            ShopContainer.deleteShop(loc);
        } catch (Exception e) {
            EzChestShop.getPlugin().getLogger().log(Level.WARNING, "[ShopExpiry] convert failed: " + e.getMessage());
        }
    }

    private static void save() {
        if (config == null || file == null) return;
        try {
            config.save(file);
        } catch (Exception e) {
            EzChestShop.getPlugin().getLogger().warning("[ShopExpiry] Could not save expiry.yml: " + e.getMessage());
        }
    }
}
