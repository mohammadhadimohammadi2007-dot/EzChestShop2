package me.deadlight.ezchestshop.guis;

import dev.triumphteam.gui.guis.Gui;
import dev.triumphteam.gui.guis.GuiItem;
import me.deadlight.ezchestshop.data.Config;
import me.deadlight.ezchestshop.data.ShopSystemConfig;
import me.deadlight.ezchestshop.data.ShopSystemConfig.ServerItem;
import me.deadlight.ezchestshop.utils.TaxManager;
import me.deadlight.ezchestshop.utils.Utils;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/**
 * Listing GUI for a <b>server</b> category (e.g. spawner / head shop): the
 * server sells and buys a fixed set of items with infinite stock. Left-click an
 * entry to buy, right-click to sell (when enabled). Prices, delivery and player
 * heads all come from the category in <code>categorys.yml</code>.
 */
public class ServerCategoryGUI {

    private static final int ROWS = 6;
    private static final int SIZE = ROWS * 9;
    private static final int CONTENT_START = 9;
    private static final int CONTENT_END = 44;
    private static final int PAGE_SIZE = CONTENT_END - CONTENT_START + 1; // 36
    private static final int SLOT_PREV = 45;
    private static final int SLOT_BACK = 49;
    private static final int SLOT_NEXT = 53;

    public void open(Player player, String categoryId, int page) {
        ShopSystemConfig.Category category = ShopSystemConfig.getCategory(categoryId);
        if (category == null || !category.isServer()) {
            new ShopBrowserGUI().open(player);
            return;
        }

        List<ServerItem> listings = category.serverItems;
        int totalPages = Math.max(1, (int) Math.ceil(listings.size() / (double) PAGE_SIZE));
        if (page < 0) page = 0;
        if (page >= totalPages) page = totalPages - 1;
        final int currentPage = page;

        Gui gui = new Gui(ROWS, GuiHelper.color(ShopSystemConfig.categoryListingTitle(category)
                + " &7(" + (currentPage + 1) + "/" + totalPages + ")"));
        GuiHelper.lockInteractions(gui);

        GuiItem border = new GuiItem(GuiHelper.namedItem(ShopSystemConfig.menuBorder, " "), e -> e.setCancelled(true));
        for (int slot = 0; slot < 9; slot++) gui.setItem(slot, border);
        for (int slot = SIZE - 9; slot < SIZE; slot++) gui.setItem(slot, border);

        int fromIndex = currentPage * PAGE_SIZE;
        int toIndex = Math.min(fromIndex + PAGE_SIZE, listings.size());
        int slot = CONTENT_START;
        for (int i = fromIndex; i < toIndex; i++) {
            gui.setItem(slot, buildEntry(player, categoryId, listings.get(i)));
            slot++;
        }

        if (listings.isEmpty()) {
            gui.setItem(22, new GuiItem(GuiHelper.namedItem(Material.BARRIER,
                    GuiHelper.color(GuiHelper.C_DANGER + GuiHelper.smallCaps("This shop has no items configured."))), e -> e.setCancelled(true)));
        }

        if (currentPage > 0) {
            gui.setItem(SLOT_PREV, new GuiItem(GuiHelper.namedItem(Material.ARROW, GuiHelper.color(GuiHelper.C_ACCENT + "« " + GuiHelper.smallCaps("Previous"))), e -> {
                e.setCancelled(true);
                open(player, categoryId, currentPage - 1);
            }));
        }
        if (currentPage < totalPages - 1) {
            gui.setItem(SLOT_NEXT, new GuiItem(GuiHelper.namedItem(Material.ARROW, GuiHelper.color(GuiHelper.C_ACCENT + GuiHelper.smallCaps("Next") + " »")), e -> {
                e.setCancelled(true);
                open(player, categoryId, currentPage + 1);
            }));
        }
        gui.setItem(SLOT_BACK, new GuiItem(GuiHelper.namedItem(Material.BARRIER, GuiHelper.color(GuiHelper.C_DANGER + "&l« " + GuiHelper.smallCaps("Back"))), e -> {
            e.setCancelled(true);
            new ShopBrowserGUI().open(player);
        }));

        gui.open(player);
    }

    private GuiItem buildEntry(Player player, String categoryId, ServerItem item) {
        ItemStack display = item.buildItem(Math.max(1, item.amount));
        List<String> lore = new ArrayList<>();
        ItemMeta meta = display.getItemMeta();
        if (meta != null && meta.hasLore() && meta.getLore() != null) {
            lore.addAll(meta.getLore());
        }
        if (item.lore != null) lore.addAll(item.lore);
        if (item.amount > 1) {
            lore.add(GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps("Per purchase") + ": &f" + item.amount));
        }
        if (item.isBuyable()) {
            lore.add(GuiHelper.color(GuiHelper.C_BUY + GuiHelper.smallCaps("Buy") + ": &f"
                    + Utils.formatNumber(TaxManager.displayBuyPrice(item.buy), Utils.FormatType.GUI) + " " + Config.currency));
        }
        if (item.isSellable()) {
            lore.add(GuiHelper.color(GuiHelper.C_SELL + GuiHelper.smallCaps("Sell") + ": &f"
                    + Utils.formatNumber(TaxManager.displaySellPrice(item.sell), Utils.FormatType.GUI) + " " + Config.currency));
        }
        lore.add("");
        if (item.isBuyable()) {
            lore.add(GuiHelper.color(GuiHelper.C_BUY + "▸ " + GuiHelper.smallCaps("Left-click to buy")));
        }
        if (item.isSellable()) {
            lore.add(GuiHelper.color(GuiHelper.C_SELL + "▸ " + GuiHelper.smallCaps("Right-click to sell")));
        }
        if (!item.isBuyable() && !item.isSellable()) {
            lore.add(GuiHelper.color(GuiHelper.C_DANGER + GuiHelper.smallCaps("Not available")));
        }
        display = GuiHelper.withLore(display, lore);

        return new GuiItem(display, event -> {
            event.setCancelled(true);
            if (event.isLeftClick() && item.isBuyable()) {
                new ServerAmountGUI().open(player, categoryId, item.id, true, 1);
            } else if (event.isRightClick() && item.isSellable()) {
                new ServerAmountGUI().open(player, categoryId, item.id, false, 1);
            }
        });
    }
}
