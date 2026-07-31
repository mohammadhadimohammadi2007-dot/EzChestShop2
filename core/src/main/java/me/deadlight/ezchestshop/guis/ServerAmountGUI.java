package me.deadlight.ezchestshop.guis;

import dev.triumphteam.gui.guis.Gui;
import dev.triumphteam.gui.guis.GuiItem;
import me.deadlight.ezchestshop.data.Config;
import me.deadlight.ezchestshop.data.ShopSystemConfig;
import me.deadlight.ezchestshop.data.ShopSystemConfig.Category;
import me.deadlight.ezchestshop.data.ShopSystemConfig.ServerItem;
import me.deadlight.ezchestshop.utils.ServerShopService;
import me.deadlight.ezchestshop.utils.TaxManager;
import me.deadlight.ezchestshop.utils.Utils;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Amount picker for buying/selling one {@link ServerItem} from a server
 * category. Mirrors {@link TransactionAmountGUI} but talks to
 * {@link ServerShopService} (infinite stock, server counterparty) instead of a
 * chest shop.
 */
public class ServerAmountGUI {

    private static final int MAX_UNITS = 3200;
    private static final int[] STEPS = {1, 8, 64};
    private static final int[] PLUS_SLOTS = {12, 13, 14};
    private static final int[] MINUS_SLOTS = {30, 31, 32};
    private static final int SLOT_ITEM = 22;
    private static final int SLOT_CONFIRM = 48;
    private static final int SLOT_CANCEL = 50;

    public void open(Player player, String categoryId, String itemId, boolean isBuy, int units) {
        Category category = ShopSystemConfig.getCategory(categoryId);
        if (category == null || !category.isServer()) {
            new ShopBrowserGUI().open(player);
            return;
        }
        ServerItem item = category.getServerItem(itemId);
        if (item == null || (isBuy && !item.isBuyable()) || (!isBuy && !item.isSellable())) {
            new ServerCategoryGUI().open(player, categoryId, 0);
            return;
        }

        final int amt = clamp(units);
        double unitPrice = isBuy ? item.buy : item.sell;
        double total = isBuy ? ServerShopService.buyTotal(item, amt) : ServerShopService.sellPayout(item, amt);

        String accent = isBuy ? GuiHelper.C_BUY : GuiHelper.C_SELL;
        String verb = isBuy ? "Buy" : "Sell";
        String title = GuiHelper.color(accent + "&l" + GuiHelper.smallCaps(verb) + " &8» &f"
                + Utils.getFinalItemName(item.buildItem(1)));

        Gui gui = new Gui(6, title);
        GuiHelper.lockInteractions(gui);
        GuiItem border = new GuiItem(GuiHelper.namedItem(ShopSystemConfig.menuBorder, " "), e -> e.setCancelled(true));
        gui.getFiller().fill(border);

        for (int i = 0; i < STEPS.length; i++) {
            final int step = STEPS[i];
            gui.setItem(PLUS_SLOTS[i], new GuiItem(
                    GuiHelper.namedItem(Material.LIME_STAINED_GLASS_PANE, GuiHelper.color(GuiHelper.C_BUY + "&l+ " + step)),
                    e -> { e.setCancelled(true); open(player, categoryId, itemId, isBuy, amt + step); }));
            gui.setItem(MINUS_SLOTS[i], new GuiItem(
                    GuiHelper.namedItem(Material.RED_STAINED_GLASS_PANE, GuiHelper.color(GuiHelper.C_DANGER + "&l- " + step)),
                    e -> { e.setCancelled(true); open(player, categoryId, itemId, isBuy, amt - step); }));
        }

        ItemStack center = item.buildItem(item.amount * amt);
        List<String> lore = new ArrayList<>();
        lore.add(GuiHelper.color(GuiHelper.C_ACCENT + GuiHelper.smallCaps("Units") + ": &f" + amt
                + (item.amount > 1 ? " &7(" + (item.amount * amt) + " items)" : "")));
        lore.add(GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps("Unit price") + ": &f"
                + Utils.formatNumber(isBuy ? TaxManager.displayBuyPrice(unitPrice) : TaxManager.displaySellPrice(unitPrice), Utils.FormatType.GUI)
                + " " + Config.currency));
        lore.add("");
        lore.add(GuiHelper.color(GuiHelper.C_PRICE + "&l" + GuiHelper.smallCaps(isBuy ? "Total" : "You receive") + ": "
                + Utils.formatNumber(total, Utils.FormatType.GUI) + " " + Config.currency));
        gui.setItem(SLOT_ITEM, new GuiItem(GuiHelper.withLore(center, lore), e -> e.setCancelled(true)));

        gui.setItem(SLOT_CONFIRM, new GuiItem(
                GuiHelper.namedItem(isBuy ? Material.EMERALD_BLOCK : Material.GOLD_BLOCK,
                        GuiHelper.color(accent + "&l✔ " + GuiHelper.smallCaps(verb + " " + amt)),
                        GuiHelper.color(GuiHelper.C_PRICE + GuiHelper.smallCaps(isBuy ? "Total" : "You receive") + ": "
                                + Utils.formatNumber(total, Utils.FormatType.GUI) + " " + Config.currency)),
                e -> {
                    e.setCancelled(true);
                    if (isBuy) ServerShopService.buy(player, item, amt);
                    else ServerShopService.sell(player, item, amt);
                    // Optionally keep the menu open (refreshed) for repeat purchases.
                    if (ShopSystemConfig.keepMenuOpenAfterPurchase) {
                        open(player, categoryId, itemId, isBuy, amt);
                    } else {
                        player.closeInventory();
                    }
                }));

        gui.setItem(SLOT_CANCEL, new GuiItem(
                GuiHelper.namedItem(Material.BARRIER, GuiHelper.color(GuiHelper.C_DANGER + "&l✖ " + GuiHelper.smallCaps("Back"))),
                e -> { e.setCancelled(true); new ServerCategoryGUI().open(player, categoryId, 0); }));

        gui.open(player);
    }

    private int clamp(int units) {
        if (units < 1) return 1;
        return Math.min(units, MAX_UNITS);
    }
}
