package me.deadlight.ezchestshop.utils;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import me.deadlight.ezchestshop.EzChestShop;
import net.minecraft.network.protocol.game.ServerboundSignUpdatePacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;

import java.lang.reflect.Field;
import java.util.Map;

public class ChannelHandler_v1_21_R7 extends ChannelInboundHandlerAdapter {

    private final Player player;

    public ChannelHandler_v1_21_R7(Player player) {
        this.player = player;
    }

    /**
     * Read the entity id from an interact packet by field TYPE (the only int field),
     * so it works on both Mojang-mapped (Paper) and Spigot-mapped runtimes.
     */
    private static int getEntityId(ServerboundInteractPacket packet) throws IllegalAccessException {
        for (Field f : ServerboundInteractPacket.class.getDeclaredFields()) {
            if (f.getType() == int.class) {
                f.setAccessible(true);
                return f.getInt(packet);
            }
        }
        return -1;
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws NoSuchFieldException, IllegalAccessException {
        if (msg instanceof ServerboundInteractPacket) {
            if (!Utils.enabledOutlines.contains(player.getUniqueId())) {
                ctx.fireChannelRead(msg);
                return;
            }
            ServerboundInteractPacket packet = (ServerboundInteractPacket) msg;
            int entityID = getEntityId(packet);
            if (entityID == -1) {
                ctx.fireChannelRead(msg);
                return;
            }
            if (Utils.activeOutlines.containsKey(entityID)) {
                BlockOutline outline = Utils.activeOutlines.get(entityID);
                outline.hideOutline();
                EzChestShop.getPlugin().getServer().getScheduler().runTaskLater(
                        EzChestShop.getPlugin(), () -> Bukkit.getPluginManager().callEvent(
                                new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK,
                                        player.getItemInUse(), outline.block,
                                        outline.block.getFace(outline.block), null)), 1L);
            }
        }

        if (msg instanceof ServerboundSignUpdatePacket) {
            for (Map.Entry<SignMenuFactory, UpdateSignListener> entry : v1_21_R7.getListeners().entrySet()) {
                UpdateSignListener listener = entry.getValue();
                // Use the public getLines() accessor instead of obfuscated-field reflection.
                listener.listen(player, ((ServerboundSignUpdatePacket) msg).getLines());
                if (listener.isCancelled()) {
                    ctx.fireChannelRead(msg);
                    return;
                }
            }
        }
        ctx.fireChannelRead(msg);
    }
}
