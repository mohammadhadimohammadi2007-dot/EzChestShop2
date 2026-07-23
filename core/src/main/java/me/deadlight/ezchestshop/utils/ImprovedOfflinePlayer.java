package me.deadlight.ezchestshop.utils;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;

import java.util.logging.Level;

public abstract class ImprovedOfflinePlayer {

    protected OfflinePlayer player;
    protected boolean isOnline;
    protected boolean exists;

    public static ImprovedOfflinePlayer improvedOfflinePlayer;

    static {
        try {
            // Use the shared, 1.20.5+-safe version detection instead of the naive
            // split(".")[3] that throws ArrayIndexOutOfBoundsException on unversioned servers.
            String packageName = Utils.class.getPackage().getName();
            String internalsName = Utils.resolveInternalsName();
            improvedOfflinePlayer = (ImprovedOfflinePlayer) Class.forName(packageName + ".ImprovedOfflinePlayer_" + internalsName).newInstance();
        } catch (ClassNotFoundException | InstantiationException | IllegalAccessException | ClassCastException exception) {
            Bukkit.getLogger().log(Level.SEVERE, "EzChestShop could not find a valid implementation for this server version.");
        }
    }

    public ImprovedOfflinePlayer() {
    }

    public ImprovedOfflinePlayer(OfflinePlayer player) {
        this.player = player;
        this.isOnline = player.isOnline();
        if (!isOnline) {
            exists = loadPlayerData();
        }
    }

    public boolean isOnline() {
        return isOnline;
    }

    public boolean hasPlayedBefore() {
        return player.hasPlayedBefore();
    }

    public abstract ImprovedOfflinePlayer fromOfflinePlayer(OfflinePlayer player);

    public abstract int getLevel();

    public abstract void setLevel(int level);

    public abstract float getExp();

    public abstract void setExp(float exp);

    public abstract int getExpToLevel();

    public abstract boolean loadPlayerData();

    public abstract boolean savePlayerData();

}
