package me.deadlight.ezchestshop.utils;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.logging.Level;

public class FloatingItem {

    private int entityID;
    private Player player;
    private Location location;

    static VersionUtils versionUtils;

    static {
        // Reuse the already-resolved implementation from Utils instead of re-detecting
        // the server version here (the old split(".")[3] approach crashes on 1.20.5+).
        versionUtils = Utils.versionUtils;
    }

    public FloatingItem(Player player, ItemStack itemStack, Location location) {

        this.player = player;
        this.entityID = (int) (Math.random() * Integer.MAX_VALUE);
        this.location = location;
        versionUtils.spawnFloatingItem(player, location, itemStack, entityID);

    }

    public void destroy() {
        versionUtils.destroyEntity(player, entityID);
    }

    public void teleport(Location location) {
        this.location = location;
        versionUtils.teleportEntity(player, entityID, location);
    }

    public Location getLocation() {
        return location;
    }

}
