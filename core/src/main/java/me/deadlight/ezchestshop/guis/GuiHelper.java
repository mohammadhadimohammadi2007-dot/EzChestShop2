package me.deadlight.ezchestshop.guis;

import dev.triumphteam.gui.guis.Gui;
import me.deadlight.ezchestshop.utils.Utils;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Small shared helpers for the /shop browser GUIs. */
final class GuiHelper {

    private GuiHelper() {}

    // --- Palette (hex, applied via Utils.colorify which understands #RRGGBB) ---
    static final String C_TITLE   = "#FFD24A"; // warm gold – headers
    static final String C_ACCENT  = "#FFE9A8"; // soft cream – secondary text
    static final String C_MUTED   = "#9AA0A6"; // muted gray – info lines
    static final String C_BUY     = "#57E389"; // green – buy / positive
    static final String C_SELL    = "#FF8A5B"; // orange – sell
    static final String C_PRICE   = "#FFD24A"; // gold – prices
    static final String C_DANGER  = "#FF6B6B"; // red – warnings / close
    static final String C_INFO    = "#7FB3FF"; // blue – neutral info / teleport
    static final String C_DARK    = "#4A4F57"; // dark gray – readable secondary text on light GUI backgrounds

    private static final char[] SMALL_CAPS = {
            'ᴀ','ʙ','ᴄ','ᴅ','ᴇ','ꜰ','ɢ','ʜ','ɪ','ᴊ','ᴋ','ʟ','ᴍ',
            'ɴ','ᴏ','ᴘ','ǫ','ʀ','ѕ','ᴛ','ᴜ','ᴠ','ᴡ','x','ʏ','ᴢ'
    };

    /** Convert ASCII letters to the small-caps unicode set used for a cleaner UI look. */
    static String smallCaps(String input) {
        if (input == null) return "";
        StringBuilder sb = new StringBuilder(input.length());
        for (char c : input.toCharArray()) {
            char lower = Character.toLowerCase(c);
            if (lower >= 'a' && lower <= 'z') {
                sb.append(SMALL_CAPS[lower - 'a']);
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /**
     * Cancel EVERY interaction on the GUI (top + player inventory, drags and
     * outside clicks). This is the core dupe / item-loss guard: with all clicks
     * cancelled the cursor can never hold an item, so nothing can be inserted,
     * swapped, or duplicated. Individual buttons still run their own action.
     */
    static void lockInteractions(Gui gui) {
        gui.setDefaultClickAction(e -> e.setCancelled(true));
        gui.setPlayerInventoryAction(e -> e.setCancelled(true));
        gui.setOutsideClickAction(e -> e.setCancelled(true));
        gui.setDragAction(e -> e.setCancelled(true));
    }

    static ItemStack namedItem(Material material, String name, String... loreLines) {
        ItemStack item = new ItemStack(material == null ? Material.STONE : material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            if (name != null) meta.setDisplayName(name);
            if (loreLines != null && loreLines.length > 0) {
                meta.setLore(new ArrayList<>(Arrays.asList(loreLines)));
            }
            item.setItemMeta(meta);
        }
        return item;
    }

    /** Set a display name and lore on an existing item (e.g. a pre-built head). */
    static ItemStack withNameLore(ItemStack base, String name, String... loreLines) {
        ItemMeta meta = base.getItemMeta();
        if (meta != null) {
            if (name != null) meta.setDisplayName(name);
            if (loreLines != null && loreLines.length > 0) {
                meta.setLore(new ArrayList<>(Arrays.asList(loreLines)));
            }
            base.setItemMeta(meta);
        }
        return base;
    }

    /** Clone an item and replace its lore with the given lines (display name kept). */
    static ItemStack withLore(ItemStack base, List<String> lore) {
        ItemStack item = base.clone();
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setLore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    static String color(String s) {
        return Utils.colorify(s == null ? "" : s);
    }
}
