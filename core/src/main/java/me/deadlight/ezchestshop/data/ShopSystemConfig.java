package me.deadlight.ezchestshop.data;

import me.deadlight.ezchestshop.EzChestShop;
import me.deadlight.ezchestshop.utils.HeadUtil;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.inventory.ItemStack;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Loads and holds the "/shop" browser system configuration, stored in a
 * <code>shop-system/</code> folder inside the plugin data folder:
 * <ul>
 *     <li><b>main-menu.yml</b> – global settings + main menu layout</li>
 *     <li><b>categorys.yml</b> – the categories and which item-file each uses</li>
 *     <li><b>&lt;category&gt;.yml</b> (e.g. builds.yml) – the materials in that category</li>
 * </ul>
 */
public class ShopSystemConfig {

    public static boolean enabled;

    // Main menu layout
    public static String menuTitle;
    public static int menuRows;
    public static Material menuBorder;
    /** Keep the buy/sell amount menu open after a purchase (remote + server shops). */
    public static boolean keepMenuOpenAfterPurchase;

    // Remote purchase (buying from the /shop menu without walking to the chest)
    public static boolean remoteBuyEnabled;
    public static String feeMode;      // "percent" or "flat"
    public static double feePercent;
    public static double feeFlat;
    public static String feeAccount;   // empty => sink

    // Teleport
    public static boolean teleportEnabled;
    public static String teleportPermission;
    public static int teleportCooldownSeconds;
    public static int teleportWarmupSeconds;
    public static boolean teleportCancelOnMove;
    public static String teleportBypassPermission;

    // PlayerWarps integration
    public static boolean warpsEnabled;
    public static double warpRadius;
    public static String warpTeleportMode;   // "warp" or "chest"
    public static boolean warpTeleportToWarp; // derived: mode == warp
    public static double warpVisitRadius;
    public static boolean warpCreditVisit;
    public static int warpVisitCooldownMinutes;
    public static boolean warpRespectAdmission;
    public static boolean warpNotifyOwner;
    public static boolean warpUsePlayerWarpsMessage;
    public static boolean warpShowInGui;
    public static boolean warpPrioritizeInListing;

    private static final List<Category> categories = new ArrayList<>();

    public static List<Category> getCategories() {
        return categories;
    }

    public static Category getCategory(String id) {
        for (Category c : categories) {
            if (c.id.equalsIgnoreCase(id)) return c;
        }
        return null;
    }

    /** A single category shown in the main menu, with the item list it displays. */
    public static class Category {
        public final String id;
        public final String name;
        public final Material icon;
        /** Optional player-head spec for the menu icon (name / URL / base64); null = use icon material. */
        public final String iconHead;
        public final int slot;
        /** "player" = list player shops (default); "server" = the server buys/sells fixed items. */
        public final String type;
        /** Title of the category's listing GUI (already coloured); null = use name. */
        public final String listingTitle;
        public final List<Material> items;
        /** For server categories: the fixed items the server sells/buys. */
        public final List<ServerItem> serverItems;

        public Category(String id, String name, Material icon, String iconHead, int slot, String type,
                        String listingTitle, List<Material> items, List<ServerItem> serverItems) {
            this.id = id;
            this.name = name;
            this.icon = icon;
            this.iconHead = iconHead;
            this.slot = slot;
            this.type = type;
            this.listingTitle = listingTitle;
            this.items = items;
            this.serverItems = serverItems;
        }

        public boolean isServer() {
            return "server".equalsIgnoreCase(type);
        }

        /** The menu button icon (a custom head when {@link #iconHead} is set). */
        public ItemStack menuIcon() {
            return iconHead != null ? HeadUtil.fromSpec(iconHead) : new ItemStack(icon == null ? Material.CHEST : icon);
        }

        public ServerItem getServerItem(String itemId) {
            for (ServerItem si : serverItems) {
                if (si.id.equalsIgnoreCase(itemId)) return si;
            }
            return null;
        }
    }

    /**
     * One fixed item a <b>server</b> category sells and/or buys. Stock is infinite;
     * delivery can hand the player the item directly, run a configured console
     * command, or both (e.g. a plugin-provided mob spawner or custom head).
     */
    public static class ServerItem {
        public final String id;
        public final String name;          // coloured display name, or null
        public final Material material;    // display + give material
        public final String headSpec;      // optional custom head (name / URL / base64)
        public final double buy;           // price a player pays to buy from the server (0 = not buyable)
        public final double sell;          // price a player receives to sell to the server (0 = not sellable)
        public final int amount;           // items handed over per purchase unit
        public final String deliverMode;   // "item" | "command" | "both"
        public final String deliverCommand; // console command for command/both (%player%, %amount%)
        public final List<String> lore;    // optional extra lore lines (coloured)

        public ServerItem(String id, String name, Material material, String headSpec, double buy, double sell,
                          int amount, String deliverMode, String deliverCommand, List<String> lore) {
            this.id = id;
            this.name = name;
            this.material = material;
            this.headSpec = headSpec;
            this.buy = buy;
            this.sell = sell;
            this.amount = Math.max(1, amount);
            this.deliverMode = deliverMode == null ? "item" : deliverMode.toLowerCase(java.util.Locale.ENGLISH);
            this.deliverCommand = deliverCommand;
            this.lore = lore;
        }

        public boolean isBuyable() {
            return buy > 0;
        }

        public boolean isSellable() {
            return sell > 0 && material != null && material != Material.AIR;
        }

        public boolean deliversItem() {
            return deliverMode.equals("item") || deliverMode.equals("both");
        }

        public boolean runsCommand() {
            return (deliverMode.equals("command") || deliverMode.equals("both"))
                    && deliverCommand != null && !deliverCommand.trim().isEmpty();
        }

        /** The base item (icon in GUIs and, when delivered, what the player receives). */
        public ItemStack buildItem(int count) {
            ItemStack item = headSpec != null ? HeadUtil.fromSpec(headSpec)
                    : new ItemStack(material == null ? Material.STONE : material);
            item.setAmount(Math.max(1, Math.min(count, item.getMaxStackSize())));
            org.bukkit.inventory.meta.ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                if (name != null) meta.setDisplayName(name);
                item.setItemMeta(meta);
            }
            return item;
        }
    }

    /**
     * (Re)load everything from disk, writing the bundled defaults first if the
     * files don't exist yet.
     */
    public static void load() {
        categories.clear();
        EzChestShop plugin = EzChestShop.getPlugin();

        // Write bundled defaults on first run (won't overwrite existing files).
        saveDefault("shop-system/shop.yml");
        saveDefault("shop-system/categorys.yml");

        File folder = new File(plugin.getDataFolder(), "shop-system");

        // --- shop.yml (main menu + settings) ---
        FileConfiguration main = YamlConfiguration.loadConfiguration(new File(folder, "shop.yml"));
        enabled = main.getBoolean("enabled", false);
        menuTitle = color(main.getString("title", "&1Shop"));
        menuRows = clampRows(main.getInt("rows", 6));
        menuBorder = material(main.getString("border-material", "YELLOW_STAINED_GLASS_PANE"), Material.YELLOW_STAINED_GLASS_PANE);
        keepMenuOpenAfterPurchase = main.getBoolean("keep-menu-open-after-purchase", true);

        remoteBuyEnabled = main.getBoolean("remote-purchase.enabled", true);
        feeMode = main.getString("remote-purchase.fee-mode", "percent");
        feePercent = main.getDouble("remote-purchase.fee-percent", 5.0);
        feeFlat = main.getDouble("remote-purchase.fee-flat", 10.0);
        feeAccount = main.getString("remote-purchase.fee-account", "");

        teleportEnabled = main.getBoolean("teleport.enabled", true);
        teleportPermission = main.getString("teleport.permission", "ecs.shop.teleport");
        teleportCooldownSeconds = main.getInt("teleport.cooldown-seconds", 30);
        teleportWarmupSeconds = main.getInt("teleport.warmup-seconds", 3);
        teleportCancelOnMove = main.getBoolean("teleport.cancel-on-move", true);
        teleportBypassPermission = main.getString("teleport.bypass-permission", "ecs.shop.teleport.bypass");

        warpsEnabled = main.getBoolean("playerwarps.enabled", true);
        warpRadius = main.getDouble("playerwarps.radius", 40.0);
        // "warp" = drop the customer at the warp point; "chest" = next to the shop
        // (and still credit a visit if a warp is within visit-radius).
        warpTeleportMode = main.getString("playerwarps.teleport-mode",
                // migrate the old boolean key if present
                main.contains("playerwarps.teleport-to-warp")
                        ? (main.getBoolean("playerwarps.teleport-to-warp") ? "warp" : "chest")
                        : "warp");
        warpTeleportToWarp = "warp".equalsIgnoreCase(warpTeleportMode.trim());
        warpVisitRadius = main.getDouble("playerwarps.visit-radius", 55.0);
        warpCreditVisit = main.getBoolean("playerwarps.credit-visit", true);
        warpVisitCooldownMinutes = main.getInt("playerwarps.visit-cooldown-minutes", 360);
        warpRespectAdmission = main.getBoolean("playerwarps.respect-admission", true);
        warpNotifyOwner = main.getBoolean("playerwarps.notify-owner", true);
        warpUsePlayerWarpsMessage = main.getBoolean("playerwarps.use-playerwarps-message", true);
        warpShowInGui = main.getBoolean("playerwarps.show-in-gui", true);
        warpPrioritizeInListing = main.getBoolean("playerwarps.prioritize-in-listing", true);

        // --- categorys.yml ---
        FileConfiguration cats = YamlConfiguration.loadConfiguration(new File(folder, "categorys.yml"));
        ConfigurationSection catSection = cats.getConfigurationSection("categories");
        if (catSection != null) {
            for (String id : catSection.getKeys(false)) {
                ConfigurationSection c = catSection.getConfigurationSection(id);
                if (c == null) continue;
                String name = color(c.getString("name", id));

                // Icon: a Material, or a player head via `icon: HEAD` + `head: <spec>`
                // (or just a `head:` line on its own).
                String iconName = c.getString("icon", "CHEST");
                String headSpec = c.getString("head", null);
                Material icon;
                if (headSpec != null || "HEAD".equalsIgnoreCase(iconName) || "PLAYER_HEAD".equalsIgnoreCase(iconName)) {
                    icon = Material.PLAYER_HEAD;
                    if (headSpec == null) headSpec = ""; // blank head
                } else {
                    icon = material(iconName, Material.CHEST);
                }

                int slot = c.getInt("slot", -1);
                String type = c.getString("type", "player");

                String rawTitle = c.getString("title", null);
                String listingTitle = rawTitle == null ? null : color(rawTitle);

                List<Material> items = new ArrayList<>();
                List<ServerItem> serverItems = new ArrayList<>();

                if ("server".equalsIgnoreCase(type)) {
                    serverItems = loadServerItems(c.getConfigurationSection("server-items"));
                } else if (c.isList("items")) {
                    // Items are defined INLINE (items:) in categorys.yml.
                    items = parseItems(c.getStringList("items"));
                } else {
                    // Backwards-compatibility: old per-category "items-file: <name>.yml".
                    String itemsFile = c.getString("items-file", id + ".yml");
                    saveDefault("shop-system/" + itemsFile);
                    items = loadItemsFile(folder, itemsFile);
                    if (listingTitle == null) listingTitle = loadItemsFileTitle(folder, itemsFile);
                }
                categories.add(new Category(id, name, icon, headSpec, slot, type, listingTitle, items, serverItems));
            }
        }
    }

    private static List<Material> loadItemsFile(File folder, String fileName) {
        List<Material> items = new ArrayList<>();
        File file = new File(folder, fileName);
        if (!file.exists()) {
            EzChestShop.getPlugin().getLogger().log(Level.WARNING,
                    "[ShopSystem] Category items file not found: " + fileName);
            return items;
        }
        FileConfiguration fc = YamlConfiguration.loadConfiguration(file);
        return parseItems(fc.getStringList("items"));
    }

    /** Legacy helper: read the listing title from an old per-category items file. */
    private static String loadItemsFileTitle(File folder, String fileName) {
        File file = new File(folder, fileName);
        if (!file.exists()) return null;
        String t = YamlConfiguration.loadConfiguration(file).getString("title");
        return t == null ? null : color(t);
    }

    /** Parse the {@code server-items} section of a server category. */
    private static List<ServerItem> loadServerItems(ConfigurationSection section) {
        List<ServerItem> result = new ArrayList<>();
        if (section == null) return result;
        for (String key : section.getKeys(false)) {
            ConfigurationSection s = section.getConfigurationSection(key);
            if (s == null) continue;
            String name = s.getString("name", null);
            String coloredName = name == null ? null : color(name);
            String headSpec = s.getString("head", null);
            Material mat = material(s.getString("material", "STONE"), Material.STONE);
            double buy = s.getDouble("buy", 0);
            double sell = s.getDouble("sell", 0);
            int amount = s.getInt("amount", 1);
            String deliverMode = "item";
            String deliverCommand = null;
            ConfigurationSection deliver = s.getConfigurationSection("deliver");
            if (deliver != null) {
                deliverMode = deliver.getString("mode", "item");
                deliverCommand = deliver.getString("command", null);
            }
            List<String> lore = new ArrayList<>();
            for (String l : s.getStringList("lore")) lore.add(color(l));
            result.add(new ServerItem(key, coloredName, mat, headSpec, buy, sell, amount, deliverMode, deliverCommand, lore));
        }
        return result;
    }

    /** Turn a list of material names into a de-duplicated Material list (unknown names skipped). */
    private static List<Material> parseItems(List<String> names) {
        List<Material> items = new ArrayList<>();
        for (String name : names) {
            Material m = material(name, null);
            if (m != null && !items.contains(m)) {
                items.add(m);
            }
        }
        return items;
    }

    /** Title of a category's listing GUI (falls back to its menu name). */
    public static String categoryListingTitle(Category category) {
        return category.listingTitle != null ? category.listingTitle : category.name;
    }

    /** Fee for a purchase of the given total base price. */
    public static double computeFee(double basePrice) {
        if ("flat".equalsIgnoreCase(feeMode)) {
            return Math.max(0, feeFlat);
        }
        return Math.max(0, basePrice * feePercent / 100.0);
    }

    /** Route the collected remote fee to the configured account, or sink it. */
    public static void collectFee(double amount) {
        if (amount <= 0) return;
        if (feeAccount == null || feeAccount.trim().isEmpty()) return; // sink
        if (Config.useXP) return; // XP fee is always a sink
        try {
            Economy econ = EzChestShop.getEconomy();
            if (econ == null) return;
            OfflinePlayer target;
            try {
                target = Bukkit.getOfflinePlayer(UUID.fromString(feeAccount.trim()));
            } catch (IllegalArgumentException notUuid) {
                target = Bukkit.getOfflinePlayer(feeAccount.trim());
            }
            econ.depositPlayer(target, amount);
        } catch (Exception ignored) {
        }
    }

    private static void saveDefault(String path) {
        try {
            File f = new File(EzChestShop.getPlugin().getDataFolder(), path);
            if (!f.exists() && EzChestShop.getPlugin().getResource(path) != null) {
                EzChestShop.getPlugin().saveResource(path, false);
            }
        } catch (Exception ignored) {
        }
    }

    private static Material material(String name, Material fallback) {
        if (name == null) return fallback;
        try {
            return Material.valueOf(name.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }

    private static int clampRows(int rows) {
        if (rows < 1) return 1;
        if (rows > 6) return 6;
        return rows;
    }

    private static String color(String s) {
        return s == null ? "" : me.deadlight.ezchestshop.utils.Utils.colorify(s);
    }

    // kept for symmetry / potential future reload hooks
    public static Map<String, Category> asMap() {
        Map<String, Category> map = new LinkedHashMap<>();
        for (Category c : categories) map.put(c.id, c);
        return map;
    }
}
