package me.deadlight.ezchestshop.utils;

import me.deadlight.ezchestshop.EzChestShop;
import me.deadlight.ezchestshop.data.Config;
import me.deadlight.ezchestshop.events.PlayerTransactEvent;
import org.bukkit.Location;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Simple, human-readable "who bought what" logger. Every buy/sell is appended to
 * a daily file under <code>plugins/EzChestShop2/logs/</code> and optionally
 * echoed to the console. Writing happens asynchronously so it never touches the
 * main-thread transaction path.
 * <p>
 * A daily file is trivial to grep and needs no database, which is why this is a
 * flat log rather than the old (removed) per-shop transaction table.
 */
public final class PurchaseLogger {

    private PurchaseLogger() {}

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    /** Record a transaction from the central {@link PlayerTransactEvent}. */
    public static void log(PlayerTransactEvent event) {
        if (!Config.logging_enabled) return;
        try {
            String customer = safeName(event.getCustomer() == null ? null : event.getCustomer().getName());
            String owner = safeName(event.getOwner() == null ? null : event.getOwner().getName());
            String item = plainItemName(event);
            String line = String.format("%s | %-4s | %s | item=%s x%d | price=%s %s | owner=%s | %s",
                    LocalDateTime.now().format(TIME),
                    event.isBuy() ? "BUY" : "SELL",
                    "player=" + customer,
                    item,
                    event.getCount(),
                    trimNumber(event.getPrice()),
                    Config.currency,
                    owner,
                    locationString(event.getContainerBlock().getLocation()));
            write(line);
        } catch (Throwable ignored) {
            // Logging must never break a transaction.
        }
    }

    /** Record a server-shop (spawner/head shop) transaction, which has no chest block. */
    public static void logServer(org.bukkit.entity.Player player, boolean isBuy, String itemName, int count, double price) {
        if (!Config.logging_enabled) return;
        try {
            String line = String.format("%s | %-4s | player=%s | item=%s x%d | price=%s %s | owner=SERVER | server-shop",
                    LocalDateTime.now().format(TIME),
                    isBuy ? "BUY" : "SELL",
                    safeName(player == null ? null : player.getName()),
                    itemName == null ? "?" : itemName,
                    count,
                    trimNumber(price),
                    Config.currency);
            write(line);
        } catch (Throwable ignored) {
        }
    }

    private static void write(String line) {
        boolean toConsole = Config.logging_to_console;
        boolean toFile = Config.logging_to_file;
        if (!toConsole && !toFile) return;

        Runnable task = () -> {
            if (toConsole) {
                EzChestShop.getPlugin().getLogger().info("[purchase] " + line);
            }
            if (toFile) {
                try {
                    File dir = new File(EzChestShop.getPlugin().getDataFolder(), "logs");
                    if (!dir.exists()) dir.mkdirs();
                    File file = new File(dir, "transactions-" + LocalDate.now().format(DATE) + ".log");
                    Files.write(file.toPath(), (line + System.lineSeparator()).getBytes(StandardCharsets.UTF_8),
                            StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                } catch (IOException ignored) {
                }
            }
        };
        try {
            EzChestShop.getScheduler().runTaskAsynchronously(task);
        } catch (Throwable notAsync) {
            task.run();
        }
    }

    /** Read the last {@code limit} lines of today's log (newest first), for the admin GUI/command. */
    public static List<String> tail(int limit) {
        List<String> result = new ArrayList<>();
        try {
            File file = new File(new File(EzChestShop.getPlugin().getDataFolder(), "logs"),
                    "transactions-" + LocalDate.now().format(DATE) + ".log");
            if (!file.exists()) return result;
            List<String> all = Files.readAllLines(file.toPath(), StandardCharsets.UTF_8);
            Collections.reverse(all);
            for (String s : all) {
                if (result.size() >= limit) break;
                if (!s.trim().isEmpty()) result.add(s);
            }
        } catch (IOException ignored) {
        }
        return result;
    }

    private static String plainItemName(PlayerTransactEvent event) {
        try {
            if (event.getItem() != null && event.getItem().getItemMeta() != null
                    && event.getItem().getItemMeta().hasDisplayName()) {
                return org.bukkit.ChatColor.stripColor(event.getItem().getItemMeta().getDisplayName());
            }
        } catch (Throwable ignored) {
        }
        try {
            return org.bukkit.ChatColor.stripColor(event.getItemName());
        } catch (Throwable ignored) {
            return event.getItem() == null ? "?" : event.getItem().getType().name();
        }
    }

    private static String safeName(String name) {
        return name == null ? "?" : name;
    }

    private static String trimNumber(double value) {
        if (value == Math.floor(value) && !Double.isInfinite(value)) {
            return String.valueOf((long) value);
        }
        return String.valueOf(value);
    }

    private static String locationString(Location loc) {
        if (loc == null || loc.getWorld() == null) return "?";
        return loc.getWorld().getName() + " " + loc.getBlockX() + "," + loc.getBlockY() + "," + loc.getBlockZ();
    }
}
