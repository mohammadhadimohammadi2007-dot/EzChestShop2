package me.deadlight.ezchestshop.data;

import me.deadlight.ezchestshop.EzChestShop;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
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

    // Remote purchase fee
    public static String feeMode;      // "percent" or "flat"
    public static double feePercent;
    public static double feeFlat;
    public static String feeAccount;   // empty => sink

    // Teleport
    public static boolean teleportEnabled;
    public static String teleportPermission;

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
        public final int slot;
        public final List<Material> items;

        public Category(String id, String name, Material icon, int slot, List<Material> items) {
            this.id = id;
            this.name = name;
            this.icon = icon;
            this.slot = slot;
            this.items = items;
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

        feeMode = main.getString("remote-purchase.fee-mode", "percent");
        feePercent = main.getDouble("remote-purchase.fee-percent", 5.0);
        feeFlat = main.getDouble("remote-purchase.fee-flat", 10.0);
        feeAccount = main.getString("remote-purchase.fee-account", "");

        teleportEnabled = main.getBoolean("teleport.enabled", true);
        teleportPermission = main.getString("teleport.permission", "ecs.shop.teleport");

        // --- categorys.yml ---
        FileConfiguration cats = YamlConfiguration.loadConfiguration(new File(folder, "categorys.yml"));
        ConfigurationSection catSection = cats.getConfigurationSection("categories");
        if (catSection != null) {
            for (String id : catSection.getKeys(false)) {
                ConfigurationSection c = catSection.getConfigurationSection(id);
                if (c == null) continue;
                String name = color(c.getString("name", id));
                Material icon = material(c.getString("icon", "CHEST"), Material.CHEST);
                int slot = c.getInt("slot", -1);
                String itemsFile = c.getString("items-file", id + ".yml");
                saveDefault("shop-system/" + itemsFile); // extract bundled default if present
                List<Material> items = loadItemsFile(folder, itemsFile);
                categories.add(new Category(id, name, icon, slot, items));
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
        for (String name : fc.getStringList("items")) {
            Material m = material(name, null);
            if (m != null && !items.contains(m)) {
                items.add(m);
            }
        }
        return items;
    }

    /** Look up per-category display settings for its listing GUI. */
    public static String categoryListingTitle(Category category) {
        File file = new File(new File(EzChestShop.getPlugin().getDataFolder(), "shop-system"), category.id + ".yml");
        if (file.exists()) {
            FileConfiguration fc = YamlConfiguration.loadConfiguration(file);
            String t = fc.getString("title");
            if (t != null) return color(t);
        }
        return category.name;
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
