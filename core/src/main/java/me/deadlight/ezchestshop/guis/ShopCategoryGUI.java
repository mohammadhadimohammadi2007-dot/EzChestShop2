package me.deadlight.ezchestshop.guis;

import dev.triumphteam.gui.guis.Gui;
import dev.triumphteam.gui.guis.GuiItem;
import me.deadlight.ezchestshop.data.Config;
import me.deadlight.ezchestshop.data.ShopContainer;
import me.deadlight.ezchestshop.data.ShopSystemConfig;
import me.deadlight.ezchestshop.integrations.PlayerWarpsHook;
import me.deadlight.ezchestshop.utils.TaxManager;
import me.deadlight.ezchestshop.utils.Utils;
import me.deadlight.ezchestshop.utils.objects.EzShop;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Lists every buyable shop for the items of a category (one entry per shop, so
 * the same item can appear multiple times with different prices/owners, and
 * out-of-stock shops are shown too). Clicking an entry opens the buy/teleport
 * menu for that shop.
 */
public class ShopCategoryGUI {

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
        if (category == null) {
            new ShopBrowserGUI().open(player);
            return;
        }

        List<EzShop> listings = collectListings(category);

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
            gui.setItem(slot, buildEntry(player, listings.get(i)));
            slot++;
        }

        if (listings.isEmpty()) {
            gui.setItem(22, new GuiItem(GuiHelper.namedItem(Material.BARRIER,
                    GuiHelper.color(GuiHelper.C_DANGER + GuiHelper.smallCaps("No shops selling these items were found."))), e -> e.setCancelled(true)));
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

    /**
     * All buyable, non-admin shops whose item is one of the category's materials.
     * Shops that sit inside one of their owner's player warps are listed first
     * (when enabled), which makes registering a warp a visible perk for sellers.
     */
    private List<EzShop> collectListings(ShopSystemConfig.Category category) {
        Comparator<EzShop> order = Comparator
                .comparing((EzShop s) -> s.getShopItem().getType().name())
                .thenComparingDouble(EzShop::getBuyPrice);
        if (ShopSystemConfig.warpPrioritizeInListing && PlayerWarpsHook.isActive()) {
            order = Comparator
                    .comparing((EzShop s) -> s.getShopItem().getType().name())
                    .thenComparing(s -> warpOf(s) == null)       // false (= in a warp) sorts first
                    .thenComparingDouble(EzShop::getBuyPrice);
        }
        return ShopContainer.getShops().stream()
                .filter(s -> s.getLocation() != null && s.getLocation().getWorld() != null)
                .filter(s -> !s.getSettings().isAdminshop())
                .filter(s -> !s.getSettings().isDbuy())          // buying enabled
                .filter(s -> s.getBuyPrice() > 0)
                .filter(s -> s.getShopItem() != null && category.items.contains(s.getShopItem().getType()))
                .sorted(order)
                .collect(Collectors.toList());
    }

    private static PlayerWarpsHook.WarpRef warpOf(EzShop shop) {
        return PlayerWarpsHook.findWarpFor(shop.getLocation(), shop.getOwnerID());
    }

    private GuiItem buildEntry(Player player, EzShop shop) {
        ItemStack shopItem = shop.getShopItem();
        double basePrice = shop.getBuyPrice();

        int stock = 0;
        Inventory inv = Utils.getBlockInventory(shop.getLocation().getBlock());
        if (inv != null) stock = Utils.howManyOfItemExists(inv.getStorageContents(), shopItem);

        String ownerName = Bukkit.getOfflinePlayer(shop.getOwnerID()).getName();
        if (ownerName == null) ownerName = "?";

        List<String> lore = new ArrayList<>();
        ItemStack base = shopItem.clone();
        if (base.getItemMeta() != null && base.getItemMeta().hasLore() && base.getItemMeta().getLore() != null) {
            lore.addAll(base.getItemMeta().getLore());
            lore.add("");
        }
        lore.add(GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps("Seller") + ": &f" + ownerName));
        lore.add(GuiHelper.color(GuiHelper.C_PRICE + GuiHelper.smallCaps("Price") + ": &f"
                + Utils.formatNumber(TaxManager.displayBuyPrice(basePrice), Utils.FormatType.GUI)
                + " " + Config.currency + " &7" + GuiHelper.smallCaps("each")));
        if (stock <= 0) {
            lore.add(GuiHelper.color(GuiHelper.C_DANGER + GuiHelper.smallCaps("Out of stock")));
        } else {
            lore.add(GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps("In stock") + ": &f" + stock));
        }
        lore.add(GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps("At") + ": &f" + shop.getLocation().getWorld().getName() + " "
                + shop.getLocation().getBlockX() + ", " + shop.getLocation().getBlockY() + ", " + shop.getLocation().getBlockZ()));

        if (ShopSystemConfig.warpShowInGui) {
            PlayerWarpsHook.WarpRef warp = warpOf(shop);
            if (warp != null) {
                String line = GuiHelper.C_TITLE + "✦ " + GuiHelper.smallCaps("Warp") + ": &f" + warp.displayName
                        + " &7(" + warp.visits + " " + GuiHelper.smallCaps("visits") + ")";
                lore.add(GuiHelper.color(line));
            }
        }

        lore.add("");
        lore.add(GuiHelper.color(GuiHelper.C_ACCENT + "▸ " + GuiHelper.smallCaps("Click to view / buy")));

        ItemStack display = GuiHelper.withLore(base, lore);

        return new GuiItem(display, event -> {
            event.setCancelled(true);
            new ShopListingActionGUI().open(player, shop.getLocation());
        });
    }
}
