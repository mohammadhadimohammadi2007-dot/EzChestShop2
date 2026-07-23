package me.deadlight.ezchestshop.utils;

import io.netty.channel.Channel;
import me.deadlight.ezchestshop.EzChestShop;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.level.Level;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.craftbukkit.util.CraftChatMessage;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class v1_21_R1 extends VersionUtils {

    private static final Map<SignMenuFactory, UpdateSignListener> listeners = new HashMap<>();
    private static Map<Integer, Entity> entities = new HashMap<>();

    @Override
    String ItemToTextCompoundString(ItemStack itemStack) {
        net.minecraft.world.item.ItemStack nmsItemStack = CraftItemStack.asNMSCopy(itemStack);
        CompoundTag compound = new CompoundTag();
        compound = nmsItemStack.save(compound);
        return compound.toString();
    }

    @Override
    int getArmorStandIndex() {
        return 15;
    }

    @Override
    int getItemIndex() {
        return 8;
    }

    @Override
    void destroyEntity(Player player, int entityID) {
        ((CraftPlayer) player).getHandle().connection.send(
                new net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket(entityID));
        entities.remove(entityID);
    }

    @Override
    void spawnHologram(Player player, Location location, String line, int ID) {
        CraftPlayer craftPlayer = (CraftPlayer) player;
        ServerPlayer serverPlayer = craftPlayer.getHandle();
        ServerGamePacketListenerImpl connection = serverPlayer.connection;
        CraftWorld craftWorld = (CraftWorld) location.getWorld();
        Level world = craftWorld.getHandle();

        ArmorStand armorstand = new ArmorStand(world, location.getX(), location.getY(), location.getZ());
        armorstand.setInvisible(true);
        armorstand.setMarker(true);
        armorstand.setCustomName(CraftChatMessage.fromStringOrNull(line));
        armorstand.setCustomNameVisible(true);
        armorstand.setNoGravity(true);
        armorstand.setId(ID);

        connection.send(new ClientboundAddEntityPacket(armorstand, 0));
        connection.send(new ClientboundSetEntityDataPacket(ID, armorstand.getEntityData().getNonDefaultValues()));
        entities.put(ID, armorstand);
    }

    @Override
    void spawnFloatingItem(Player player, Location location, ItemStack itemStack, int ID) {
        CraftPlayer craftPlayer = (CraftPlayer) player;
        ServerPlayer serverPlayer = craftPlayer.getHandle();
        ServerGamePacketListenerImpl connection = serverPlayer.connection;
        CraftWorld craftWorld = (CraftWorld) location.getWorld();
        Level world = craftWorld.getHandle();

        ItemEntity floatingItem = new ItemEntity(world, location.getX(), location.getY(), location.getZ(),
                CraftItemStack.asNMSCopy(itemStack));
        floatingItem.setNoGravity(true);
        floatingItem.setId(ID);
        floatingItem.setDeltaMovement(0, 0, 0);

        connection.send(new ClientboundAddEntityPacket(floatingItem, 0));
        connection.send(new ClientboundSetEntityDataPacket(ID, floatingItem.getEntityData().getNonDefaultValues()));

        floatingItem.setDeltaMovement(0, 0, 0);
        connection.send(new ClientboundSetEntityMotionPacket(floatingItem));
        entities.put(ID, floatingItem);
    }

    @Override
    void renameEntity(Player player, int entityID, String newName) {
        try {
            Entity e = entities.get(entityID);
            e.setCustomName(CraftChatMessage.fromStringOrNull(newName));
            ClientboundSetEntityDataPacket packet = new ClientboundSetEntityDataPacket(
                    entityID, e.getEntityData().getNonDefaultValues());
            ((CraftPlayer) player).getHandle().connection.send(packet);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @Override
    void teleportEntity(Player player, int entityID, Location location) {
        ServerPlayer serverPlayer = ((CraftPlayer) player).getHandle();
        Entity e = entities.get(entityID);
        Set<RelativeMovement> set = new HashSet<>();
        e.teleportTo(serverPlayer.serverLevel(), location.getX(), location.getY(), location.getZ(), set, 0, 0);
        serverPlayer.connection.send(new ClientboundTeleportEntityPacket(e));
    }

    @Override
    void signFactoryListen(SignMenuFactory signMenuFactory) {
        listeners.put(signMenuFactory, new UpdateSignListener() {
            @Override
            public void listen(Player player, String[] array) {
                SignMenuFactory.Menu menu = signMenuFactory.getInputs().remove(player);
                if (menu == null) return;
                setCancelled(true);

                boolean success = menu.getResponse().test(player, array);
                if (!success && menu.isReopenIfFail() && !menu.isForceClose()) {
                    EzChestShop.getScheduler().runTaskLater(EzChestShop.getPlugin(), () -> menu.open(player), 2L);
                }
                removeSignMenuFactoryListen(signMenuFactory);

                EzChestShop.getScheduler().runTaskLater(EzChestShop.getPlugin(), () -> {
                    if (player.isOnline()) {
                        Location location = menu.getLocation();
                        player.sendBlockChange(location, location.getBlock().getBlockData());
                    }
                }, 2L);
            }
        });
    }

    @Override
    void removeSignMenuFactoryListen(SignMenuFactory signMenuFactory) {
        listeners.remove(signMenuFactory);
    }

    @Override
    void openMenu(SignMenuFactory.Menu menu, Player player) {
        MenuOpener_v1_21_R1.openMenu(menu, player);
    }

    @Override
    public void injectConnection(Player player) throws IllegalAccessException, NoSuchFieldException {
        Field field = ((CraftPlayer) player).getHandle().connection.getClass()
                .getSuperclass().getDeclaredField("c");
        field.setAccessible(true);
        Connection netManager = (Connection) field.get(((CraftPlayer) player).getHandle().connection);
        netManager.channel.pipeline().addBefore("packet_handler", "ecs_listener",
                new ChannelHandler_v1_21_R1(player));
    }

    @Override
    public void ejectConnection(Player player) throws NoSuchFieldException, IllegalAccessException {
        Field field = ((CraftPlayer) player).getHandle().connection.getClass()
                .getSuperclass().getDeclaredField("c");
        field.setAccessible(true);
        Connection netManager = (Connection) field.get(((CraftPlayer) player).getHandle().connection);
        Channel channel = netManager.channel;
        channel.eventLoop().submit(() -> channel.pipeline().remove("ecs_listener"));
    }

    @Override
    void showOutline(Player player, Block block, int eID) {
        ServerLevel serverLevel = ((CraftWorld) block.getLocation().getWorld()).getHandle();
        CraftPlayer craftPlayer = (CraftPlayer) player;
        ServerGamePacketListenerImpl connection = craftPlayer.getHandle().connection;

        Shulker shulker = new Shulker(EntityType.SHULKER, serverLevel);
        shulker.setInvisible(true);
        shulker.setNoGravity(true);
        shulker.setDeltaMovement(0, 0, 0);
        shulker.setId(eID);
        shulker.setGlowingTag(true);
        shulker.setNoAi(true);
        Location newLoc = block.getLocation().clone().add(0.5, 0, 0.5);
        shulker.setPos(newLoc.getX(), newLoc.getY(), newLoc.getZ());

        connection.send(new ClientboundAddEntityPacket(shulker));
        connection.send(new ClientboundSetEntityDataPacket(eID, shulker.getEntityData().getNonDefaultValues()));
    }

    public static Map<SignMenuFactory, UpdateSignListener> getListeners() {
        return listeners;
    }
}
