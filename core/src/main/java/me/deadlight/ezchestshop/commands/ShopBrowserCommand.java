package me.deadlight.ezchestshop.commands;

import me.deadlight.ezchestshop.data.ShopSystemConfig;
import me.deadlight.ezchestshop.guis.ShopBrowserGUI;
import me.deadlight.ezchestshop.utils.Utils;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/** Handles <code>/shop</code>: opens the shop browser main menu. */
public class ShopBrowserCommand implements CommandExecutor {

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("This command can only be used by players.");
            return true;
        }
        Player player = (Player) sender;
        if (!ShopSystemConfig.enabled) {
            player.sendMessage(Utils.colorify("&cThe shop system is disabled."));
            return true;
        }
        if (!player.hasPermission("ecs.shop.use")) {
            player.sendMessage(Utils.colorify("&cYou don't have permission to use the shop browser."));
            return true;
        }
        new ShopBrowserGUI().open(player);
        return true;
    }
}
