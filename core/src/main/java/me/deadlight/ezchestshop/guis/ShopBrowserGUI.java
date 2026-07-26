package me.deadlight.ezchestshop.guis;

import dev.triumphteam.gui.guis.Gui;
import dev.triumphteam.gui.guis.GuiItem;
import me.deadlight.ezchestshop.data.ShopSystemConfig;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * The main <code>/shop</code> menu: shows every configured category. Clicking a
 * category opens its listing GUI.
 */
public class ShopBrowserGUI {

    public void open(Player player) {
        if (!ShopSystemConfig.enabled) {
            player.sendMessage(GuiHelper.color("&cThe shop system is disabled."));
            return;
        }

        Gui gui = new Gui(ShopSystemConfig.menuRows, ShopSystemConfig.menuTitle);
        GuiHelper.lockInteractions(gui);

        // Background border.
        GuiItem border = new GuiItem(GuiHelper.namedItem(ShopSystemConfig.menuBorder, " "), e -> e.setCancelled(true));
        gui.getFiller().fill(border);

        int size = ShopSystemConfig.menuRows * 9;
        for (ShopSystemConfig.Category category : ShopSystemConfig.getCategories()) {
            if (category.slot < 0 || category.slot >= size) continue;
            // Icon can be a plain material or a custom player head (menuIcon()).
            ItemStack icon = GuiHelper.withNameLore(category.menuIcon(), category.name,
                    " ",
                    GuiHelper.color(GuiHelper.C_ACCENT + "▸ " + GuiHelper.smallCaps("Click to browse")));
            gui.setItem(category.slot, new GuiItem(icon, event -> {
                event.setCancelled(true);
                if (category.isServer()) {
                    new ServerCategoryGUI().open(player, category.id, 0);
                } else {
                    new ShopCategoryGUI().open(player, category.id, 0);
                }
            }));
        }

        gui.open(player);
    }
}
