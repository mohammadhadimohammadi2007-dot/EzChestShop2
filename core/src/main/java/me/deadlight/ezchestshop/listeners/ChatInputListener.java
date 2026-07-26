package me.deadlight.ezchestshop.listeners;

import me.deadlight.ezchestshop.utils.ChatInput;
import me.deadlight.ezchestshop.utils.Utils;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * Catches chat lines for {@link ChatInput}. Kept separate from the legacy
 * {@link ChatListener} (which handles the shop-admin add/remove flow) so the
 * generic numeric-input path stays simple and self-contained.
 */
public class ChatInputListener implements Listener {

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        if (!ChatInput.isWaiting(player.getUniqueId())) return;

        event.setCancelled(true);
        ChatInput.Pending pending = ChatInput.consume(player.getUniqueId());
        if (pending == null) return;

        String message = event.getMessage().trim();
        if (message.equalsIgnoreCase("cancel")) {
            player.sendMessage(Utils.colorify("&cCancelled."));
            return;
        }
        ChatInput.deliver(pending, message);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        ChatInput.cancel(event.getPlayer().getUniqueId());
    }
}
