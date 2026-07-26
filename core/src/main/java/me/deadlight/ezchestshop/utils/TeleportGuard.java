package me.deadlight.ezchestshop.utils;

import com.github.Anon8281.universalScheduler.scheduling.tasks.MyScheduledTask;
import me.deadlight.ezchestshop.EzChestShop;
import me.deadlight.ezchestshop.data.ShopSystemConfig;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Rate-limits the "teleport to shop" button: an optional stand-still warm-up
 * before the teleport fires, and a cooldown afterwards so players can't chain
 * teleports across the map instantly.
 * <p>
 * Both are configured in <code>shop-system/shop.yml</code> and can be bypassed
 * with the configured permission.
 */
public final class TeleportGuard {

    private TeleportGuard() {}

    /** player -> millis timestamp at which the next teleport becomes allowed. */
    private static final Map<UUID, Long> cooldowns = new HashMap<>();
    /** player -> running warm-up task, so a second click doesn't start a second countdown. */
    private static final Map<UUID, MyScheduledTask> warmups = new HashMap<>();

    private static final long WARMUP_CHECK_TICKS = 4L;

    /** Seconds left on the player's teleport cooldown, 0 when they may teleport now. */
    public static long remainingCooldown(Player player) {
        if (bypasses(player)) return 0;
        Long until = cooldowns.get(player.getUniqueId());
        if (until == null) return 0;
        long remaining = until - System.currentTimeMillis();
        return remaining <= 0 ? 0 : (remaining + 999) / 1000;
    }

    public static boolean isWarmingUp(Player player) {
        return warmups.containsKey(player.getUniqueId());
    }

    /** Forget everything about a player (called when they leave the server). */
    public static void clear(UUID playerId) {
        stop(playerId, warmups.get(playerId));
        cooldowns.remove(playerId);
    }

    /**
     * Run {@code onTeleport} once the player is allowed to teleport: immediately
     * when there is no warm-up, otherwise after the countdown finishes without
     * the player moving away.
     *
     * @return false when the request was rejected (cooldown / already warming up);
     *         the player has already been told why.
     */
    public static boolean request(Player player, Runnable onTeleport) {
        UUID id = player.getUniqueId();

        if (isWarmingUp(player)) {
            message(player, "&eYou are already teleporting.");
            return false;
        }

        long remaining = remainingCooldown(player);
        if (remaining > 0) {
            message(player, "&cYou must wait &f" + remaining + "s &cbefore teleporting again.");
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.8f);
            return false;
        }

        int warmupSeconds = bypasses(player) ? 0 : Math.max(0, ShopSystemConfig.teleportWarmupSeconds);
        if (warmupSeconds <= 0) {
            complete(player, onTeleport);
            return true;
        }

        player.closeInventory();
        message(player, "&7Teleporting in &f" + warmupSeconds + "s&7"
                + (ShopSystemConfig.teleportCancelOnMove ? " — don't move." : "."));

        Location origin = player.getLocation().clone();
        long deadline = System.currentTimeMillis() + warmupSeconds * 1000L;

        // The task needs to cancel itself, so it is handed to the runnable through a holder.
        final MyScheduledTask[] self = new MyScheduledTask[1];
        Runnable countdown = new Runnable() {
            @Override
            public void run() {
                if (!player.isOnline()) {
                    stop(id, self[0]);
                    return;
                }
                if (ShopSystemConfig.teleportCancelOnMove && hasMoved(origin, player.getLocation())) {
                    stop(id, self[0]);
                    message(player, "&cTeleport cancelled — you moved.");
                    player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.8f);
                    return;
                }

                long left = deadline - System.currentTimeMillis();
                if (left > 0) {
                    actionBar(player, "&7Teleporting in &f" + ((left + 999) / 1000) + "s");
                    return;
                }

                stop(id, self[0]);
                complete(player, onTeleport);
            }
        };

        self[0] = EzChestShop.getScheduler().runTaskTimer(player, countdown, WARMUP_CHECK_TICKS, WARMUP_CHECK_TICKS);
        warmups.put(id, self[0]);
        return true;
    }

    /** Apply the cooldown and hand control back to the caller's teleport logic. */
    private static void complete(Player player, Runnable onTeleport) {
        int cooldownSeconds = bypasses(player) ? 0 : Math.max(0, ShopSystemConfig.teleportCooldownSeconds);
        if (cooldownSeconds > 0) {
            cooldowns.put(player.getUniqueId(), System.currentTimeMillis() + cooldownSeconds * 1000L);
        }
        onTeleport.run();
    }

    private static void stop(UUID playerId, MyScheduledTask task) {
        warmups.remove(playerId);
        if (task != null) task.cancel();
    }

    private static boolean hasMoved(Location origin, Location current) {
        if (current.getWorld() == null || !current.getWorld().equals(origin.getWorld())) return true;
        return origin.getBlockX() != current.getBlockX()
                || origin.getBlockY() != current.getBlockY()
                || origin.getBlockZ() != current.getBlockZ();
    }

    private static boolean bypasses(Player player) {
        String permission = ShopSystemConfig.teleportBypassPermission;
        return permission != null && !permission.trim().isEmpty() && player.hasPermission(permission.trim());
    }

    private static void message(Player player, String text) {
        player.sendMessage(Utils.colorify(text));
    }

    private static void actionBar(Player player, String text) {
        try {
            player.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(Utils.colorify(text)));
        } catch (Throwable ignored) {
            // Action bars are cosmetic – older/odd servers just don't get them.
        }
    }
}
