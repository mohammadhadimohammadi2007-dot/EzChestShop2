package me.deadlight.ezchestshop.integrations;

import me.deadlight.ezchestshop.EzChestShop;
import me.deadlight.ezchestshop.data.ShopSystemConfig;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Soft integration with the PlayerWarps plugin
 * (https://github.com/Athelion-Development/PlayerWarps).
 * <p>
 * PlayerWarps publishes no maven artifact, so everything here goes through
 * reflection: the plugin compiles and runs perfectly fine without it, and if the
 * upstream API ever changes shape the hook simply turns itself off instead of
 * throwing.
 * <p>
 * A shop is considered to "belong" to a warp when the warp is owned by the same
 * player as the shop, sits in the same world, and is within
 * {@link ShopSystemConfig#warpRadius} blocks of the shop block.
 */
public final class PlayerWarpsHook {

    private PlayerWarpsHook() {}

    private static final String PLUGIN_NAME = "PlayerWarps";
    private static final long SNAPSHOT_TTL_MILLIS = 3000L;
    private static final int VISIT_MAP_PRUNE_THRESHOLD = 5000;

    // --- Reflection handles, resolved once ---------------------------------
    private static boolean resolved;
    private static boolean usable;

    private static Method mGetWarpHandler;   // static PlayerWarpsPlugin#getWarpHandler()
    private static Method mGetWarps;         // WarpManager#getWarps()
    private static Method mGetLocation;      // Warp#getLocation()
    private static Method mGetOwner;         // Warp#getOwner()
    private static Method mGetName;          // Warp#getName()
    private static Method mGetDisplayName;   // Warp#getDisplayName()
    private static Method mGetVisits;        // Warp#getVisits()
    private static Method mSetVisits;        // Warp#setVisits(int)
    private static Method mIsAccessible;     // Warp#isAccessible()
    // Optional – older/newer builds may not have these.
    private static Method mGetOwnerName;
    private static Method mGetTodayVisits;
    private static Method mSetTodayVisits;
    private static Method mSetLastActivity;
    private static Method mGetReview;
    private static Method mGetAdmission;
    // Optional – used to reproduce PlayerWarps' own visit notification message.
    private static Object langVisitNotification;   // Lang.WARP_VISIT_NOTIFICATION enum constant
    private static Method mLangAsColoredString;    // Lang#asColoredString()
    private static Method mPlayerUtilAnnounce;     // static PlayerUtil#announce(String, Player)

    // --- Warp snapshot cache ------------------------------------------------
    private static List<WarpRef> snapshot = Collections.emptyList();
    private static long snapshotExpiry;

    /**
     * shop location -> linked warp, valid for the lifetime of one snapshot.
     * Sorting a category listing asks for the same shops over and over, and each
     * lookup would otherwise walk every warp on the server.
     */
    private static final Map<String, Object> linkCache = new java.util.HashMap<>();
    private static final Object NO_WARP = new Object();

    /** "visitorUuid|warpKey" -> millis timestamp until which no new visit is credited. */
    private static final Map<String, Long> visitCredits = new ConcurrentHashMap<>();

    /** An immutable view of one PlayerWarps warp, plus the live object to mutate. */
    public static final class WarpRef {
        private final Object handle;
        public final String key;
        public final String name;
        public final String displayName;
        public final String ownerName;
        public final UUID owner;
        public final Location location;
        public final int visits;
        /** Average rating, or -1 when unknown / not rated. */
        public final double rating;
        /** Entry fee the warp charges, 0 when free. */
        public final int admission;

        private WarpRef(Object handle, String key, String name, String displayName, String ownerName,
                        UUID owner, Location location, int visits, double rating, int admission) {
            this.handle = handle;
            this.key = key;
            this.name = name;
            this.displayName = displayName;
            this.ownerName = ownerName;
            this.owner = owner;
            this.location = location;
            this.visits = visits;
            this.rating = rating;
            this.admission = admission;
        }

        public boolean hasAdmission() {
            return admission > 0;
        }
    }

    /** True when PlayerWarps is installed, enabled and its API could be resolved. */
    public static boolean isAvailable() {
        if (!Bukkit.getPluginManager().isPluginEnabled(PLUGIN_NAME)) {
            return false;
        }
        if (!resolved) {
            resolve();
        }
        return usable;
    }

    /** True when the integration is both configured on and actually usable. */
    public static boolean isActive() {
        return ShopSystemConfig.warpsEnabled && isAvailable();
    }

    private static void resolve() {
        resolved = true;
        try {
            Class<?> pluginClass = Class.forName("dev.revivalo.playerwarps.PlayerWarpsPlugin");
            Class<?> managerClass = Class.forName("dev.revivalo.playerwarps.warp.WarpManager");
            Class<?> warpClass = Class.forName("dev.revivalo.playerwarps.warp.Warp");

            mGetWarpHandler = pluginClass.getMethod("getWarpHandler");
            mGetWarps = managerClass.getMethod("getWarps");

            mGetLocation = warpClass.getMethod("getLocation");
            mGetOwner = warpClass.getMethod("getOwner");
            mGetName = warpClass.getMethod("getName");
            mGetDisplayName = warpClass.getMethod("getDisplayName");
            mGetVisits = warpClass.getMethod("getVisits");
            mSetVisits = warpClass.getMethod("setVisits", int.class);
            mIsAccessible = warpClass.getMethod("isAccessible");

            mGetOwnerName = optional(warpClass, "getOwnerName");
            mGetTodayVisits = optional(warpClass, "getTodayVisits");
            mSetTodayVisits = optional(warpClass, "setTodayVisits", int.class);
            mSetLastActivity = optional(warpClass, "setLastActivity", long.class);
            mGetReview = optional(warpClass, "getReview");
            mGetAdmission = optional(warpClass, "getAdmission");

            resolveVisitMessageApi();

            usable = true;
            EzChestShop.getPlugin().getLogger().info("[ShopSystem] Hooked into PlayerWarps.");
        } catch (Throwable t) {
            usable = false;
            EzChestShop.getPlugin().getLogger().warning(
                    "[ShopSystem] PlayerWarps is installed but its API could not be resolved ("
                            + t.getClass().getSimpleName() + ": " + t.getMessage()
                            + "). The warp integration stays disabled.");
        }
    }

    /** Best-effort resolution of the enum + methods needed to send PlayerWarps' own visit line. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void resolveVisitMessageApi() {
        try {
            Class langClass = Class.forName("dev.revivalo.playerwarps.configuration.file.Lang");
            langVisitNotification = Enum.valueOf(langClass, "WARP_VISIT_NOTIFICATION");
            mLangAsColoredString = langClass.getMethod("asColoredString");
            Class<?> playerUtil = Class.forName("dev.revivalo.playerwarps.util.PlayerUtil");
            mPlayerUtilAnnounce = playerUtil.getMethod("announce", String.class, Player.class);
        } catch (Throwable ignored) {
            langVisitNotification = null;
            mLangAsColoredString = null;
            mPlayerUtilAnnounce = null;
        }
    }

    /**
     * Reproduce PlayerWarps' own visit notification for {@code visitor} arriving at
     * {@code warp}, so a shop-driven visit reads exactly like a /pwarp visit.
     *
     * @return true when PlayerWarps' message was sent; false when the caller should
     *         fall back to its own message.
     */
    public static boolean announceVisit(WarpRef warp, Player visitor) {
        if (warp == null || visitor == null || !isActive()) return false;
        if (langVisitNotification == null || mLangAsColoredString == null || mPlayerUtilAnnounce == null) {
            return false;
        }
        try {
            String message = String.valueOf(mLangAsColoredString.invoke(langVisitNotification))
                    .replace("%warp%", warp.name == null ? "" : warp.name)
                    .replace("%player%", visitor.getName());
            mPlayerUtilAnnounce.invoke(null, message, visitor);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static Method optional(Class<?> owner, String name, Class<?>... params) {
        try {
            return owner.getMethod(name, params);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /**
     * The warp a shop sits in: same world, same owner, closest one inside the
     * configured radius. Returns null when there is none (or the hook is off).
     */
    public static WarpRef findWarpFor(Location shopLocation, UUID shopOwner) {
        if (shopLocation == null || shopOwner == null || !isActive()) {
            return null;
        }
        String cacheKey = shopLocation.getWorld() == null ? null
                : shopLocation.getWorld().getName() + ":" + shopLocation.getBlockX()
                        + ":" + shopLocation.getBlockY() + ":" + shopLocation.getBlockZ();
        List<WarpRef> all = warps(); // refreshes (and possibly clears) the link cache
        if (cacheKey != null) {
            Object cached = linkCache.get(cacheKey);
            if (cached != null) {
                return cached == NO_WARP ? null : (WarpRef) cached;
            }
        }
        WarpRef best = nearestOwnedWarp(all, shopLocation, shopOwner, ShopSystemConfig.warpRadius);
        if (cacheKey != null) {
            linkCache.put(cacheKey, best == null ? NO_WARP : best);
        }
        return best;
    }

    /**
     * Like {@link #findWarpFor} but using the (usually larger) visit radius. Used
     * when the teleport lands on the chest instead of the warp: a nearby warp
     * still earns its visit even though we didn't drop the player on it.
     */
    public static WarpRef findWarpForVisit(Location shopLocation, UUID shopOwner) {
        if (shopLocation == null || shopOwner == null || !isActive()) {
            return null;
        }
        return nearestOwnedWarp(warps(), shopLocation, shopOwner, ShopSystemConfig.warpVisitRadius);
    }

    private static WarpRef nearestOwnedWarp(List<WarpRef> all, Location shopLocation, UUID shopOwner, double radius) {
        if (radius <= 0) return null;
        double maxDistanceSquared = radius * radius;
        WarpRef best = null;
        double bestDistance = Double.MAX_VALUE;
        for (WarpRef warp : all) {
            if (!shopOwner.equals(warp.owner)) continue;
            if (warp.location == null || warp.location.getWorld() == null) continue;
            if (!warp.location.getWorld().equals(shopLocation.getWorld())) continue;
            double distance = warp.location.distanceSquared(shopLocation);
            if (distance <= maxDistanceSquared && distance < bestDistance) {
                bestDistance = distance;
                best = warp;
            }
        }
        return best;
    }

    /**
     * Add one visit to the warp, the same way PlayerWarps does it for a normal
     * /pwarp teleport (total visits + today's visits + activity timestamp).
     * <p>
     * A player never credits their own warp, and the same player can only credit
     * the same warp once per {@link ShopSystemConfig#warpVisitCooldownMinutes} —
     * otherwise teleport-spamming your alt's shop would farm the leaderboard.
     *
     * @return true when a visit was actually added.
     */
    public static boolean creditVisit(WarpRef warp, Player visitor) {
        if (warp == null || visitor == null) return false;
        if (!isActive() || !ShopSystemConfig.warpCreditVisit) return false;
        if (visitor.getUniqueId().equals(warp.owner)) return false;

        long now = System.currentTimeMillis();
        String key = visitor.getUniqueId() + "|" + warp.key;
        Long blockedUntil = visitCredits.get(key);
        if (blockedUntil != null && blockedUntil > now) {
            return false;
        }
        pruneVisitCredits(now);
        visitCredits.put(key, now + Math.max(0, ShopSystemConfig.warpVisitCooldownMinutes) * 60_000L);

        try {
            int visits = (Integer) mGetVisits.invoke(warp.handle);
            mSetVisits.invoke(warp.handle, visits + 1);
            if (mGetTodayVisits != null && mSetTodayVisits != null) {
                int today = (Integer) mGetTodayVisits.invoke(warp.handle);
                mSetTodayVisits.invoke(warp.handle, today + 1);
            }
            if (mSetLastActivity != null) {
                mSetLastActivity.invoke(warp.handle, now);
            }
            return true;
        } catch (Throwable t) {
            // Never let a broken hook break a teleport.
            return false;
        }
    }

    /** Drop expired entries once the anti-farm map grows past a sane size. */
    private static void pruneVisitCredits(long now) {
        if (visitCredits.size() < VISIT_MAP_PRUNE_THRESHOLD) return;
        Iterator<Map.Entry<String, Long>> it = visitCredits.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getValue() <= now) it.remove();
        }
    }

    /** Cached snapshot of every accessible warp, rebuilt at most every few seconds. */
    private static List<WarpRef> warps() {
        long now = System.currentTimeMillis();
        if (now < snapshotExpiry) {
            return snapshot;
        }
        snapshotExpiry = now + SNAPSHOT_TTL_MILLIS;
        snapshot = buildSnapshot();
        linkCache.clear();
        return snapshot;
    }

    private static List<WarpRef> buildSnapshot() {
        List<WarpRef> result = new ArrayList<>();
        try {
            Object manager = mGetWarpHandler.invoke(null);
            if (manager == null) return result;
            Object raw = mGetWarps.invoke(manager);
            if (!(raw instanceof Collection)) return result;

            for (Object warp : new ArrayList<>((Collection<?>) raw)) {
                if (warp == null) continue;
                try {
                    if (!(Boolean) mIsAccessible.invoke(warp)) continue;
                    Object owner = mGetOwner.invoke(warp);
                    if (!(owner instanceof UUID)) continue;
                    Object location = mGetLocation.invoke(warp);
                    if (!(location instanceof Location)) continue;

                    String name = String.valueOf(mGetName.invoke(warp));
                    String displayName = safeString(mGetDisplayName, warp, name);
                    String ownerName = safeString(mGetOwnerName, warp, null);
                    int visits = (Integer) mGetVisits.invoke(warp);
                    double rating = -1;
                    if (mGetReview != null) {
                        Object review = mGetReview.invoke(warp);
                        if (review instanceof Number) rating = ((Number) review).doubleValue();
                    }
                    int admission = 0;
                    if (mGetAdmission != null) {
                        Object value = mGetAdmission.invoke(warp);
                        if (value instanceof Number) admission = ((Number) value).intValue();
                    }

                    result.add(new WarpRef(warp, name.toLowerCase(java.util.Locale.ENGLISH), name, displayName,
                            ownerName, (UUID) owner, (Location) location, visits, rating, admission));
                } catch (Throwable ignoredWarp) {
                    // Skip this single warp, keep the rest.
                }
            }
        } catch (Throwable t) {
            usable = false;
            EzChestShop.getPlugin().getLogger().warning(
                    "[ShopSystem] Reading PlayerWarps data failed, disabling the warp integration: " + t);
        }
        return result;
    }

    private static String safeString(Method method, Object target, String fallback) {
        if (method == null) return fallback;
        try {
            Object value = method.invoke(target);
            return value == null ? fallback : String.valueOf(value);
        } catch (Throwable ignored) {
            return fallback;
        }
    }
}
