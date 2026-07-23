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
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.level.Level;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.craftbukkit.v1_21_R7.CraftWorld;
import org.bukkit.craftbukkit.v1_21_R7.CraftServer;
import org.bukkit.craftbukkit.v1_21_R7.entity.CraftPlayer;
import org.bukkit.craftbukkit.v1_21_R7.inventory.CraftItemStack;
import org.bukkit.craftbukkit.v1_21_R7.util.CraftChatMessage;
import org.bukkit.Bukkit;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class v1_21_R7 extends VersionUtils {

    private static final Map<SignMenuFactory, UpdateSignListener> listeners = new HashMap<>();
    private static final Map<Integer, Entity> entities = new HashMap<>();

    @Override
    String ItemToTextCompoundString(ItemStack itemStack) {
        net.minecraft.world.item.ItemStack nmsItemStack = CraftItemStack.asNMSCopy(itemStack);
        // 1.20.5+ removed ItemStack#save(CompoundTag); serialize via the item codec instead.
        RegistryAccess registryAccess = ((CraftServer) Bukkit.getServer()).getServer().registryAccess();
        Tag tag = net.minecraft.world.item.ItemStack.CODEC.encodeStart(
                registryAccess.createSerializationContext(NbtOps.INSTANCE), nmsItemStack).getOrThrow();
        return tag.toString();
    }

    @Override
    int getArmorStandIndex() { return 15; }

    @Override
    int getItemIndex() { return 8; }

    @Override
    void destroyEntity(Player player, int entityID) {
        ((CraftPlayer) player).getHandle().connection.send(
                new net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket(entityID));
        entities.remove(entityID);
    }

    @Override
    void spawnHologram(Player player, Location location, String line, int ID) {
        ServerGamePacketListenerImpl connection = ((CraftPlayer) player).getHandle().connection;
        Level world = ((CraftWorld) location.getWorld()).getHandle();

        ArmorStand armorstand = new ArmorStand(world, location.getX(), location.getY(), location.getZ());
        armorstand.setInvisible(true);
        armorstand.setMarker(true);
        armorstand.setCustomName(CraftChatMessage.fromStringOrNull(line));
        armorstand.setCustomNameVisible(true);
        armorstand.setNoGravity(true);
        armorstand.setId(ID);

        connection.send(new ClientboundAddEntityPacket(armorstand, 0, armorstand.blockPosition()));
        connection.send(new ClientboundSetEntityDataPacket(ID, armorstand.getEntityData().getNonDefaultValues()));
        entities.put(ID, armorstand);
    }

    @Override
    void spawnFloatingItem(Player player, Location location, ItemStack itemStack, int ID) {
        ServerGamePacketListenerImpl connection = ((CraftPlayer) player).getHandle().connection;
        Level world = ((CraftWorld) location.getWorld()).getHandle();

        ItemEntity floatingItem = new ItemEntity(world, location.getX(), location.getY(), location.getZ(),
                CraftItemStack.asNMSCopy(itemStack));
        floatingItem.setNoGravity(true);
        floatingItem.setId(ID);
        floatingItem.setDeltaMovement(0, 0, 0);

        connection.send(new ClientboundAddEntityPacket(floatingItem, 0, floatingItem.blockPosition()));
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
            ((CraftPlayer) player).getHandle().connection.send(
                    new ClientboundSetEntityDataPacket(entityID, e.getEntityData().getNonDefaultValues()));
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @Override
    void teleportEntity(Player player, int entityID, Location location) {
        ServerPlayer serverPlayer = ((CraftPlayer) player).getHandle();
        Entity e = entities.get(entityID);
        Set<Relative> set = new HashSet<>();
        e.teleportTo(serverPlayer.level(), location.getX(), location.getY(), location.getZ(), set, 0, 0, false);
        serverPlayer.connection.send(ClientboundTeleportEntityPacket.teleport(
                e.getId(), PositionMoveRotation.of(e), set, e.onGround()));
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
                if (!success && menu.isReopenIfFail() && !menu.isForceClose())
                    EzChestShop.getScheduler().runTaskLater(EzChestShop.getPlugin(), () -> menu.open(player), 2L);
                removeSignMenuFactoryListen(signMenuFactory);
                EzChestShop.getScheduler().runTaskLater(EzChestShop.getPlugin(), () -> {
                    if (player.isOnline()) {
                        Location loc = menu.getLocation();
                        player.sendBlockChange(loc, loc.getBlock().getBlockData());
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
        MenuOpener_v1_21_R7.openMenu(menu, player);
    }

    @Override
    public void injectConnection(Player player) throws IllegalAccessException, NoSuchFieldException {
        Connection netManager = getConnection(player);
        netManager.channel.pipeline().addBefore("packet_handler", "ecs_listener",
                new ChannelHandler_v1_21_R7(player));
    }

    @Override
    public void ejectConnection(Player player) throws NoSuchFieldException, IllegalAccessException {
        Connection netManager = getConnection(player);
        Channel channel = netManager.channel;
        channel.eventLoop().submit(() -> channel.pipeline().remove("ecs_listener"));
    }

    /**
     * Locate the {@link Connection} on a player's packet listener by field TYPE
     * instead of an obfuscated field name, so it works on both Mojang-mapped
     * (Paper) and Spigot-mapped server runtimes.
     */
    private static Connection getConnection(Player player) throws IllegalAccessException {
        ServerGamePacketListenerImpl listener = ((CraftPlayer) player).getHandle().connection;
        Class<?> clazz = listener.getClass();
        while (clazz != null) {
            for (Field f : clazz.getDeclaredFields()) {
                if (Connection.class.isAssignableFrom(f.getType())) {
                    f.setAccessible(true);
                    return (Connection) f.get(listener);
                }
            }
            clazz = clazz.getSuperclass();
        }
        throw new IllegalStateException("EzChestShop: could not locate the Connection field for " + player.getName());
    }

    @Override
    void showOutline(Player player, Block block, int eID) {
        ServerLevel serverLevel = ((CraftWorld) block.getLocation().getWorld()).getHandle();
        ServerGamePacketListenerImpl connection = ((CraftPlayer) player).getHandle().connection;

        Shulker shulker = new Shulker(EntityType.SHULKER, serverLevel);
        shulker.setInvisible(true);
        shulker.setNoGravity(true);
        shulker.setDeltaMovement(0, 0, 0);
        shulker.setId(eID);
        shulker.setGlowingTag(true);
        shulker.setNoAi(true);
        Location newLoc = block.getLocation().clone().add(0.5, 0, 0.5);
        shulker.setPos(newLoc.getX(), newLoc.getY(), newLoc.getZ());

        connection.send(new ClientboundAddEntityPacket(shulker, 0, shulker.blockPosition()));
        connection.send(new ClientboundSetEntityDataPacket(eID, shulker.getEntityData().getNonDefaultValues()));
    }

    public static Map<SignMenuFactory, UpdateSignListener> getListeners() {
        return listeners;
    }
}
