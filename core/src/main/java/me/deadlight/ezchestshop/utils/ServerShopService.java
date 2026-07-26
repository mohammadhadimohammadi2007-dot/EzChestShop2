package me.deadlight.ezchestshop.utils;

import me.deadlight.ezchestshop.EzChestShop;
import me.deadlight.ezchestshop.data.Config;
import me.deadlight.ezchestshop.data.ShopSystemConfig.ServerItem;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Map;

/**
 * Buy/sell + delivery logic for the server-run <code>/shop</code> categories
 * (e.g. the spawner and head shops). Stock is infinite; the server is the
 * counterparty, so no chest inventory is involved.
 * <p>
 * Delivery of a bought item can hand the player the item, run a configured
 * console command, or both — which is what lets a category sell things another
 * plugin owns (custom mob spawners, database heads, …).
 */
public final class ServerShopService {

    private ServerShopService() {}

    // ---- Buying -----------------------------------------------------------

    /** Total the buyer pays (price + buy tax) for {@code units} of the item. */
    public static double buyTotal(ServerItem item, int units) {
        double base = item.buy * units;
        return base + TaxManager.getBuyTax(base);
    }

    /**
     * Buy {@code units} of a server item. Charges the player and delivers.
     * Runs on the main thread.
     */
    public static boolean buy(Player player, ServerItem item, int units) {
        if (item == null || !item.isBuyable() || units < 1) {
            player.sendMessage(Utils.colorify("&cThis item is not for sale."));
            return false;
        }
        double total = buyTotal(item, units);
        OfflinePlayer op = Bukkit.getOfflinePlayer(player.getUniqueId());
        if (!has(op, total)) {
            player.sendMessage(Utils.colorify("&cYou can't afford that (&f"
                    + Utils.formatNumber(total, Utils.FormatType.GUI) + " " + Config.currency + "&c)."));
            player.playSound(player.getLocation(), org.bukkit.Sound.BLOCK_NOTE_BLOCK_IRON_XYLOPHONE, 0.5f, 0.5f);
            return false;
        }
        // Item delivery must physically fit if we're giving an item.
        int totalItems = item.amount * units;
        if (item.deliversItem() && !Utils.hasEnoughSpace(player, totalItems, item.buildItem(1))) {
            player.sendMessage(Utils.colorify("&cYour inventory is too full."));
            player.playSound(player.getLocation(), org.bukkit.Sound.BLOCK_NOTE_BLOCK_IRON_XYLOPHONE, 0.5f, 0.5f);
            return false;
        }

        withdraw(op, total);
        double buyTax = TaxManager.getBuyTax(item.buy * units);
        TaxManager.collect(buyTax);
        deliver(player, item, units);

        player.sendMessage(Utils.colorify("&aBought &f" + totalItems + "x " + displayName(item)
                + " &afor &f" + Utils.formatNumber(total, Utils.FormatType.GUI) + " " + Config.currency + "&a."));
        player.playSound(player.getLocation(), org.bukkit.Sound.BLOCK_NOTE_BLOCK_BELL, 0.5f, 0.5f);
        PurchaseLogger.logServer(player, true, plainName(item), totalItems, item.buy * units);
        return true;
    }

    // ---- Selling ----------------------------------------------------------

    /** What the seller receives (sell price minus sell tax) for {@code units}. */
    public static double sellPayout(ServerItem item, int units) {
        return TaxManager.displaySellPrice(item.sell * units);
    }

    /** Sell {@code units} of a server item from the player's inventory to the server. */
    public static boolean sell(Player player, ServerItem item, int units) {
        if (item == null || !item.isSellable() || units < 1) {
            player.sendMessage(Utils.colorify("&cThe server isn't buying that."));
            return false;
        }
        int totalItems = item.amount * units;
        ItemStack match = item.buildItem(1);
        match.setAmount(1);
        if (!Utils.containsAtLeast(player.getInventory(), match, totalItems)) {
            player.sendMessage(Utils.colorify("&cYou don't have &f" + totalItems + "x " + displayName(item) + "&c."));
            player.playSound(player.getLocation(), org.bukkit.Sound.BLOCK_NOTE_BLOCK_IRON_XYLOPHONE, 0.5f, 0.5f);
            return false;
        }
        ItemStack toRemove = match.clone();
        toRemove.setAmount(totalItems);
        Utils.removeItem(player.getInventory(), toRemove);

        double payout = sellPayout(item, units);
        double sellTax = TaxManager.getSellTax(item.sell * units);
        deposit(Bukkit.getOfflinePlayer(player.getUniqueId()), payout);
        TaxManager.collect(sellTax);

        player.sendMessage(Utils.colorify("&aSold &f" + totalItems + "x " + displayName(item)
                + " &afor &f" + Utils.formatNumber(payout, Utils.FormatType.GUI) + " " + Config.currency + "&a."));
        player.playSound(player.getLocation(), org.bukkit.Sound.BLOCK_NOTE_BLOCK_BELL, 0.5f, 0.5f);
        PurchaseLogger.logServer(player, false, plainName(item), totalItems, item.sell * units);
        return true;
    }

    // ---- Delivery ---------------------------------------------------------

    /**
     * Hand over a purchase: give the item(s) and/or run the delivery command,
     * per the item's {@code deliver.mode}. Overflow items are dropped at the
     * player's feet. Used by both a purchase and the manual /ecsadmin deliver.
     */
    public static void deliver(Player player, ServerItem item, int units) {
        int totalItems = item.amount * units;
        if (item.deliversItem()) {
            giveItems(player, item.buildItem(1), totalItems);
        }
        if (item.runsCommand()) {
            String command = item.deliverCommand
                    .replace("%player%", player.getName())
                    .replace("%amount%", String.valueOf(totalItems))
                    .replace("%units%", String.valueOf(units))
                    .replace("%item%", item.id);
            Bukkit.getScheduler().runTask(EzChestShop.getPlugin(), () ->
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command));
        }
    }

    private static void giveItems(Player player, ItemStack single, int total) {
        int max = Math.max(1, single.getMaxStackSize());
        int remaining = total;
        while (remaining > 0) {
            ItemStack stack = single.clone();
            int give = Math.min(max, remaining);
            stack.setAmount(give);
            Map<Integer, ItemStack> overflow = player.getInventory().addItem(stack);
            for (ItemStack leftover : overflow.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), leftover);
            }
            remaining -= give;
        }
    }

    // ---- Money helpers (respect the XP economy toggle) --------------------

    private static boolean has(OfflinePlayer op, double amount) {
        if (Config.useXP) return XPEconomy.has(op, amount);
        Economy econ = EzChestShop.getEconomy();
        return econ != null && econ.getBalance(op) >= amount;
    }

    private static void withdraw(OfflinePlayer op, double amount) {
        if (Config.useXP) {
            XPEconomy.withDrawPlayer(op, amount);
        } else {
            Economy econ = EzChestShop.getEconomy();
            if (econ != null) econ.withdrawPlayer(op, amount);
        }
    }

    private static void deposit(OfflinePlayer op, double amount) {
        if (Config.useXP) {
            XPEconomy.depositPlayer(op, amount);
        } else {
            Economy econ = EzChestShop.getEconomy();
            if (econ != null) econ.depositPlayer(op, amount);
        }
    }

    private static String displayName(ServerItem item) {
        if (item.name != null) return item.name;
        return Utils.getFinalItemName(item.buildItem(1));
    }

    private static String plainName(ServerItem item) {
        return org.bukkit.ChatColor.stripColor(displayName(item));
    }
}
