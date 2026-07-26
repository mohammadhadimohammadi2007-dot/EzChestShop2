package me.deadlight.ezchestshop.utils;

import me.deadlight.ezchestshop.EzChestShop;
import me.deadlight.ezchestshop.data.ShopContainer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.TileState;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.UUID;

/**
 * Shared buy/sell execution used by the lectern finder and the /shop browser.
 * Everything is re-read live from the shop block and routed through the
 * single-threaded {@link ShopContainer} methods, so it inherits the same
 * stock re-check and dupe-safety as the normal shop GUIs. Call on the main thread.
 */
public final class ShopTransactions {

    private ShopTransactions() {}

    private static NamespacedKey key(String name) {
        return new NamespacedKey(EzChestShop.DATA_NAMESPACE, name);
    }

    /** @return the live PDC of the shop block, or null if it's not a shop anymore. */
    private static PersistentDataContainer live(Location shopLoc) {
        Block block = shopLoc.getBlock();
        if (!ShopContainer.isShop(block.getLocation())) return null;
        BlockState state = block.getState();
        if (!(state instanceof TileState)) return null;
        PersistentDataContainer pdc = ((TileState) state).getPersistentDataContainer();
        if (!pdc.has(key("owner"), PersistentDataType.STRING)) return null;
        return pdc;
    }

    public static boolean isBuyEnabled(PersistentDataContainer pdc) {
        Integer dbuy = pdc.get(key("dbuy"), PersistentDataType.INTEGER);
        Double buy = pdc.get(key("buy"), PersistentDataType.DOUBLE);
        return !(dbuy != null && dbuy == 1) && buy != null && buy > 0;
    }

    public static boolean isSellEnabled(PersistentDataContainer pdc) {
        Integer dsell = pdc.get(key("dsell"), PersistentDataType.INTEGER);
        Double sell = pdc.get(key("sell"), PersistentDataType.DOUBLE);
        return !(dsell != null && dsell == 1) && sell != null && sell > 0;
    }

    /** Buy {@code amount} items from the shop, charging an optional extra fee. */
    public static void buy(Player player, Location shopLoc, int amount, double extraFee) {
        PersistentDataContainer pdc = live(shopLoc);
        if (pdc == null) {
            player.sendMessage(Utils.colorify("&cThat shop no longer exists."));
            return;
        }
        if (!isBuyEnabled(pdc)) {
            player.sendMessage(Utils.colorify("&cBuying is disabled for this shop."));
            return;
        }
        if (amount < 1) return;
        ItemStack item = Utils.decodeItem(pdc.get(key("item"), PersistentDataType.STRING));
        if (item == null) return;
        double unit = pdc.get(key("buy"), PersistentDataType.DOUBLE);
        OfflinePlayer owner = Bukkit.getOfflinePlayer(UUID.fromString(pdc.get(key("owner"), PersistentDataType.STRING)));
        ShopContainer.buyItem(shopLoc.getBlock(), unit * amount, amount, item, player, owner, pdc, extraFee);
    }

    /** Sell {@code amount} items to the shop. */
    public static void sell(Player player, Location shopLoc, int amount) {
        PersistentDataContainer pdc = live(shopLoc);
        if (pdc == null) {
            player.sendMessage(Utils.colorify("&cThat shop no longer exists."));
            return;
        }
        if (!isSellEnabled(pdc)) {
            player.sendMessage(Utils.colorify("&cThis shop is not buying this item."));
            return;
        }
        if (amount < 1) return;
        ItemStack item = Utils.decodeItem(pdc.get(key("item"), PersistentDataType.STRING));
        if (item == null) return;
        double unit = pdc.get(key("sell"), PersistentDataType.DOUBLE);
        OfflinePlayer owner = Bukkit.getOfflinePlayer(UUID.fromString(pdc.get(key("owner"), PersistentDataType.STRING)));
        ShopContainer.sellItem(shopLoc.getBlock(), unit * amount, amount, item, player, owner, pdc);
    }

    /** How many the player can buy right now (money + stock + free space). */
    public static int maxBuy(Player player, Location shopLoc) {
        PersistentDataContainer pdc = live(shopLoc);
        if (pdc == null || !isBuyEnabled(pdc)) return 0;
        ItemStack item = Utils.decodeItem(pdc.get(key("item"), PersistentDataType.STRING));
        if (item == null) return 0;
        double unit = pdc.get(key("buy"), PersistentDataType.DOUBLE);
        Inventory inv = Utils.getBlockInventory(shopLoc.getBlock());
        if (inv == null) return 0;
        try {
            return Integer.parseInt(Utils.calculateBuyPossibleAmount(
                    Bukkit.getOfflinePlayer(player.getUniqueId()),
                    player.getInventory().getStorageContents(),
                    inv.getStorageContents(), unit, item));
        } catch (Exception e) {
            return 0;
        }
    }

    /** How many the player can sell right now (their items + shop money + container space). */
    public static int maxSell(Player player, Location shopLoc) {
        PersistentDataContainer pdc = live(shopLoc);
        if (pdc == null || !isSellEnabled(pdc)) return 0;
        ItemStack item = Utils.decodeItem(pdc.get(key("item"), PersistentDataType.STRING));
        if (item == null) return 0;
        double unit = pdc.get(key("sell"), PersistentDataType.DOUBLE);
        Inventory inv = Utils.getBlockInventory(shopLoc.getBlock());
        if (inv == null) return 0;
        // The OWNER pays for a sell, so the amount is bounded by the owner's balance,
        // not the selling player's. Passing the player here was the old sell bug that
        // stopped poorer players from selling into a wealthy owner's shop.
        OfflinePlayer owner = Bukkit.getOfflinePlayer(UUID.fromString(pdc.get(key("owner"), PersistentDataType.STRING)));
        try {
            return Integer.parseInt(Utils.calculateSellPossibleAmount(
                    owner,
                    player.getInventory().getStorageContents(),
                    inv.getStorageContents(), unit, item));
        } catch (Exception e) {
            return 0;
        }
    }
}
