package me.deadlight.ezchestshop.listeners;

import me.deadlight.ezchestshop.EzChestShop;
import me.deadlight.ezchestshop.utils.LecternHologram;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTakeLecternBookEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;

/**
 * Keeps {@link LecternHologram}'s tracked-lectern set in sync with the world:
 * scans chunks as they load, forgets them on unload, and re-checks a lectern
 * whenever a book is placed on / taken from it or it is broken.
 */
public class LecternHologramListener implements Listener {

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        if (!LecternHologram.isEnabled()) return;
        LecternHologram.scanChunk(event.getChunk());
    }

    @EventHandler
    public void onChunkUnload(ChunkUnloadEvent event) {
        LecternHologram.forgetChunk(event.getChunk());
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (!LecternHologram.isEnabled()) return;
        Block block = event.getClickedBlock();
        if (block == null || block.getType() != Material.LECTERN) return;
        // The book is placed/removed a tick after the interaction, so re-check then.
        EzChestShop.getScheduler().runTaskLater(() -> LecternHologram.refresh(block), 1L);
    }

    @EventHandler
    public void onTakeBook(PlayerTakeLecternBookEvent event) {
        if (!LecternHologram.isEnabled()) return;
        Block block = event.getLectern().getBlock();
        EzChestShop.getScheduler().runTaskLater(() -> LecternHologram.refresh(block), 1L);
    }

    @EventHandler
    public void onBreak(BlockBreakEvent event) {
        if (event.getBlock().getType() == Material.LECTERN) {
            LecternHologram.untrack(event.getBlock().getLocation());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        LecternHologram.removeViewer(event.getPlayer().getUniqueId());
    }
}
