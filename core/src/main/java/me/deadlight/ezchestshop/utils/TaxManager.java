package me.deadlight.ezchestshop.utils;

import me.deadlight.ezchestshop.EzChestShop;
import me.deadlight.ezchestshop.data.Config;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;

import java.util.UUID;

/**
 * Central place for the configurable purchase/sale tax.
 * <p>
 * The prices that owners configure are always treated as the BASE price:
 * the owner receives (on buy) or pays (on sell) exactly the base price.
 * The tax is borne by the customer:
 * <ul>
 *     <li>on BUY the customer pays {@code base + tax}</li>
 *     <li>on SELL the customer receives {@code base - tax}</li>
 * </ul>
 * The collected tax is either removed from the economy (sink) or deposited
 * into a configured account, depending on {@code economy.tax.account}.
 */
public class TaxManager {

    private TaxManager() {}

    /** Tax amount charged on a buy transaction of the given base price. */
    public static double getBuyTax(double basePrice) {
        if (!Config.tax_enabled || !Config.tax_on_buy) return 0;
        return round(basePrice * Config.tax_percentage / 100.0);
    }

    /** Tax amount charged on a sell transaction of the given base price. */
    public static double getSellTax(double basePrice) {
        if (!Config.tax_enabled || !Config.tax_on_sell) return 0;
        return round(basePrice * Config.tax_percentage / 100.0);
    }

    /** Price a customer actually pays when buying (base + buy tax). */
    public static double displayBuyPrice(double basePrice) {
        return basePrice + getBuyTax(basePrice);
    }

    /** Price a customer actually receives when selling (base - sell tax). */
    public static double displaySellPrice(double basePrice) {
        double result = basePrice - getSellTax(basePrice);
        return result < 0 ? 0 : result;
    }

    /**
     * Route collected tax to its destination. If no account is configured the
     * money simply disappears (economy sink). Never deposits into XP — a sink
     * makes no sense for XP, and an account deposit uses Vault only.
     */
    public static void collect(double taxAmount) {
        if (taxAmount <= 0) return;
        String account = Config.tax_account;
        if (account == null || account.trim().isEmpty()) {
            return; // sink
        }
        if (Config.useXP) {
            // XP economy has no offline account balance to deposit into; treat as sink.
            return;
        }
        try {
            Economy econ = EzChestShop.getEconomy();
            if (econ == null) return;
            OfflinePlayer target = resolveAccount(account.trim());
            if (target != null) {
                econ.depositPlayer(target, taxAmount);
            }
        } catch (Exception ignored) {
            // Never let tax routing break a transaction.
        }
    }

    private static OfflinePlayer resolveAccount(String account) {
        try {
            return Bukkit.getOfflinePlayer(UUID.fromString(account));
        } catch (IllegalArgumentException notAUuid) {
            return Bukkit.getOfflinePlayer(account);
        }
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
