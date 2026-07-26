package me.deadlight.ezchestshop.utils;

import me.deadlight.ezchestshop.EzChestShop;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Tiny, version-independent "type your answer in chat" helper. Replaces the old
 * fake-sign editor ({@link SignMenuFactory}) which relied on per-version NMS
 * packets and broke on newer Minecraft releases.
 * <p>
 * Usage:
 * <pre>
 *   ChatInput.request(player, "&eType the new price, or 'cancel'.", input -&gt; {
 *       // runs on the main thread
 *   });
 * </pre>
 * A player can only have one pending input at a time; typing <code>cancel</code>
 * aborts it, and it auto-expires after {@link #TIMEOUT_SECONDS}. The actual chat
 * event is caught by {@link me.deadlight.ezchestshop.listeners.ChatInputListener}.
 */
public final class ChatInput {

    private ChatInput() {}

    public static final int TIMEOUT_SECONDS = 30;

    public static final class Pending {
        final Consumer<String> callback;
        final long expiresAt;

        Pending(Consumer<String> callback) {
            this.callback = callback;
            this.expiresAt = System.currentTimeMillis() + TIMEOUT_SECONDS * 1000L;
        }
    }

    private static final Map<UUID, Pending> waiting = new ConcurrentHashMap<>();

    /**
     * Ask {@code player} for a line of chat. The prompt is shown (colour codes
     * supported) followed by a hint. Closes any open inventory so the chat is
     * usable. The callback runs on the main thread with the raw message.
     */
    public static void request(Player player, String prompt, Consumer<String> callback) {
        if (player == null || callback == null) return;
        player.closeInventory();
        waiting.put(player.getUniqueId(), new Pending(callback));
        if (prompt != null && !prompt.isEmpty()) {
            player.sendMessage(Utils.colorify(prompt));
        }
        player.sendMessage(Utils.colorify("&7Type it in chat, or &fcancel &7to abort. (&f"
                + TIMEOUT_SECONDS + "s&7)"));
    }

    /** True if the player currently owes us a chat answer. */
    public static boolean isWaiting(UUID playerId) {
        Pending pending = waiting.get(playerId);
        if (pending == null) return false;
        if (System.currentTimeMillis() > pending.expiresAt) {
            waiting.remove(playerId);
            return false;
        }
        return true;
    }

    /**
     * Consume a player's answer. Returns the pending entry (already removed) or
     * null when there was nothing waiting / it had expired.
     */
    public static Pending consume(UUID playerId) {
        Pending pending = waiting.remove(playerId);
        if (pending == null) return null;
        if (System.currentTimeMillis() > pending.expiresAt) return null;
        return pending;
    }

    /** Deliver an answer on the main thread (used by the listener). */
    public static void deliver(Pending pending, String message) {
        EzChestShop.getScheduler().runTask(() -> pending.callback.accept(message));
    }

    public static void cancel(UUID playerId) {
        waiting.remove(playerId);
    }
}
