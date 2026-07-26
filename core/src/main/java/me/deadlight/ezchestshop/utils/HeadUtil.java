package me.deadlight.ezchestshop.utils;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.profile.PlayerProfile;
import org.bukkit.profile.PlayerTextures;

import java.lang.reflect.Field;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Builds player-head {@link ItemStack}s from a flexible "spec" string so GUI
 * icons in the /shop system can be custom heads instead of plain materials.
 * <p>
 * A spec may be:
 * <ul>
 *   <li>a <b>player name</b> — e.g. {@code Notch} (renders only on online-mode
 *       servers, for accounts the server has already seen);</li>
 *   <li>a <b>texture URL</b> — {@code http(s)://textures.minecraft.net/texture/...};</li>
 *   <li>a <b>base64 texture value</b> — the long string from head databases.</li>
 * </ul>
 * URL/base64 render on any server. The modern Bukkit {@link PlayerProfile} API
 * (1.18.1+) is used when present; on 1.16–1.17 it falls back to reflecting a
 * GameProfile onto the skull meta, so custom skins work on every supported version.
 */
public final class HeadUtil {

    private HeadUtil() {}

    private static final Pattern URL_IN_JSON = Pattern.compile("\"url\"\\s*:\\s*\"([^\"]+)\"");

    /** Build a head item from a spec (player name / URL / base64). */
    public static ItemStack fromSpec(String spec) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        if (spec == null || spec.trim().isEmpty()) return item;
        spec = spec.trim();

        if (!(item.getItemMeta() instanceof SkullMeta)) return item;
        SkullMeta meta = (SkullMeta) item.getItemMeta();

        String url = null;
        String base64 = null;
        if (spec.startsWith("http://") || spec.startsWith("https://")) {
            url = spec;
            base64 = base64FromUrl(spec);
        } else if (isLikelyBase64(spec)) {
            base64 = spec;
            url = urlFromBase64(spec);
        }

        if (url != null || base64 != null) {
            boolean ok;
            // The try/catch here (not just inside applyModern) also contains a
            // NoClassDefFoundError if the PlayerProfile API is absent (1.16/1.17).
            try {
                ok = applyModern(meta, url);
            } catch (Throwable noModernApi) {
                ok = false;
            }
            if (!ok) {
                try {
                    applyLegacy(meta, base64);
                } catch (Throwable ignored) {
                    // leave a blank head
                }
            }
        } else {
            // Treat as a player name (works on online-mode servers).
            try {
                meta.setOwningPlayer(Bukkit.getOfflinePlayer(spec));
            } catch (Throwable ignored) {
            }
        }
        item.setItemMeta(meta);
        return item;
    }

    /** Modern Bukkit PlayerProfile API (1.18.1+). Returns true on success. */
    private static boolean applyModern(SkullMeta meta, String url) {
        if (url == null) return false;
        try {
            PlayerProfile profile = Bukkit.createPlayerProfile(UUID.randomUUID());
            PlayerTextures textures = profile.getTextures();
            textures.setSkin(new URL(url));
            profile.setTextures(textures);
            meta.setOwnerProfile(profile);
            return true;
        } catch (Throwable noModernApi) {
            return false;
        }
    }

    /** 1.16–1.17 fallback: reflect a com.mojang.authlib GameProfile onto the meta. */
    private static boolean applyLegacy(SkullMeta meta, String base64) {
        if (base64 == null) return false;
        try {
            Class<?> gameProfileClass = Class.forName("com.mojang.authlib.GameProfile");
            Class<?> propertyClass = Class.forName("com.mojang.authlib.properties.Property");
            Object profile = gameProfileClass.getConstructor(UUID.class, String.class)
                    .newInstance(UUID.randomUUID(), "ecs_head");
            Object properties = gameProfileClass.getMethod("getProperties").invoke(profile);

            Object property;
            try {
                property = propertyClass.getConstructor(String.class, String.class).newInstance("textures", base64);
            } catch (NoSuchMethodException legacy) {
                property = propertyClass.getConstructor(String.class, String.class, String.class)
                        .newInstance("textures", base64, null);
            }
            properties.getClass().getMethod("put", Object.class, Object.class)
                    .invoke(properties, "textures", property);

            Field profileField = meta.getClass().getDeclaredField("profile");
            profileField.setAccessible(true);
            profileField.set(meta, profile);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isLikelyBase64(String s) {
        // Player names are <=16 chars; texture values are long base64 blobs.
        if (s.length() < 40) return false;
        return s.matches("[A-Za-z0-9+/=]+");
    }

    private static String urlFromBase64(String base64) {
        try {
            String json = new String(Base64.getDecoder().decode(base64), StandardCharsets.UTF_8);
            Matcher m = URL_IN_JSON.matcher(json);
            if (m.find()) return m.group(1);
        } catch (IllegalArgumentException notBase64) {
            // fall through
        }
        return null;
    }

    private static String base64FromUrl(String url) {
        String json = "{\"textures\":{\"SKIN\":{\"url\":\"" + url + "\"}}}";
        return Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }
}
