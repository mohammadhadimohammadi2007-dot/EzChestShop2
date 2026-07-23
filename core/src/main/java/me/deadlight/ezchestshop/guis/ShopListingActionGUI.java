package me.deadlight.ezchestshop.guis;

import dev.triumphteam.gui.guis.Gui;
import dev.triumphteam.gui.guis.GuiItem;
import me.deadlight.ezchestshop.EzChestShop;
import me.deadlight.ezchestshop.data.Config;
import me.deadlight.ezchestshop.data.ShopContainer;
import me.deadlight.ezchestshop.data.ShopSystemConfig;
import me.deadlight.ezchestshop.utils.SafeTeleport;
import me.deadlight.ezchestshop.utils.TaxManager;
import me.deadlight.ezchestshop.utils.Utils;
import me.deadlight.ezchestshop.utils.objects.EzShop;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.TileState;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * Per-shop action menu opened from the category listing: buy remotely (with the
 * configurable remote-purchase fee) or teleport to the shop.
 */
public class ShopListingActionGUI {

    private static final int ROWS = 3;
    private static final int SLOT_BUY = 11;
    private static final int SLOT_TP = 15;
    private static final int SLOT_BACK = 22;

    public void open(Player player, Location shopLoc) {
        if (!ShopSystemConfig.enabled) {
            player.sendMessage(GuiHelper.color("&cThe shop system is disabled."));
            return;
        }
        if (!ShopContainer.isShop(shopLoc)) {
            player.sendMessage(GuiHelper.color("&cThat shop no longer exists."));
            return;
        }
        EzShop shop = ShopContainer.getShop(shopLoc);
        if (shop == null) {
            player.sendMessage(GuiHelper.color("&cThat shop no longer exists."));
            return;
        }

        ItemStack shopItem = shop.getShopItem();
        double basePrice = shop.getBuyPrice();
        String ownerName = Bukkit.getOfflinePlayer(shop.getOwnerID()).getName();
        if (ownerName == null) ownerName = "?";

        Gui gui = new Gui(ROWS, GuiHelper.color(GuiHelper.C_TITLE + "&l" + GuiHelper.smallCaps("Shop") + " &8» &f" + Utils.getFinalItemName(shopItem)));
        GuiHelper.lockInteractions(gui);
        GuiItem border = new GuiItem(GuiHelper.namedItem(ShopSystemConfig.menuBorder, " "), e -> e.setCancelled(true));
        gui.getFiller().fill(border);

        // --- Buy button ---
        List<String> buyLore = new ArrayList<>(Arrays.asList(
                GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps("Seller") + ": &f" + ownerName),
                GuiHelper.color(GuiHelper.C_PRICE + GuiHelper.smallCaps("Price") + ": &f" + Utils.formatNumber(TaxManager.displayBuyPrice(basePrice), Utils.FormatType.GUI)
                        + " " + Config.currency + " &7" + GuiHelper.smallCaps("each")),
                GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps("Remote fee") + ": &f" + feeDescription()),
                "",
                GuiHelper.color(GuiHelper.C_BUY + "▸ " + GuiHelper.smallCaps("Click to choose an amount to buy"))
        ));
        ItemStack buyIcon = GuiHelper.withLore(shopItem.clone(), buyLore);
        gui.setItem(SLOT_BUY, new GuiItem(buyIcon, event -> {
            event.setCancelled(true);
            new TransactionAmountGUI().open(player, shopLoc, true, true, 1);
        }));

        // --- Teleport button ---
        if (ShopSystemConfig.teleportEnabled) {
            ItemStack tpIcon = GuiHelper.namedItem(Material.ENDER_PEARL,
                    GuiHelper.color(GuiHelper.C_INFO + "&l" + GuiHelper.smallCaps("Teleport to shop")),
                    GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps("Spawn safely next to this shop")));
            gui.setItem(SLOT_TP, new GuiItem(tpIcon, event -> {
                event.setCancelled(true);
                teleport(player, shopLoc);
            }));
        }

        gui.setItem(SLOT_BACK, new GuiItem(GuiHelper.namedItem(Material.BARRIER, GuiHelper.color(GuiHelper.C_DANGER + "&l✖ " + GuiHelper.smallCaps("Close"))), e -> {
            e.setCancelled(true);
            player.closeInventory();
        }));

        gui.open(player);
    }

    private String feeDescription() {
        if ("flat".equalsIgnoreCase(ShopSystemConfig.feeMode)) {
            return Utils.formatNumber(ShopSystemConfig.feeFlat, Utils.FormatType.GUI) + " " + Config.currency + " per purchase";
        }
        return ShopSystemConfig.feePercent + "% of the price";
    }

    private void teleport(Player player, Location shopLoc) {
        if (!ShopSystemConfig.teleportEnabled) {
            player.sendMessage(GuiHelper.color("&cTeleporting is disabled."));
            return;
        }
        String perm = ShopSystemConfig.teleportPermission;
        if (perm != null && !perm.trim().isEmpty() && !player.hasPermission(perm.trim())) {
            player.sendMessage(GuiHelper.color("&cYou don't have permission to teleport to shops."));
            return;
        }
        Block block = shopLoc.getBlock();
        if (!ShopContainer.isShop(block.getLocation())) {
            player.sendMessage(GuiHelper.color("&cThat shop no longer exists."));
            return;
        }
        Location spot = SafeTeleport.findSafeSpot(block);
        player.closeInventory();
        player.teleport(spot);
        player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1.0f, 1.0f);
        player.sendMessage(GuiHelper.color("&aTeleported to the shop."));
    }
}
