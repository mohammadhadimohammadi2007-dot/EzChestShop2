package me.deadlight.ezchestshop.listeners;

import me.deadlight.ezchestshop.data.Config;
import me.deadlight.ezchestshop.guis.LecternShopFinderGUI;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Lectern;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;

/**
 * Opens the {@link LecternShopFinderGUI} when a player right-clicks a lectern
 * that holds a signed (written) book whose title matches a shop owner who has
 * shops within range. If no matching shop exists, the click is left untouched
 * so the lectern behaves normally (vanilla book reading).
 */
public class LecternShopListener implements Listener {

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLecternClick(PlayerInteractEvent event) {
        if (!Config.lectern_finder_enabled) return;
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Block block = event.getClickedBlock();
        if (block == null || block.getType() != Material.LECTERN) return;

        BlockState state = block.getState();
        if (!(state instanceof Lectern)) return;
        Lectern lectern = (Lectern) state;

        ItemStack book = lectern.getInventory().getItem(0);
        if (book == null) return;
        if (!(book.getItemMeta() instanceof BookMeta)) return;
        BookMeta meta = (BookMeta) book.getItemMeta();
        String ownerName = meta.getTitle();
        if (ownerName == null || ownerName.trim().isEmpty()) return; // not a signed book
        ownerName = ownerName.trim();

        boolean sneaking = event.getPlayer().isSneaking();

        // Admin panel: the named owner (with ecs.lectern.panel) SHIFT-right-clicks
        // their lectern; staff with ecs.lectern.admin may open ANY lectern's panel.
        boolean isOwner = event.getPlayer().getName().equalsIgnoreCase(ownerName);
        boolean isStaff = event.getPlayer().hasPermission("ecs.lectern.admin");
        if (sneaking && Config.lectern_admin_panel_enabled
                && (isStaff || (isOwner && event.getPlayer().hasPermission("ecs.lectern.panel")))) {
            event.setCancelled(true);
            new me.deadlight.ezchestshop.guis.LecternAdminGUI().open(event.getPlayer(), block.getLocation());
            return;
        }

        // Shop finder (buy/sell catalog).
        if (Config.lectern_finder_require_sneak && !sneaking) return;
        if (!LecternShopFinderGUI.hasMatchingShop(block.getLocation(), ownerName)) {
            return; // no matching shop -> let the lectern work normally
        }
        event.setCancelled(true);
        new LecternShopFinderGUI().open(event.getPlayer(), block.getLocation(), ownerName, 0);
    }

    // Clean up the glow + model (and their stored data) when a shop lectern is
    // broken, so no display entity is left orphaned.
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLecternBreak(org.bukkit.event.block.BlockBreakEvent event) {
        if (event.getBlock().getType() != Material.LECTERN) return;
        org.bukkit.Location loc = event.getBlock().getLocation();
        if (me.deadlight.ezchestshop.data.ShopLecternData.getGlowColor(loc) != null) {
            if (me.deadlight.ezchestshop.utils.LecternGlow.isSupported()) {
                me.deadlight.ezchestshop.utils.LecternGlow.clear(event.getBlock());
            }
            me.deadlight.ezchestshop.data.ShopLecternData.setGlowColor(loc, null);
        }
        if (me.deadlight.ezchestshop.data.ShopLecternData.getModel(loc) != null) {
            me.deadlight.ezchestshop.utils.LecternModel.remove(event.getBlock());
            me.deadlight.ezchestshop.data.ShopLecternData.setModel(loc, null);
        }
    }

    // Capture the chat name when the owner is adding/removing a co-admin from the panel.
    @EventHandler
    public void onAdminChat(org.bukkit.event.player.AsyncPlayerChatEvent event) {
        me.deadlight.ezchestshop.guis.LecternAdminGUI.PendingAdmin pending =
                me.deadlight.ezchestshop.guis.LecternAdminGUI.pendingAdmin.remove(event.getPlayer().getUniqueId());
        if (pending == null) return;
        event.setCancelled(true);
        final org.bukkit.entity.Player player = event.getPlayer();
        final String msg = event.getMessage().trim();
        if (msg.equalsIgnoreCase("cancel") || msg.isEmpty()) {
            player.sendMessage(me.deadlight.ezchestshop.utils.Utils.colorify("&7Cancelled."));
            return;
        }
        me.deadlight.ezchestshop.EzChestShop.getScheduler().scheduleSyncDelayedTask(
                () -> me.deadlight.ezchestshop.guis.LecternAdminGUI.applyAdmin(player, pending.lecternLoc, msg, pending.add));
    }

    @EventHandler
    public void onChunkLoad(org.bukkit.event.world.ChunkLoadEvent event) {
        if (!Config.lectern_glow_enabled) return;
        if (!me.deadlight.ezchestshop.utils.LecternGlow.isSupported()) return;
        if (me.deadlight.ezchestshop.data.ShopLecternData.allGlowLecterns().isEmpty()) return;
        me.deadlight.ezchestshop.utils.LecternGlow.spawnFromData();
    }
}
