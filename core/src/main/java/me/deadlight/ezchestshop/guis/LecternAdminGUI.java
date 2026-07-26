package me.deadlight.ezchestshop.guis;

import dev.triumphteam.gui.guis.Gui;
import dev.triumphteam.gui.guis.GuiItem;
import me.deadlight.ezchestshop.EzChestShop;
import me.deadlight.ezchestshop.data.Config;
import me.deadlight.ezchestshop.data.LecternModels;
import me.deadlight.ezchestshop.data.ShopContainer;
import me.deadlight.ezchestshop.data.ShopLecternData;
import me.deadlight.ezchestshop.utils.LecternGlow;
import me.deadlight.ezchestshop.utils.LecternModel;
import me.deadlight.ezchestshop.utils.Utils;
import me.deadlight.ezchestshop.utils.objects.EzShop;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.block.BlockState;
import org.bukkit.block.Lectern;
import org.bukkit.block.TileState;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Owner-only panel opened by SHIFT-right-clicking a shop lectern. Refill all
 * in-range shops from the owner's inventory, manage co-admins on those shops,
 * pick a decorative block-display model, and set the lectern glow color.
 */
public class LecternAdminGUI {

    private static final int ROWS = 5;
    private static final int SIZE = ROWS * 9;
    private static final int SLOT_HEADER = 4;
    private static final int SLOT_REFILL = 19;
    private static final int SLOT_ADMINS = 21;
    private static final int SLOT_GLOW = 23;
    private static final int SLOT_MODEL = 25;
    private static final int SLOT_ROTATE = 34;
    private static final int SLOT_CLOSE = 40;

    private static final String[] GLOW_ORDER = {"RED", "ORANGE", "YELLOW", "LIME", "AQUA", "BLUE", "PURPLE", "PINK", "WHITE"};

    /** Players currently being asked (in chat) for an admin name. */
    public static final Map<UUID, PendingAdmin> pendingAdmin = new HashMap<>();

    public static class PendingAdmin {
        public final Location lecternLoc;
        public final boolean add;
        public PendingAdmin(Location lecternLoc, boolean add) {
            this.lecternLoc = lecternLoc;
            this.add = add;
        }
    }

    // NOTE: `owner` here is the VIEWER (the player who opened the panel). The
    // actual shop owner is read from the lectern's book title — a staff member
    // opening someone else's lectern must see/act on the OWNER's shops, not their own.
    public void open(Player owner, Location lecternLoc) {
        if (!Config.lectern_admin_panel_enabled) {
            owner.sendMessage(GuiHelper.color(GuiHelper.C_DANGER + "The lectern admin panel is disabled."));
            return;
        }
        String ownerName = lecternOwnerName(lecternLoc);
        OfflinePlayer shopOwner = (ownerName != null && !ownerName.isEmpty())
                ? Bukkit.getOfflinePlayer(ownerName) : owner;
        String displayOwner = ownerName != null && !ownerName.isEmpty() ? ownerName : owner.getName();
        List<EzShop> shops = inRangeShops(shopOwner.getUniqueId(), lecternLoc);

        Gui gui = new Gui(ROWS, GuiHelper.color(GuiHelper.C_TITLE + "&l" + GuiHelper.smallCaps("Lectern Panel")));
        GuiHelper.lockInteractions(gui);
        GuiItem fill = new GuiItem(GuiHelper.namedItem(Material.GRAY_STAINED_GLASS_PANE, " "), e -> e.setCancelled(true));
        gui.getFiller().fill(fill);
        GuiItem frame = new GuiItem(GuiHelper.namedItem(Material.BLACK_STAINED_GLASS_PANE, " "), e -> e.setCancelled(true));
        for (int s = 0; s < 9; s++) gui.setItem(s, frame);
        for (int s = SIZE - 9; s < SIZE; s++) gui.setItem(s, frame);

        // Header — a head showing the real owner's skin + their name.
        gui.setItem(SLOT_HEADER, new GuiItem(ownerHead(shopOwner,
                GuiHelper.color(GuiHelper.C_TITLE + "&l" + GuiHelper.smallCaps("Lectern Panel")),
                GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps("Owner") + ": &f" + displayOwner),
                GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps("Shops in range") + ": &f" + shops.size())),
                e -> e.setCancelled(true)));

        // Refill
        if (Config.lectern_fill_enabled && owner.hasPermission("ecs.lectern.refill")) {
            gui.setItem(SLOT_REFILL, new GuiItem(GuiHelper.namedItem(Material.CHEST,
                    GuiHelper.color(GuiHelper.C_BUY + "&l" + GuiHelper.smallCaps("Refill all shops")),
                    " ",
                    GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps("Moves matching items from your")),
                    GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps("inventory into your shops within range.")),
                    " ",
                    GuiHelper.color(GuiHelper.C_BUY + "▸ " + GuiHelper.smallCaps("Click to refill"))),
                    e -> {
                        e.setCancelled(true);
                        doFill(owner, shops);
                        open(owner, lecternLoc);
                    }));
        }

        // Manage co-admins
        if (Config.lectern_manage_admins_enabled && owner.hasPermission("ecs.lectern.admins")) {
            gui.setItem(SLOT_ADMINS, new GuiItem(GuiHelper.namedItem(Material.PLAYER_HEAD,
                    GuiHelper.color(GuiHelper.C_INFO + "&l" + GuiHelper.smallCaps("Manage admins")),
                    " ",
                    GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps("Co-admins can restock your shops;")),
                    GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps("the profit still goes to you.")),
                    " ",
                    GuiHelper.color(GuiHelper.C_BUY + "▸ " + GuiHelper.smallCaps("Left-click") + " &7" + GuiHelper.smallCaps("add admin")),
                    GuiHelper.color(GuiHelper.C_DANGER + "▸ " + GuiHelper.smallCaps("Right-click") + " &7" + GuiHelper.smallCaps("remove admin"))),
                    e -> {
                        e.setCancelled(true);
                        boolean add = e.isLeftClick();
                        pendingAdmin.put(owner.getUniqueId(), new PendingAdmin(lecternLoc, add));
                        owner.closeInventory();
                        owner.sendMessage(GuiHelper.color(GuiHelper.C_ACCENT + GuiHelper.smallCaps(
                                add ? "Type the player name to add as admin (or 'cancel'):"
                                        : "Type the player name to remove as admin (or 'cancel'):")));
                    }));
        }

        // Glow cycle
        if (Config.lectern_glow_enabled && LecternGlow.isSupported() && owner.hasPermission("ecs.lectern.glow")) {
            String current = ShopLecternData.getGlowColor(lecternLoc);
            String label = current == null ? GuiHelper.smallCaps("off") : GuiHelper.smallCaps(current.toLowerCase());
            gui.setItem(SLOT_GLOW, new GuiItem(GuiHelper.namedItem(dyeFor(current),
                    GuiHelper.color(GuiHelper.C_INFO + "&l" + GuiHelper.smallCaps("Lectern Glow") + ": &f" + label),
                    " ",
                    GuiHelper.color(GuiHelper.C_BUY + "▸ " + GuiHelper.smallCaps("Left-click") + " &7" + GuiHelper.smallCaps("next color")),
                    GuiHelper.color(GuiHelper.C_DANGER + "▸ " + GuiHelper.smallCaps("Right-click") + " &7" + GuiHelper.smallCaps("turn off"))),
                    e -> {
                        e.setCancelled(true);
                        if (e.isRightClick()) {
                            ShopLecternData.setGlowColor(lecternLoc, null);
                            LecternGlow.clear(lecternLoc.getBlock());
                        } else {
                            String next = nextColor(current);
                            ShopLecternData.setGlowColor(lecternLoc, next);
                            LecternGlow.apply(lecternLoc.getBlock(), LecternGlow.colorFromName(next));
                        }
                        open(owner, lecternLoc);
                    }));
        }

        // Model cycle
        if (Config.lectern_models_enabled && LecternModel.isSupported() && !LecternModels.getModels().isEmpty()
                && owner.hasPermission("ecs.lectern.models")) {
            String currentId = ShopLecternData.getModel(lecternLoc);
            LecternModels.Model cur = LecternModels.get(currentId);
            Material icon = cur != null ? cur.icon : Material.ITEM_FRAME;
            String label = cur != null ? cur.name : GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps("none"));
            gui.setItem(SLOT_MODEL, new GuiItem(GuiHelper.namedItem(icon,
                    GuiHelper.color(GuiHelper.C_TITLE + "&l" + GuiHelper.smallCaps("Model") + ": &r" + label),
                    " ",
                    GuiHelper.color(GuiHelper.C_BUY + "▸ " + GuiHelper.smallCaps("Left-click") + " &7" + GuiHelper.smallCaps("next model")),
                    GuiHelper.color(GuiHelper.C_DANGER + "▸ " + GuiHelper.smallCaps("Right-click") + " &7" + GuiHelper.smallCaps("remove"))),
                    e -> {
                        e.setCancelled(true);
                        if (e.isRightClick()) {
                            ShopLecternData.setModel(lecternLoc, null);
                            LecternModel.remove(lecternLoc.getBlock());
                        } else {
                            String next = nextModel(currentId);
                            ShopLecternData.setModel(lecternLoc, next);
                            LecternModel.refresh(lecternLoc.getBlock());
                        }
                        open(owner, lecternLoc);
                    }));

            if (cur != null) {
                // Rotate button — only for single-command models. Per-facing models
                // are authored per direction, so manual rotation is not offered.
                if (!cur.hasPerFacing()) {
                    int rot = ShopLecternData.getModelRotation(lecternLoc);
                    gui.setItem(SLOT_ROTATE, new GuiItem(GuiHelper.namedItem(Material.COMPASS,
                            GuiHelper.color(GuiHelper.C_INFO + "&l" + GuiHelper.smallCaps("Rotate Model") + ": &f" + rot + "°"),
                            " ",
                            GuiHelper.color(GuiHelper.C_BUY + "▸ " + GuiHelper.smallCaps("Left-click") + " &7" + GuiHelper.smallCaps("turn +90°")),
                            GuiHelper.color(GuiHelper.C_DANGER + "▸ " + GuiHelper.smallCaps("Right-click") + " &7" + GuiHelper.smallCaps("turn -90°"))),
                            e -> {
                                e.setCancelled(true);
                                int next = ShopLecternData.getModelRotation(lecternLoc) + (e.isRightClick() ? -90 : 90);
                                ShopLecternData.setModelRotation(lecternLoc, next);
                                LecternModel.refresh(lecternLoc.getBlock());
                                open(owner, lecternLoc);
                            }));
                }
            }
        }

        gui.setItem(SLOT_CLOSE, new GuiItem(GuiHelper.namedItem(Material.BARRIER,
                GuiHelper.color(GuiHelper.C_DANGER + "&l✖ " + GuiHelper.smallCaps("Close"))),
                e -> { e.setCancelled(true); owner.closeInventory(); }));

        gui.open(owner);
    }

    private List<EzShop> inRangeShops(UUID ownerUuid, Location lecternLoc) {
        return ShopContainer.getShopFromOwner(ownerUuid).stream()
                .filter(s -> s.getLocation() != null && s.getLocation().getWorld() != null)
                .filter(s -> s.getLocation().getWorld().equals(lecternLoc.getWorld()))
                .filter(s -> LecternShopFinderGUI.withinRange(lecternLoc, s.getLocation()))
                .collect(Collectors.toList());
    }

    /** Read the shop owner's name from the lectern's book title (null if none). */
    public static String lecternOwnerName(Location lecternLoc) {
        if (lecternLoc == null || lecternLoc.getWorld() == null) return null;
        BlockState state = lecternLoc.getBlock().getState();
        if (!(state instanceof Lectern)) return null;
        ItemStack book = ((Lectern) state).getInventory().getItem(0);
        if (book == null || !(book.getItemMeta() instanceof BookMeta)) return null;
        String title = ((BookMeta) book.getItemMeta()).getTitle();
        return title == null ? null : title.trim();
    }

    /** A player head wearing the given player's skin, with a name + lore. */
    private static ItemStack ownerHead(OfflinePlayer player, String name, String... lore) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        if (head.getItemMeta() instanceof SkullMeta) {
            SkullMeta meta = (SkullMeta) head.getItemMeta();
            try {
                meta.setOwningPlayer(player);
            } catch (Throwable ignored) {
            }
            if (name != null) meta.setDisplayName(name);
            if (lore != null && lore.length > 0) {
                meta.setLore(java.util.Arrays.asList(lore));
            }
            head.setItemMeta(meta);
        }
        return head;
    }

    // ---- Admin management (called from the chat listener, main thread) ----

    /**
     * Add or remove a co-admin across all of the LECTERN OWNER's in-range shops.
     * {@code viewer} is whoever ran the command (owner or staff) and receives the
     * feedback messages; the shop set comes from the lectern's real owner.
     */
    public static void applyAdmin(Player viewer, Location lecternLoc, String targetName, boolean add) {
        String ownerName = lecternOwnerName(lecternLoc);
        OfflinePlayer shopOwner = (ownerName != null && !ownerName.isEmpty())
                ? Bukkit.getOfflinePlayer(ownerName) : viewer;
        UUID ownerUuid = shopOwner.getUniqueId();

        OfflinePlayer target = Bukkit.getOfflinePlayer(targetName);
        if (target.getUniqueId() == null || (!target.hasPlayedBefore() && !target.isOnline())) {
            viewer.sendMessage(GuiHelper.color(GuiHelper.C_DANGER + GuiHelper.smallCaps("That player was not found.")));
            return;
        }
        if (target.getUniqueId().equals(ownerUuid)) {
            viewer.sendMessage(GuiHelper.color(GuiHelper.C_DANGER + GuiHelper.smallCaps("The owner can't be a co-admin.")));
            return;
        }
        UUID targetUuid = target.getUniqueId();
        List<EzShop> shops = ShopContainer.getShopFromOwner(ownerUuid).stream()
                .filter(s -> s.getLocation() != null && s.getLocation().getWorld() != null)
                .filter(s -> s.getLocation().getWorld().equals(lecternLoc.getWorld()))
                .filter(s -> LecternShopFinderGUI.withinRange(lecternLoc, s.getLocation()))
                .collect(Collectors.toList());

        int changed = 0;
        for (EzShop shop : shops) {
            try {
                if (!shop.getLocation().getChunk().isLoaded()) continue;
                if (setAdmin(shop, targetUuid, add)) changed++;
            } catch (Exception ignored) {
            }
        }
        viewer.sendMessage(GuiHelper.color((add ? GuiHelper.C_BUY : GuiHelper.C_SELL)
                + GuiHelper.smallCaps((add ? "Added " : "Removed ") + targetName + (add ? " as admin on " : " from ") + changed + " shop(s).")));
    }

    private static boolean setAdmin(EzShop shop, UUID targetUuid, boolean add) {
        if (!(shop.getLocation().getBlock().getState() instanceof TileState)) return false;
        TileState state = (TileState) shop.getLocation().getBlock().getState();
        PersistentDataContainer pdc = state.getPersistentDataContainer();
        List<UUID> admins = Utils.getAdminsList(pdc);
        boolean changed;
        if (add) {
            if (admins.contains(targetUuid)) return false;
            admins.add(targetUuid);
            changed = true;
        } else {
            changed = admins.remove(targetUuid);
            if (!changed) return false;
        }
        String adminsString = admins.isEmpty() ? "none" : admins.stream().map(UUID::toString).collect(Collectors.joining("@"));
        pdc.set(new NamespacedKey(EzChestShop.DATA_NAMESPACE, "admins"), PersistentDataType.STRING, adminsString);
        state.update();
        try {
            ShopContainer.getShopSettings(shop.getLocation()).setAdmins(adminsString);
        } catch (Exception ignored) {
        }
        return true;
    }

    // ---- helpers ----

    private String nextColor(String current) {
        if (current == null) return GLOW_ORDER[0];
        for (int i = 0; i < GLOW_ORDER.length; i++) {
            if (GLOW_ORDER[i].equalsIgnoreCase(current)) return GLOW_ORDER[(i + 1) % GLOW_ORDER.length];
        }
        return GLOW_ORDER[0];
    }

    private String nextModel(String currentId) {
        List<LecternModels.Model> list = LecternModels.getModels();
        if (list.isEmpty()) return null;
        if (currentId == null) return list.get(0).id;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id.equalsIgnoreCase(currentId)) {
                return (i + 1 < list.size()) ? list.get(i + 1).id : null; // wrap to none
            }
        }
        return list.get(0).id;
    }

    private Material dyeFor(String colorName) {
        if (colorName == null) return Material.GRAY_DYE;
        switch (colorName.toUpperCase()) {
            case "RED": return Material.RED_DYE;
            case "ORANGE": return Material.ORANGE_DYE;
            case "YELLOW": return Material.YELLOW_DYE;
            case "LIME": return Material.LIME_DYE;
            case "AQUA": case "CYAN": return Material.CYAN_DYE;
            case "BLUE": return Material.BLUE_DYE;
            case "PURPLE": return Material.PURPLE_DYE;
            case "PINK": case "MAGENTA": return Material.PINK_DYE;
            case "WHITE": return Material.WHITE_DYE;
            default: return Material.GRAY_DYE;
        }
    }

    /** Move matching items from the owner's inventory into their in-range shops. */
    private void doFill(Player owner, List<EzShop> shops) {
        int totalMoved = 0;
        for (EzShop shop : shops) {
            try {
                Location loc = shop.getLocation();
                if (loc == null || loc.getWorld() == null || !loc.getChunk().isLoaded()) continue;
                ItemStack item = shop.getShopItem();
                if (item == null) continue;
                int have = Utils.howManyOfItemExists(owner.getInventory().getStorageContents(), item);
                if (have <= 0) continue;
                Inventory inv = Utils.getBlockInventory(loc.getBlock());
                if (inv == null) continue;

                ItemStack batch = item.clone();
                batch.setAmount(have);
                HashMap<Integer, ItemStack> leftover = inv.addItem(batch);
                int notAdded = leftover.values().stream().mapToInt(ItemStack::getAmount).sum();
                int added = have - notAdded;
                if (added > 0) {
                    ItemStack rem = item.clone();
                    rem.setAmount(added);
                    Utils.removeItem(owner.getInventory(), rem);
                    totalMoved += added;
                }
            } catch (Exception ignored) {
            }
        }
        owner.updateInventory();
        if (totalMoved > 0) {
            owner.sendMessage(GuiHelper.color(GuiHelper.C_BUY + GuiHelper.smallCaps("Refilled your shops with ") + "&f" + totalMoved + " " + GuiHelper.C_BUY + GuiHelper.smallCaps("items.")));
        } else {
            owner.sendMessage(GuiHelper.color(GuiHelper.C_MUTED + GuiHelper.smallCaps("Nothing to move — no matching items, or shops are full.")));
        }
    }
}
