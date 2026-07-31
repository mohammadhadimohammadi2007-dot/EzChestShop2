package me.deadlight.ezchestshop.guis;

import dev.triumphteam.gui.guis.Gui;
import dev.triumphteam.gui.guis.GuiItem;
import me.deadlight.ezchestshop.EzChestShop;
import me.deadlight.ezchestshop.data.Config;
import me.deadlight.ezchestshop.data.ShopContainer;
import me.deadlight.ezchestshop.data.ShopSystemConfig;
import me.deadlight.ezchestshop.integrations.PlayerWarpsHook;
import me.deadlight.ezchestshop.utils.SafeTeleport;
import me.deadlight.ezchestshop.utils.TaxManager;
import me.deadlight.ezchestshop.utils.TeleportGuard;
import me.deadlight.ezchestshop.utils.Utils;
import me.deadlight.ezchestshop.utils.objects.EzShop;
import net.milkbowl.vault.economy.Economy;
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
    // Action buttons are laid out dynamically (see centeredSlots); only the close
    // button has a fixed home (centre of the bottom row).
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

        boolean remoteBuy = ShopSystemConfig.remoteBuyEnabled && player.hasPermission("ecs.shop.remotebuy");
        // Resolve the linked warp up front (badge + teleport lore both need it).
        PlayerWarpsHook.WarpRef warp = PlayerWarpsHook.findWarpFor(shopLoc, shop.getOwnerID());
        boolean showWarp = warp != null && ShopSystemConfig.warpShowInGui;
        boolean showTeleport = ShopSystemConfig.teleportEnabled;
        // The info card only fills in when there is neither a buy button nor a
        // teleport button, so the menu still has content; when either exists it
        // would just be clutter.
        boolean showInfo = !remoteBuy && !showTeleport;

        // Collect whatever buttons apply, then lay them out centred + symmetric so
        // every combination looks intentional instead of lopsided.
        List<GuiItem> row = new ArrayList<>();

        if (remoteBuy) {
            List<String> buyLore = new ArrayList<>(Arrays.asList(
                    GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps("Seller") + ": &f" + ownerName),
                    GuiHelper.color(GuiHelper.C_PRICE + GuiHelper.smallCaps("Price") + ": &f" + Utils.formatNumber(TaxManager.displayBuyPrice(basePrice), Utils.FormatType.GUI)
                            + " " + Config.currency + " &7" + GuiHelper.smallCaps("each")),
                    GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps("Remote fee") + ": &f" + feeDescription()),
                    "",
                    GuiHelper.color(GuiHelper.C_BUY + "▸ " + GuiHelper.smallCaps("Click to choose an amount to buy"))
            ));
            ItemStack buyIcon = GuiHelper.withLore(shopItem.clone(), buyLore);
            row.add(new GuiItem(buyIcon, event -> {
                event.setCancelled(true);
                new TransactionAmountGUI().open(player, shopLoc, true, true, 1);
            }));
        }

        if (showInfo) {
            List<String> infoLore = new ArrayList<>(Arrays.asList(
                    GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps("Seller") + ": &f" + ownerName),
                    GuiHelper.color(GuiHelper.C_PRICE + GuiHelper.smallCaps("Price") + ": &f" + Utils.formatNumber(TaxManager.displayBuyPrice(basePrice), Utils.FormatType.GUI)
                            + " " + Config.currency + " &7" + GuiHelper.smallCaps("each")),
                    "",
                    GuiHelper.color(GuiHelper.C_INFO + GuiHelper.smallCaps("Visit this shop in person to buy."))
            ));
            row.add(new GuiItem(GuiHelper.withLore(shopItem.clone(), infoLore), e -> e.setCancelled(true)));
        }

        if (showWarp) {
            row.add(new GuiItem(warpIcon(warp), e -> e.setCancelled(true)));
        }

        if (showTeleport) {
            List<String> tpLore = new ArrayList<>();
            boolean toWarp = warp != null && ShopSystemConfig.warpTeleportToWarp;
            tpLore.add(GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps(toWarp
                    ? "Arrive at the warp and walk to the shop"
                    : "Spawn safely next to this shop")));
            if (toWarp && ShopSystemConfig.warpRespectAdmission && warp.hasAdmission()) {
                tpLore.add(GuiHelper.color(GuiHelper.C_PRICE + GuiHelper.smallCaps("Warp entry fee") + ": &f"
                        + Utils.formatNumber(warp.admission, Utils.FormatType.GUI) + " " + Config.currency));
            }
            long cooldownLeft = TeleportGuard.remainingCooldown(player);
            if (cooldownLeft > 0) {
                tpLore.add(GuiHelper.color(GuiHelper.C_DANGER + GuiHelper.smallCaps("On cooldown") + ": &f" + cooldownLeft + "s"));
            } else if (ShopSystemConfig.teleportWarmupSeconds > 0) {
                tpLore.add(GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps("Warm-up") + ": &f"
                        + ShopSystemConfig.teleportWarmupSeconds + "s"));
            }
            ItemStack tpIcon = GuiHelper.withLore(GuiHelper.namedItem(Material.ENDER_PEARL,
                    GuiHelper.color(GuiHelper.C_INFO + "&l" + GuiHelper.smallCaps(toWarp ? "Teleport to warp" : "Teleport to shop"))), tpLore);
            row.add(new GuiItem(tpIcon, event -> {
                event.setCancelled(true);
                teleport(player, shopLoc);
            }));
        }

        int[] slots = centeredSlots(row.size());
        for (int i = 0; i < row.size(); i++) {
            gui.setItem(slots[i], row.get(i));
        }

        gui.setItem(SLOT_BACK, new GuiItem(GuiHelper.namedItem(Material.BARRIER, GuiHelper.color(GuiHelper.C_DANGER + "&l✖ " + GuiHelper.smallCaps("Close"))), e -> {
            e.setCancelled(true);
            player.closeInventory();
        }));

        gui.open(player);
    }

    /**
     * Slots for {@code n} buttons centred on the middle row (slots 9..17) of a
     * 3-row menu, spaced two apart and symmetric around the centre (slot 13):
     * 1 → [13], 2 → [12,14], 3 → [11,13,15].
     */
    private static int[] centeredSlots(int n) {
        int[] slots = new int[Math.max(0, n)];
        if (n <= 0) return slots;
        int startCol = Math.max(0, 4 - (n - 1)); // centre col is 4; spacing 2
        for (int i = 0; i < n; i++) {
            slots[i] = 9 + Math.min(8, startCol + i * 2);
        }
        return slots;
    }

    private String feeDescription() {
        if ("flat".equalsIgnoreCase(ShopSystemConfig.feeMode)) {
            return Utils.formatNumber(ShopSystemConfig.feeFlat, Utils.FormatType.GUI) + " " + Config.currency + " per purchase";
        }
        return ShopSystemConfig.feePercent + "% of the price";
    }

    /** The warp badge shown next to the buy/teleport buttons. */
    private ItemStack warpIcon(PlayerWarpsHook.WarpRef warp) {
        List<String> lore = new ArrayList<>();
        lore.add(GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps("Owner") + ": &f"
                + (warp.ownerName == null ? "?" : warp.ownerName)));
        lore.add(GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps("Visits") + ": &f" + warp.visits));
        if (warp.rating > 0) {
            lore.add(GuiHelper.color(GuiHelper.C_PRICE + GuiHelper.smallCaps("Rating") + ": &f"
                    + String.format(java.util.Locale.ENGLISH, "%.1f", warp.rating) + "&7/5"));
        }
        if (warp.hasAdmission()) {
            lore.add(GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps("Entry fee") + ": &f"
                    + Utils.formatNumber(warp.admission, Utils.FormatType.GUI) + " " + Config.currency));
        }
        lore.add("");
        lore.add(GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps("Shopping here counts as a warp visit.")));
        return GuiHelper.withLore(GuiHelper.namedItem(Material.LODESTONE,
                GuiHelper.color(GuiHelper.C_TITLE + "&l" + GuiHelper.smallCaps("Warp") + " &8» &f" + warp.displayName)), lore);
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
        EzShop shop = ShopContainer.getShop(shopLoc);
        java.util.UUID owner = shop == null ? null : shop.getOwnerID();
        boolean warpMode = ShopSystemConfig.warpTeleportToWarp;
        // In warp mode we need a warp inside the (small) link radius to land on;
        // in chest mode we look within the (larger) visit radius only to credit it.
        PlayerWarpsHook.WarpRef warp = owner == null ? null
                : (warpMode ? PlayerWarpsHook.findWarpFor(shopLoc, owner)
                            : PlayerWarpsHook.findWarpForVisit(shopLoc, owner));
        boolean toWarp = warpMode && warp != null && warp.location != null && warp.location.getWorld() != null;

        // The warp's entry fee is only charged when we actually drop the player ON
        // the warp. If the player can't pay, nothing happens.
        if (toWarp && ShopSystemConfig.warpRespectAdmission && warp.hasAdmission()
                && !player.getUniqueId().equals(warp.owner) && !chargeAdmission(player, warp)) {
            return;
        }

        final PlayerWarpsHook.WarpRef fWarp = warp;
        final boolean fToWarp = toWarp;
        // Cooldown + warm-up. The destination is resolved again on arrival so a
        // shop broken during the warm-up can't be teleported to.
        TeleportGuard.request(player, () -> arrive(player, shopLoc, fWarp, fToWarp));
    }

    /** Withdraw the warp's admission fee and pay it to the warp owner. */
    private boolean chargeAdmission(Player player, PlayerWarpsHook.WarpRef warp) {
        if (Config.useXP) {
            return true; // XP economies have no shared account model here – let them in.
        }
        Economy economy = EzChestShop.getEconomy();
        if (economy == null) {
            return true;
        }
        double fee = warp.admission;
        if (!economy.has(player, fee)) {
            player.sendMessage(GuiHelper.color("&cThis warp charges &f"
                    + Utils.formatNumber(fee, Utils.FormatType.GUI) + " " + Config.currency
                    + " &cto enter and you can't afford it."));
            return false;
        }
        economy.withdrawPlayer(player, fee);
        economy.depositPlayer(Bukkit.getOfflinePlayer(warp.owner), fee);
        player.sendMessage(GuiHelper.color("&7Paid &f" + Utils.formatNumber(fee, Utils.FormatType.GUI)
                + " " + Config.currency + " &7entry fee to &f" + (warp.ownerName == null ? "the owner" : warp.ownerName) + "&7."));
        return true;
    }

    /** Actually move the player, then credit the warp visit. */
    private void arrive(Player player, Location shopLoc, PlayerWarpsHook.WarpRef warp, boolean toWarp) {
        Block block = shopLoc.getBlock();
        if (!ShopContainer.isShop(block.getLocation())) {
            player.sendMessage(GuiHelper.color("&cThat shop no longer exists."));
            return;
        }

        Location destination;
        if (toWarp) {
            destination = warp.location.clone();
            // Even a warp point can be unsafe (lava/wall); nudge to safe ground next to it.
            if (!SafeTeleport.isSafeDestination(destination)) {
                destination = SafeTeleport.findSafeSpot(destination.getBlock());
            }
        } else {
            destination = SafeTeleport.findSafeSpot(block);
        }

        player.closeInventory();
        SafeTeleport.perform(player, destination);
        player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1.0f, 1.0f);

        if (toWarp) {
            player.sendMessage(GuiHelper.color("&aArrived at &f" + warp.displayName
                    + "&a. The shop is nearby — follow the build."));
        } else {
            player.sendMessage(GuiHelper.color("&aTeleported to the shop."));
        }

        // Credit the (link- or visit-radius) warp exactly once, then announce it the
        // way PlayerWarps itself would and/or ping the owner.
        if (warp != null && PlayerWarpsHook.creditVisit(warp, player)) {
            if (!ShopSystemConfig.warpUsePlayerWarpsMessage || !PlayerWarpsHook.announceVisit(warp, player)) {
                // PlayerWarps' own message is off or unavailable – tell the visitor ourselves.
                if (!toWarp) {
                    player.sendMessage(GuiHelper.color("&7You visited &f" + warp.displayName + "&7."));
                }
            }
            if (ShopSystemConfig.warpNotifyOwner) {
                Player owner = Bukkit.getPlayer(warp.owner);
                if (owner != null && owner.isOnline() && !owner.getUniqueId().equals(player.getUniqueId())) {
                    owner.sendMessage(GuiHelper.color("&e" + player.getName() + " &7came to your warp &f"
                            + warp.displayName + " &7through one of your shops."));
                }
            }
        }
    }
}
