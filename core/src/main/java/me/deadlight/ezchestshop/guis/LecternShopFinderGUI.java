package me.deadlight.ezchestshop.guis;

import dev.triumphteam.gui.guis.Gui;
import dev.triumphteam.gui.guis.GuiItem;
import me.deadlight.ezchestshop.EzChestShop;
import me.deadlight.ezchestshop.data.Config;
import me.deadlight.ezchestshop.data.ShopContainer;
import me.deadlight.ezchestshop.utils.ShopTransactions;
import me.deadlight.ezchestshop.utils.TaxManager;
import me.deadlight.ezchestshop.utils.Utils;
import me.deadlight.ezchestshop.utils.objects.EzShop;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.TileState;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * A paginated "shop catalog" opened from a lectern that holds a written book.
 * The book's title is treated as a shop owner's name; the GUI lists every
 * (non-admin) shop owned by that player within the configured range of the
 * lectern, and lets any player buy directly from the list.
 * <p>
 * All buying goes through {@link ShopContainer#buyItem} on the main thread, so
 * stock/among-players race conditions and dupes are handled exactly like the
 * normal shop GUI (the live container inventory is re-checked on every buy).
 */
public class LecternShopFinderGUI {

    private static final int ROWS = 6;
    private static final int SIZE = ROWS * 9;         // 54
    private static final int CONTENT_START = 9;       // first slot of row 2
    private static final int CONTENT_END = 44;        // last slot of row 5
    private static final int PAGE_SIZE = CONTENT_END - CONTENT_START + 1; // 36
    private static final int SLOT_PREV = 45;
    private static final int SLOT_EXIT = 49;
    private static final int SLOT_NEXT = 53;

    /**
     * Opens (or refreshes) the finder for the given owner name, at the given page.
     */
    public void open(Player viewer, Location lecternLoc, String ownerName, int page) {
        List<EzShop> shops = collectShops(lecternLoc, ownerName);

        int totalPages = Math.max(1, (int) Math.ceil(shops.size() / (double) PAGE_SIZE));
        if (page < 0) page = 0;
        if (page >= totalPages) page = totalPages - 1;
        final int currentPage = page;

        Gui gui = new Gui(ROWS, GuiHelper.color(GuiHelper.C_TITLE + "&l" + ownerName + "&r " + GuiHelper.C_DARK
                + GuiHelper.smallCaps("Shops") + " &8(" + (currentPage + 1) + "/" + totalPages + ")"));
        // Dupe/item-loss protection: cancel EVERY interaction. The default click action
        // runs for both the GUI and the player-inventory portion of the view, so nothing
        // can be shift-clicked/hotbar-swapped in or picked up; the explicit player-inventory
        // and drag actions are belt-and-suspenders on top of that. Buying is done only
        // through the per-item handlers below (which also cancel first).
        gui.setDefaultClickAction(event -> event.setCancelled(true));
        gui.setPlayerInventoryAction(event -> event.setCancelled(true));
        gui.setOutsideClickAction(event -> event.setCancelled(true));
        gui.setDragAction(event -> event.setCancelled(true));

        // Yellow glass border on the top and bottom rows.
        GuiItem border = new GuiItem(namedItem(Material.YELLOW_STAINED_GLASS_PANE, " "), e -> e.setCancelled(true));
        for (int slot = 0; slot < 9; slot++) {
            gui.setItem(slot, border);
        }
        for (int slot = SIZE - 9; slot < SIZE; slot++) {
            gui.setItem(slot, border);
        }

        // Content.
        int fromIndex = currentPage * PAGE_SIZE;
        int toIndex = Math.min(fromIndex + PAGE_SIZE, shops.size());
        int slot = CONTENT_START;
        for (int i = fromIndex; i < toIndex; i++) {
            EzShop shop = shops.get(i);
            gui.setItem(slot, buildShopEntry(viewer, lecternLoc, ownerName, currentPage, shop));
            slot++;
        }

        if (shops.isEmpty()) {
            gui.setItem(22, new GuiItem(namedItem(Material.BARRIER,
                    GuiHelper.color(GuiHelper.C_DANGER + GuiHelper.smallCaps("No shops found for ") + ownerName)), e -> e.setCancelled(true)));
        }

        // Navigation buttons (bottom row).
        if (currentPage > 0) {
            gui.setItem(SLOT_PREV, new GuiItem(namedItem(Material.ARROW, GuiHelper.color(GuiHelper.C_ACCENT + "« " + GuiHelper.smallCaps("Previous"))), e -> {
                e.setCancelled(true);
                open(viewer, lecternLoc, ownerName, currentPage - 1);
            }));
        }
        if (currentPage < totalPages - 1) {
            gui.setItem(SLOT_NEXT, new GuiItem(namedItem(Material.ARROW, GuiHelper.color(GuiHelper.C_ACCENT + GuiHelper.smallCaps("Next") + " »")), e -> {
                e.setCancelled(true);
                open(viewer, lecternLoc, ownerName, currentPage + 1);
            }));
        }
        gui.setItem(SLOT_EXIT, new GuiItem(namedItem(Material.BARRIER, GuiHelper.color(GuiHelper.C_DANGER + "&l✖ " + GuiHelper.smallCaps("Close"))), e -> {
            e.setCancelled(true);
            viewer.closeInventory();
        }));

        gui.open(viewer);
    }

    /**
     * Light-weight check used by the listener to decide whether a lectern click
     * should open the finder (at least one matching shop in range) or fall through
     * to vanilla book reading.
     */
    public static boolean hasMatchingShop(Location lecternLoc, String ownerName) {
        if (ownerName == null || lecternLoc.getWorld() == null) return false;
        for (EzShop s : ShopContainer.getShops()) {
            if (s.getLocation() == null || s.getLocation().getWorld() == null) continue;
            if (!s.getLocation().getWorld().equals(lecternLoc.getWorld())) continue;
            if (s.getSettings().isAdminshop()) continue;
            if (!withinRange(lecternLoc, s.getLocation())) continue;
            String name = Bukkit.getOfflinePlayer(s.getOwnerID()).getName();
            if (name != null && name.equalsIgnoreCase(ownerName)) {
                return true;
            }
        }
        return false;
    }

    /** All non-admin shops of {@code ownerName} within range of the lectern, nearest first. */
    private List<EzShop> collectShops(Location lecternLoc, String ownerName) {
        return ShopContainer.getShops().stream()
                .filter(s -> s.getLocation() != null && s.getLocation().getWorld() != null)
                .filter(s -> s.getLocation().getWorld().equals(lecternLoc.getWorld()))
                .filter(s -> !s.getSettings().isAdminshop())
                .filter(s -> withinRange(lecternLoc, s.getLocation()))
                .filter(s -> {
                    String name = Bukkit.getOfflinePlayer(s.getOwnerID()).getName();
                    return name != null && name.equalsIgnoreCase(ownerName);
                })
                .sorted(Comparator.comparingDouble(s -> s.getLocation().distanceSquared(lecternLoc)))
                .collect(Collectors.toList());
    }

    /** True if shopLoc is within the configured cube/sphere range of lecternLoc. */
    public static boolean withinRange(Location lecternLoc, Location shopLoc) {
        double range = Config.lectern_finder_range;
        if ("sphere".equalsIgnoreCase(Config.lectern_finder_shape)) {
            return shopLoc.distanceSquared(lecternLoc) <= range * range;
        }
        // cube (default): each face is `range` blocks from the center
        return Math.abs(shopLoc.getX() - lecternLoc.getX()) <= range
                && Math.abs(shopLoc.getY() - lecternLoc.getY()) <= range
                && Math.abs(shopLoc.getZ() - lecternLoc.getZ()) <= range;
    }

    private GuiItem buildShopEntry(Player viewer, Location lecternLoc, String ownerName, int page, EzShop shop) {
        Location shopLoc = shop.getLocation();
        ItemStack shopItem = shop.getShopItem();
        double buyPrice = shop.getBuyPrice();
        double sellPrice = shop.getSellPrice();
        boolean buyEnabled = !shop.getSettings().isDbuy() && buyPrice > 0;
        boolean sellEnabled = !shop.getSettings().isDsell() && sellPrice > 0;

        int stock = 0;
        Inventory inv = Utils.getBlockInventory(shopLoc.getBlock());
        if (inv != null) {
            stock = Utils.howManyOfItemExists(inv.getStorageContents(), shopItem);
        }

        ItemStack display = shopItem.clone();
        ItemMeta meta = display.getItemMeta();
        List<String> lore = new ArrayList<>();
        if (meta != null && meta.hasLore() && meta.getLore() != null) {
            lore.addAll(meta.getLore());
            lore.add("");
        }
        if (buyEnabled) {
            lore.add(GuiHelper.color(GuiHelper.C_BUY + GuiHelper.smallCaps("Buy") + ": &f"
                    + Utils.formatNumber(TaxManager.displayBuyPrice(buyPrice), Utils.FormatType.GUI) + " " + Config.currency));
        } else {
            lore.add(GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps("Buy") + ": disabled"));
        }
        if (sellEnabled) {
            lore.add(GuiHelper.color(GuiHelper.C_SELL + GuiHelper.smallCaps("Sell") + ": &f"
                    + Utils.formatNumber(TaxManager.displaySellPrice(sellPrice), Utils.FormatType.GUI) + " " + Config.currency));
        } else {
            lore.add(GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps("Sell") + ": disabled"));
        }
        lore.add(GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps("In stock") + ": &f" + stock));
        lore.add(GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps("Location") + ": &f"
                + shopLoc.getBlockX() + ", " + shopLoc.getBlockY() + ", " + shopLoc.getBlockZ()));
        lore.add("");
        if (buyEnabled) {
            lore.add(GuiHelper.color(GuiHelper.C_BUY + "▸ " + GuiHelper.smallCaps("Left-click") + " &7" + GuiHelper.smallCaps("choose amount to buy")));
            lore.add(GuiHelper.color(GuiHelper.C_BUY + "▸ " + GuiHelper.smallCaps("Shift-left") + " &7" + GuiHelper.smallCaps("buy all that fits")));
        }
        if (sellEnabled) {
            lore.add(GuiHelper.color(GuiHelper.C_SELL + "▸ " + GuiHelper.smallCaps("Right-click") + " &7" + GuiHelper.smallCaps("choose amount to sell")));
            lore.add(GuiHelper.color(GuiHelper.C_SELL + "▸ " + GuiHelper.smallCaps("Shift-right") + " &7" + GuiHelper.smallCaps("sell all you carry")));
        }
        if (meta != null) {
            meta.setLore(lore);
            display.setItemMeta(meta);
        }

        return new GuiItem(display, event -> {
            event.setCancelled(true);
            if (!ShopContainer.isShop(shopLoc.getBlock().getLocation())) {
                open(viewer, lecternLoc, ownerName, page);
                return;
            }
            boolean shift = event.isShiftClick();
            if (event.isLeftClick()) {
                if (!buyEnabled) {
                    viewer.sendMessage(GuiHelper.color(GuiHelper.C_DANGER + "Buying is disabled for this shop."));
                    return;
                }
                if (shift) {
                    int amt = ShopTransactions.maxBuy(viewer, shopLoc);
                    if (amt <= 0) {
                        viewer.sendMessage(GuiHelper.color(GuiHelper.C_DANGER + "You can't buy any right now."));
                        return;
                    }
                    ShopTransactions.buy(viewer, shopLoc, amt, 0);
                    open(viewer, lecternLoc, ownerName, page);
                } else {
                    new TransactionAmountGUI().open(viewer, shopLoc, true, false, 1);
                }
            } else if (event.isRightClick()) {
                if (!sellEnabled) {
                    viewer.sendMessage(GuiHelper.color(GuiHelper.C_DANGER + "This shop isn't buying this item."));
                    return;
                }
                if (shift) {
                    int amt = ShopTransactions.maxSell(viewer, shopLoc);
                    if (amt <= 0) {
                        viewer.sendMessage(GuiHelper.color(GuiHelper.C_DANGER + "You have nothing to sell here."));
                        return;
                    }
                    ShopTransactions.sell(viewer, shopLoc, amt);
                    open(viewer, lecternLoc, ownerName, page);
                } else {
                    new TransactionAmountGUI().open(viewer, shopLoc, false, false, 1);
                }
            }
        });
    }

    private static ItemStack namedItem(Material material, String name) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            item.setItemMeta(meta);
        }
        return item;
    }
}
