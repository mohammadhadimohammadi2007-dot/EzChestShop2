package me.deadlight.ezchestshop.guis;

import dev.triumphteam.gui.guis.Gui;
import dev.triumphteam.gui.guis.GuiItem;
import me.deadlight.ezchestshop.data.Config;
import me.deadlight.ezchestshop.data.ShopContainer;
import me.deadlight.ezchestshop.data.ShopSystemConfig;
import me.deadlight.ezchestshop.utils.ShopTransactions;
import me.deadlight.ezchestshop.utils.TaxManager;
import me.deadlight.ezchestshop.utils.Utils;
import me.deadlight.ezchestshop.utils.objects.EzShop;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Version-independent amount picker for buying OR selling at a shop. Steps are
 * capped at 64 (per the design), three buttons each way. All interactions are
 * cancelled (dupe-safe); the transaction is executed through
 * {@link ShopTransactions} on the main thread.
 */
public class TransactionAmountGUI {

    private static final int MAX_AMOUNT = 3200;
    private static final int[] STEPS = {1, 8, 64};
    private static final int[] PLUS_SLOTS = {12, 13, 14};
    private static final int[] MINUS_SLOTS = {30, 31, 32};
    private static final int SLOT_ITEM = 22;
    private static final int SLOT_CONFIRM = 48;
    private static final int SLOT_CANCEL = 50;

    public void open(Player player, Location shopLoc, boolean isBuy, boolean remoteFee, int amount) {
        if (!ShopContainer.isShop(shopLoc)) {
            player.sendMessage(GuiHelper.color(GuiHelper.C_DANGER + "That shop no longer exists."));
            return;
        }
        EzShop shop = ShopContainer.getShop(shopLoc);
        if (shop == null) {
            player.sendMessage(GuiHelper.color(GuiHelper.C_DANGER + "That shop no longer exists."));
            return;
        }
        final int amt = clamp(amount);
        ItemStack shopItem = shop.getShopItem();
        double unit = isBuy ? shop.getBuyPrice() : shop.getSellPrice();
        double base = unit * amt;
        double fee = (isBuy && remoteFee) ? ShopSystemConfig.computeFee(base) : 0;

        double total = isBuy ? TaxManager.displayBuyPrice(base) + fee : TaxManager.displaySellPrice(base);

        String accent = isBuy ? GuiHelper.C_BUY : GuiHelper.C_SELL;
        String verb = isBuy ? "Buy" : "Sell";
        String title = GuiHelper.color(accent + "&l" + GuiHelper.smallCaps(verb) + " &8» &f" + Utils.getFinalItemName(shopItem));

        Gui gui = new Gui(6, title);
        GuiHelper.lockInteractions(gui);
        GuiItem border = new GuiItem(GuiHelper.namedItem(ShopSystemConfig.menuBorder, " "), e -> e.setCancelled(true));
        gui.getFiller().fill(border);

        for (int i = 0; i < STEPS.length; i++) {
            final int step = STEPS[i];
            gui.setItem(PLUS_SLOTS[i], new GuiItem(
                    GuiHelper.namedItem(Material.LIME_STAINED_GLASS_PANE, GuiHelper.color(GuiHelper.C_BUY + "&l+ " + step)),
                    e -> { e.setCancelled(true); open(player, shopLoc, isBuy, remoteFee, amt + step); }));
            gui.setItem(MINUS_SLOTS[i], new GuiItem(
                    GuiHelper.namedItem(Material.RED_STAINED_GLASS_PANE, GuiHelper.color(GuiHelper.C_DANGER + "&l- " + step)),
                    e -> { e.setCancelled(true); open(player, shopLoc, isBuy, remoteFee, amt - step); }));
        }

        // Center display
        ItemStack center = shopItem.clone();
        center.setAmount(Math.max(1, Math.min(amt, center.getMaxStackSize())));
        List<String> lore = new ArrayList<>();
        lore.add(GuiHelper.color(GuiHelper.C_ACCENT + GuiHelper.smallCaps("Amount") + ": &f" + amt));
        if (isBuy) {
            lore.add(GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps("Unit price") + ": &f"
                    + Utils.formatNumber(TaxManager.displayBuyPrice(unit), Utils.FormatType.GUI) + " " + Config.currency));
            if (fee > 0) {
                lore.add(GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps("Remote fee") + ": &f"
                        + Utils.formatNumber(fee, Utils.FormatType.GUI) + " " + Config.currency));
            }
            int stock = stock(shopLoc, shopItem);
            lore.add(GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps("In stock") + ": &f" + stock));
            lore.add("");
            lore.add(GuiHelper.color(GuiHelper.C_PRICE + "&l" + GuiHelper.smallCaps("Total") + ": "
                    + Utils.formatNumber(total, Utils.FormatType.GUI) + " " + Config.currency));
        } else {
            lore.add(GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps("Unit price") + ": &f"
                    + Utils.formatNumber(TaxManager.displaySellPrice(unit), Utils.FormatType.GUI) + " " + Config.currency));
            int have = Utils.howManyOfItemExists(player.getInventory().getStorageContents(), shopItem);
            lore.add(GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps("You have") + ": &f" + have));
            lore.add("");
            lore.add(GuiHelper.color(GuiHelper.C_PRICE + "&l" + GuiHelper.smallCaps("You receive") + ": "
                    + Utils.formatNumber(total, Utils.FormatType.GUI) + " " + Config.currency));
        }
        gui.setItem(SLOT_ITEM, new GuiItem(GuiHelper.withLore(center, lore), e -> e.setCancelled(true)));

        // Confirm
        gui.setItem(SLOT_CONFIRM, new GuiItem(
                GuiHelper.namedItem(isBuy ? Material.EMERALD_BLOCK : Material.GOLD_BLOCK,
                        GuiHelper.color(accent + "&l✔ " + GuiHelper.smallCaps(verb + " " + amt)),
                        GuiHelper.color(GuiHelper.C_PRICE + GuiHelper.smallCaps("Total") + ": "
                                + Utils.formatNumber(total, Utils.FormatType.GUI) + " " + Config.currency)),
                e -> {
                    e.setCancelled(true);
                    if (isBuy) ShopTransactions.buy(player, shopLoc, amt, fee);
                    else ShopTransactions.sell(player, shopLoc, amt);
                    // Optionally keep the menu open (refreshed) so the player can buy again.
                    if (ShopSystemConfig.keepMenuOpenAfterPurchase && ShopContainer.isShop(shopLoc)) {
                        open(player, shopLoc, isBuy, remoteFee, amt);
                    } else {
                        player.closeInventory();
                    }
                }));

        gui.setItem(SLOT_CANCEL, new GuiItem(
                GuiHelper.namedItem(Material.BARRIER, GuiHelper.color(GuiHelper.C_DANGER + "&l✖ " + GuiHelper.smallCaps("Cancel"))),
                e -> { e.setCancelled(true); player.closeInventory(); }));

        gui.open(player);
    }

    private int stock(Location shopLoc, ItemStack shopItem) {
        Inventory inv = Utils.getBlockInventory(shopLoc.getBlock());
        return inv == null ? 0 : Utils.howManyOfItemExists(inv.getStorageContents(), shopItem);
    }

    private int clamp(int amount) {
        if (amount < 1) return 1;
        if (amount > MAX_AMOUNT) return MAX_AMOUNT;
        return amount;
    }
}
