package me.deadlight.ezchestshop.guis;
import dev.triumphteam.gui.guis.Gui;
import dev.triumphteam.gui.guis.GuiItem;
import me.deadlight.ezchestshop.data.Config;
import me.deadlight.ezchestshop.data.gui.ContainerGui;
import me.deadlight.ezchestshop.data.gui.ContainerGuiItem;
import me.deadlight.ezchestshop.data.gui.GuiData;
import me.deadlight.ezchestshop.data.LanguageManager;
import me.deadlight.ezchestshop.data.ShopContainer;
import me.deadlight.ezchestshop.EzChestShop;
import me.deadlight.ezchestshop.listeners.ChatListener;
import me.deadlight.ezchestshop.utils.holograms.ShopHologram;
import me.deadlight.ezchestshop.utils.objects.ChatWaitObject;
import me.deadlight.ezchestshop.utils.objects.EzShop;
import me.deadlight.ezchestshop.utils.objects.ShopSettings;
import me.deadlight.ezchestshop.utils.ChatInput;
import me.deadlight.ezchestshop.utils.SignMenuFactory;
import me.deadlight.ezchestshop.utils.Utils;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.TileState;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

public class SettingsGUI {
    public static LanguageManager lm = new LanguageManager();
    //msgtoggle 0/1
    //dbuy 0/1
    //dsell 0/1
    //admins [list of uuids seperated with @ in string form]
    //shareincome 0/1
    //logs [list of infos seperated by @ in string form]
    //trans [list of infos seperated by @ in string form]
    //adminshop 0/1

    public void showGUI(Player player, Block containerBlock, boolean isAdmin) {

        ContainerGui container = GuiData.getSettings();
        PersistentDataContainer dataContainer = ((TileState)containerBlock.getState()).getPersistentDataContainer();

        boolean isAdminShop = dataContainer.get(new NamespacedKey(EzChestShop.DATA_NAMESPACE, "adminshop"), PersistentDataType.INTEGER) == 1;


        Gui gui = new Gui(container.getRows(), lm.settingsGuiTitle());

        gui.getFiller().fill(container.getBackground());

        //trans This menu will not be available for now, until I find a way to make it work properly
//        if (container.hasItem("latest-transactions")) {
//            ContainerGuiItem lastTransItem = container.getItem("latest-transactions").setName(lm.latestTransactionsTitle());
//            GuiItem lastTrans = new GuiItem(lastTransItem.getItem(), event -> {
//               event.setCancelled(true);
//               LogsGUI logsGUI = new LogsGUI();
//               logsGUI.showGUI(player, dataContainer, containerBlock, LogType.TRANSACTION, isAdmin);
//            });
//
//            Utils.addItemIfEnoughSlots(gui, lastTransItem.getSlot(), lastTrans);
//        }

        //I was going to add logs section which would be about actions in that containerBlock shop but I decided not to implement it. maybe later
//        //settings change logs
//        ItemStack lastLogsItem = new ItemStack(Material.PAPER, 1);
//        ItemMeta lastLogsMeta = lastLogsItem.getItemMeta();
//        lastLogsMeta.setDisplayName(Utils.color("&aLatest Logs"));
//        lastLogsItem.setItemMeta(lastLogsMeta);
//        GuiItem lastLogs = new GuiItem(lastLogsItem, event -> {
//           event.setCancelled(true);
//            LogsGUI logsGUI = new LogsGUI();
//            logsGUI.showGUI(player, dataContainer, rightChest, LogType.ACTION, isAdmin);
//        });


        //Message Toggle Item
        if (container.hasItem("toggle-transaction-message-on") && container.hasItem("toggle-transaction-message-off")) {
            boolean isToggleMessageOn = dataContainer.get(new NamespacedKey(EzChestShop.DATA_NAMESPACE, "msgtoggle"), PersistentDataType.INTEGER) == 1;
            ContainerGuiItem messageToggleItem = container.getItem(isToggleMessageOn ? "toggle-transaction-message-on" : "toggle-transaction-message-off")
                    .setName(lm.toggleTransactionMessageButton()).setLore(toggleMessageChooser(isToggleMessageOn, lm));
            GuiItem messageToggle = new GuiItem(messageToggleItem.getItem(), event -> {
                event.setCancelled(true);
                //start the functionality for toggle message
                if (dataContainer.get(new NamespacedKey(EzChestShop.DATA_NAMESPACE, "msgtoggle"), PersistentDataType.INTEGER) == 1) {
                    TileState state = ((TileState)containerBlock.getState());
                    state.getPersistentDataContainer().set(new NamespacedKey(EzChestShop.DATA_NAMESPACE, "msgtoggle"), PersistentDataType.INTEGER, 0);
                    state.update();
                    player.sendMessage(lm.toggleTransactionMessageOffInChat());
                    showGUI(player, containerBlock, isAdmin);
                    ShopContainer.getShopSettings(containerBlock.getLocation()).setMsgtoggle(false);
                } else {
                    TileState state = ((TileState)containerBlock.getState());
                    state.getPersistentDataContainer().set(new NamespacedKey(EzChestShop.DATA_NAMESPACE, "msgtoggle"), PersistentDataType.INTEGER, 1);
                    state.update();
                    player.sendMessage(lm.toggleTransactionMessageOnInChat());
                    showGUI(player, containerBlock, isAdmin);
                    ShopContainer.getShopSettings(containerBlock.getLocation()).setMsgtoggle(true);

                }
            });
            Utils.addItemIfEnoughSlots(gui, messageToggleItem.getSlot(), messageToggle);
        }




        //Message Toggle Item
        if (container.hasItem("disable-buy-on") && container.hasItem("disable-buy-off")) {
            boolean isBuyDisabled = dataContainer.get(new NamespacedKey(EzChestShop.DATA_NAMESPACE, "dbuy"), PersistentDataType.INTEGER) == 1;
            ContainerGuiItem buyDisabledItem = container.getItem(isBuyDisabled ? "disable-buy-on" : "disable-buy-off")
                    .setName(lm.disableBuyingButtonTitle()).setLore(buyMessageChooser(isBuyDisabled, lm));
            GuiItem buyDisabled = new GuiItem(buyDisabledItem.getItem(), event -> {
                event.setCancelled(true);
                //start the functionality for disabling buy
                if (dataContainer.get(new NamespacedKey(EzChestShop.DATA_NAMESPACE, "dbuy"), PersistentDataType.INTEGER) == 1) {
                    TileState state = ((TileState)containerBlock.getState());
                    state.getPersistentDataContainer().set(new NamespacedKey(EzChestShop.DATA_NAMESPACE, "dbuy"), PersistentDataType.INTEGER, 0);
                    state.update();
                    player.sendMessage(lm.disableBuyingOffInChat());
                    showGUI(player, containerBlock, isAdmin);
                    ShopContainer.getShopSettings(containerBlock.getLocation()).setDbuy(false);
                } else {
                    TileState state = ((TileState)containerBlock.getState());
                    state.getPersistentDataContainer().set(new NamespacedKey(EzChestShop.DATA_NAMESPACE, "dbuy"), PersistentDataType.INTEGER, 1);
                    state.update();
                    player.sendMessage(lm.disableBuyingOnInChat());
                    showGUI(player, containerBlock, isAdmin);
                    ShopContainer.getShopSettings(containerBlock.getLocation()).setDbuy(true);
                }
                ShopHologram.getHologram(containerBlock.getState().getLocation(), player).updateDbuy();

            });
            Utils.addItemIfEnoughSlots(gui, buyDisabledItem.getSlot(), buyDisabled);
        }

        if (container.hasItem("disable-sell-on") && container.hasItem("disable-sell-off")) {
            boolean isSellDisabled = dataContainer.get(new NamespacedKey(EzChestShop.DATA_NAMESPACE, "dsell"), PersistentDataType.INTEGER) == 1;
            ContainerGuiItem sellDisabledItem = container.getItem(isSellDisabled ? "disable-sell-on" : "disable-sell-off")
                    .setName(lm.disableSellingButtonTitle()).setLore(sellMessageChooser(isSellDisabled, lm));
            GuiItem sellDisabled = new GuiItem(sellDisabledItem.getItem(), event -> {
                event.setCancelled(true);
                //start the functionality for disabling sell
                if (dataContainer.get(new NamespacedKey(EzChestShop.DATA_NAMESPACE, "dsell"), PersistentDataType.INTEGER) == 1) {
                    TileState state = ((TileState)containerBlock.getState());
                    state.getPersistentDataContainer().set(new NamespacedKey(EzChestShop.DATA_NAMESPACE, "dsell"), PersistentDataType.INTEGER, 0);
                    state.update();
                    player.sendMessage(lm.disableSellingOffInChat());
                    showGUI(player, containerBlock, isAdmin);
                    ShopContainer.getShopSettings(containerBlock.getLocation()).setDsell(false);
                } else {
                    TileState state = ((TileState)containerBlock.getState());
                    state.getPersistentDataContainer().set(new NamespacedKey(EzChestShop.DATA_NAMESPACE, "dsell"), PersistentDataType.INTEGER, 1);
                    state.update();
                    player.sendMessage(lm.disableSellingOnInChat());
                    showGUI(player, containerBlock, isAdmin);
                    ShopContainer.getShopSettings(containerBlock.getLocation()).setDsell(true);
                }
                ShopHologram.getHologram(containerBlock.getState().getLocation(), player).updateDsell();
            });
            Utils.addItemIfEnoughSlots(gui, sellDisabledItem.getSlot(), sellDisabled);
        }

        //How it saves the owners? like this man
        //if empty: "none"
        //otherwise: UUID@UUID@UUID@UUID
        if (!isAdmin) {
            boolean hastAtLeastOneAdmin = !dataContainer.get(new NamespacedKey(EzChestShop.DATA_NAMESPACE, "admins"), PersistentDataType.STRING).equals("none");
            if (container.hasItem("shop-admins")) {
                ContainerGuiItem signItem = container.getItem("shop-admins").setName(lm.shopAdminsButtonTitle()).setLore(signLoreChooser(hastAtLeastOneAdmin, dataContainer, lm));
                GuiItem signItemg = new GuiItem(signItem.getItem(), event -> {
                    event.setCancelled(true);
                    //do the job
                    if (event.getClick() == ClickType.LEFT) {
                        //left click == add admin

                        ChatListener.chatmap.put(player.getUniqueId(), new ChatWaitObject("none", "add", containerBlock));
                        player.closeInventory();
                        player.sendMessage(lm.addingAdminWaiting());


                    } else if (event.getClick() == ClickType.RIGHT) {
                        //right click == remove admin
                        ChatListener.chatmap.put(player.getUniqueId(), new ChatWaitObject("none", "remove", containerBlock));
                        player.closeInventory();
                        player.sendMessage(lm.removingAdminWaiting());
                    }

                });
                Utils.addItemIfEnoughSlots(gui, signItem.getSlot(), signItemg);
            }
            if (container.hasItem("share-income-on") && container.hasItem("share-income-off")) {
                boolean isSharedIncome = dataContainer.get(new NamespacedKey(EzChestShop.DATA_NAMESPACE, "shareincome"), PersistentDataType.INTEGER) == 1;
                ContainerGuiItem sharedIncomeItem = container.getItem(isSharedIncome ? "share-income-on" : "share-income-off")
                        .setName(lm.shareIncomeButtonTitle()).setLore(shareIncomeLoreChooser(isSharedIncome, lm));
                GuiItem sharedIncome = new GuiItem(sharedIncomeItem.getItem(), event -> {
                    event.setCancelled(true);
                    //start the functionality for shared income

                    if (dataContainer.get(new NamespacedKey(EzChestShop.DATA_NAMESPACE, "shareincome"), PersistentDataType.INTEGER) == 1) {
                        TileState state = ((TileState)containerBlock.getState());
                        state.getPersistentDataContainer().set(new NamespacedKey(EzChestShop.DATA_NAMESPACE, "shareincome"), PersistentDataType.INTEGER, 0);
                        state.update();
                        player.sendMessage(lm.sharedIncomeOffInChat());
                        showGUI(player, containerBlock, isAdmin);
                        ShopContainer.getShopSettings(containerBlock.getLocation()).setShareincome(false);
                    } else {
                        TileState state = ((TileState)containerBlock.getState());
                        state.getPersistentDataContainer().set(new NamespacedKey(EzChestShop.DATA_NAMESPACE, "shareincome"), PersistentDataType.INTEGER, 1);
                        state.update();
                        player.sendMessage(lm.sharedIncomeOnInChat());
                        showGUI(player, containerBlock, isAdmin);
                        ShopContainer.getShopSettings(containerBlock.getLocation()).setShareincome(true);
                    }


                });
                if (hastAtLeastOneAdmin) {
                    if (dataContainer.get(new NamespacedKey(EzChestShop.DATA_NAMESPACE, "adminshop"), PersistentDataType.INTEGER) == 0) {
                        Utils.addItemIfEnoughSlots(gui, sharedIncomeItem.getSlot(), sharedIncome);
                    }

                }
            }

            if (container.hasItem("customize-hologram-message")) {

                int maxMessages = Utils.getMaxPermission(player, "ecs.shops.hologram.messages.limit.");
                int currentMessages = ShopSettings.getAllCustomMessages(ShopContainer.getShop(containerBlock.getLocation()).getOwnerID().toString()).size();

                ContainerGuiItem customMessageItemStack = container.getItem("customize-hologram-message")
                        .setName(lm.hologramMessageButtonTitle());
                boolean hasNoMaxShopLimit = maxMessages == -1;
                boolean hasPermissionLimit = Config.permission_hologram_message_limit;
                // if hasNoMaxShopLimit and hasPermissionLimit are true, value should be false.
                // if hasNoMaxShopLimit is true and hasPermissionLimit is false, value should be false.
                // if hasNoMaxShopLimit is false and hasPermissionLimit is true, value should be true.
                // if hasNoMaxShopLimit is false and hasPermissionLimit is false, value should be false.
                boolean value = hasNoMaxShopLimit && hasPermissionLimit ? false : hasNoMaxShopLimit ? false : hasPermissionLimit;
                customMessageItemStack.setLore(((maxMessages - currentMessages > 0 && hasPermissionLimit) || !hasPermissionLimit) || hasNoMaxShopLimit  ?
                        lm.hologramMessageButtonLore(player, ShopContainer.getShop(containerBlock.getLocation()).getOwnerID().toString()) :
                        lm.hologramMessageButtonLoreMaxReached(player));
                GuiItem customMessageItem = new GuiItem(customMessageItemStack.getItem(), event -> {
                    event.setCancelled(true);
                    if (maxMessages - currentMessages > 0 || !value) {
                        if (event.isRightClick()) {
                            CustomMessageManageGUI customMessageManageGUI = new CustomMessageManageGUI();
                            customMessageManageGUI.showGUI(player, containerBlock, isAdmin);
                        } else {
                            openCustomMessageEditor(player, containerBlock.getLocation());
                        }
                    } else {
                        CustomMessageManageGUI customMessageManageGUI = new CustomMessageManageGUI();
                        customMessageManageGUI.showGUI(player, containerBlock, isAdmin);
                    }
                });
                if (Config.settings_hologram_message_enabled) {
                    Utils.addItemIfEnoughSlots(gui, customMessageItemStack.getSlot(), customMessageItem);
                }
            }
        }


        String rotation = dataContainer.get(new NamespacedKey(EzChestShop.DATA_NAMESPACE, "rotation"), PersistentDataType.STRING);
        rotation = rotation == null ? Config.settings_defaults_rotation : rotation;
        if (container.hasItem("hologram-rotation-" + rotation) || container.hasItem("hologram-rotation-all")) {
            ContainerGuiItem rotationItemStack;
            if (container.hasItem("hologram-rotation-" + rotation)) {
                rotationItemStack = container.getItem("hologram-rotation-" + rotation)
                        .setName(lm.rotateHologramButtonTitle()).setLore(lm.rotateHologramButtonLore(rotation));
            } else {
                rotationItemStack = container.getItem("hologram-rotation-all")
                        .setName(lm.rotateHologramButtonTitle()).setLore(lm.rotateHologramButtonLore(rotation));
            }

            GuiItem rotationItem = new GuiItem(rotationItemStack.getItem(), event -> {
                event.setCancelled(true);
                String next_rotation;
                if (event.getClick() == ClickType.LEFT) {
                    next_rotation = Utils.getPreviousRotation(ShopContainer.getShopSettings(containerBlock.getLocation()).getRotation());
                } else if (event.getClick() == ClickType.RIGHT) {
                    next_rotation = Utils.getNextRotation(ShopContainer.getShopSettings(containerBlock.getLocation()).getRotation());
                } else {
                    return;
                }
                TileState state = ((TileState)containerBlock.getState());
                state.getPersistentDataContainer().set(new NamespacedKey(EzChestShop.DATA_NAMESPACE, "rotation"), PersistentDataType.STRING, next_rotation);
                state.update();
                player.sendMessage(lm.rotateHologramInChat(next_rotation));
                showGUI(player, containerBlock, isAdmin);
                ShopContainer.getShopSettings(containerBlock.getLocation()).setRotation(next_rotation);
                if (Config.holodistancing) {
                    ShopHologram.getHologram(containerBlock.getLocation(), player).updatePosition();
                }
            });

            if (Config.holo_rotation) {
                Utils.addItemIfEnoughSlots(gui, rotationItemStack.getSlot(), rotationItem);
            }
        }


        if (container.hasItem("change-price")) {

            ContainerGuiItem priceItemStack = container.getItem("change-price")
                    .setName(lm.changePricesButtonTitle()).setLore(lm.changePricesButtonLore());
            GuiItem priceItem = new GuiItem(priceItemStack.getItem(), event -> {
                event.setCancelled(true);
                // Left = sell price, Right = buy price. The old fake-sign editor
                // broke on newer versions, so we ask for the number in chat instead.
                if (event.getClick() == ClickType.LEFT) {
                    promptPriceChange(player, containerBlock, false);
                } else if (event.getClick() == ClickType.RIGHT) {
                    promptPriceChange(player, containerBlock, true);
                }
            });
            Utils.addItemIfEnoughSlots(gui, priceItemStack.getSlot(), priceItem);
        }

        if (container.hasItem("back")) {
            ContainerGuiItem backItemStack = container.getItem("back")
                    .setName(lm.backToShopGuiButton());
            GuiItem backItem = new GuiItem(backItemStack.getItem(), event -> {
               event.setCancelled(true);
                String owneruuid = dataContainer.get(new NamespacedKey(EzChestShop.DATA_NAMESPACE, "owner"), PersistentDataType.STRING);

                if (isAdminShop) {
                    ServerShopGUI serverShopGUI = new ServerShopGUI();
                    serverShopGUI.showGUI(player, dataContainer, containerBlock);
                    return;
                }

                if (player.getUniqueId().toString().equalsIgnoreCase(owneruuid) || isAdmin) {
                    if (player.hasPermission("ecs.admin")) {
                        AdminShopGUI adminShopGUI = new AdminShopGUI();
                        adminShopGUI.showGUI(player, dataContainer, containerBlock);
                        return;
                    }
                    //owner show special gui
                    OwnerShopGUI ownerShopGUI = new OwnerShopGUI();
                    ownerShopGUI.showGUI(player, dataContainer, containerBlock, isAdmin);


                } else {

                    //the only scenario that remains is when that person has an admin permission
                    //just in case, i check again for player's permission
                    if (player.hasPermission("ecs.admin")) {
                        AdminShopGUI adminShopGUI = new AdminShopGUI();
                        adminShopGUI.showGUI(player, dataContainer, containerBlock);
                    } else {
                        player.closeInventory();
                    }
                }

            });
            Utils.addItemIfEnoughSlots(gui, backItemStack.getSlot(), backItem);
        }

        gui.open(player);

    }


    private Material grayGreenChooser(boolean data) {
        if (data) {
            return Material.LIME_DYE;
        }
        return Material.GRAY_DYE;
    }

    private List<String> toggleMessageChooser(boolean data, LanguageManager lm) {
        List<String> lores;
        String status;
        if (data) {
            status = lm.statusOn();
        } else {
            status = lm.statusOff();
        }
        lores = lm.toggleTransactionMessageButtonLore(status);

        return lores;
     }
     private List<String> buyMessageChooser(boolean data, LanguageManager lm) {
        List<String> lores;
        String status;
         if (data) {
             status = lm.statusOn();
         } else {
             status = lm.statusOff();
         }
         lores = lm.disableBuyingButtonLore(status);

        return lores;
     }

    private List<String> sellMessageChooser(boolean data, LanguageManager lm) {
        List<String> lores;
        String status;
        if (data) {
            status = lm.statusOn();
        } else {
            status = lm.statusOff();
        }
        lores = lm.disableSellingButtonLore(status);
        return lores;
    }

    private List<String> shareIncomeLoreChooser(boolean data, LanguageManager lm) {
        List<String> lores;
        String status;
        if (data) {
            status = lm.statusOn();
        } else {
            status = lm.statusOff();
        }
        lores = lm.shareIncomeButtonLore(status);
        return lores;
    }

     private List<String> signLoreChooser(boolean data, PersistentDataContainer container, LanguageManager lm) {
        List<String> lores;
        String status;

        if (data) {
            //has at least one admin
            StringBuilder adminsListString = new StringBuilder("&a");
            List<UUID> admins = Utils.getAdminsList(container);
            boolean first = false;
            for (UUID admin : admins) {
                OfflinePlayer offlinePlayer = Bukkit.getOfflinePlayer(admin);
                if (first) {

                    adminsListString.append(", ").append(offlinePlayer.getName());

                } else {
                    adminsListString.append(offlinePlayer.getName());
                    first = true;
                }
            }

            status = adminsListString.toString();
        } else {
            status = lm.nobodyStatusAdmins();
        }

        lores = lm.shopAdminsButtonLore(status);

        return lores;
     }

     private boolean checkIfOn(Material itemMat) {
        if (itemMat.equals(Material.LIME_DYE)) {
            return true;
        } else {
            return false;
        }

     }

     /**
      * Ask the player (in chat) for a new buy/sell price, then apply it. Replaces
      * the old fake-sign editor which was NMS-per-version and broke on newer MC.
      */
     private void promptPriceChange(Player player, Block containerBlock, boolean isBuy) {
         player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 1.0f, 1.0f);
         String label = isBuy ? "&abuy" : "&6sell";
         ChatInput.request(player, "&eEnter the new " + label + " &eprice:", input -> {
             if (!player.isOnline()) return;
             if (!ShopContainer.isShop(containerBlock.getLocation())) {
                 player.sendMessage(lm.chestShopProblem());
                 return;
             }
             if (!Utils.isNumeric(input)) {
                 player.sendMessage(lm.wrongInput());
                 return;
             }
             double amount = Double.parseDouble(input);
             if (amount < 0) {
                 player.sendMessage(lm.negativePrice());
                 return;
             }
             if (changePrice(containerBlock.getState(), isBuy, amount, player, containerBlock)) {
                 ShopContainer.changePrice(containerBlock.getState(), amount, isBuy);
                 if (isBuy) {
                     ShopHologram.getHologram(containerBlock.getLocation(), player).updateBuyPrice();
                     player.sendMessage(lm.shopBuyPriceUpdated());
                 } else {
                     ShopHologram.getHologram(containerBlock.getLocation(), player).updateSellPrice();
                     player.sendMessage(lm.shopSellPriceUpdated());
                 }
             }
         });
     }

     private boolean changePrice(BlockState blockState, boolean isBuy, double price, Player player, Block containerBlock) {
         EzShop shop = ShopContainer.getShop(blockState.getLocation());
         // Enforce the configured maximum price (0 = unlimited). Staff bypass it.
         double maxPrice = isBuy ? Config.settings_max_buy_price : Config.settings_max_sell_price;
         if (maxPrice > 0 && price > maxPrice && !player.hasPermission("ecs.admin")) {
             player.sendMessage(Utils.colorify("&cThe maximum " + (isBuy ? "buy" : "sell") + " price is &f"
                     + Utils.formatNumber(maxPrice, Utils.FormatType.CHAT) + " " + Config.currency + "&c."));
             return false;
         }
         // Enforce buy > sell.
         if (Config.settings_buy_greater_than_sell) {
             if (
                     (isBuy && shop.getSellPrice() > price && price != 0) ||
                             (!isBuy && price > shop.getBuyPrice() && shop.getBuyPrice() != 0)
             ) {
                 player.sendMessage(lm.buyGreaterThanSellRequired());
                 return false;
             }
         }
         // Revert from disabling buy sell.
         if (Config.settings_zero_equals_disabled && isBuy && shop.getBuyPrice() == 0 && price != 0) {
             TileState state = ((TileState)containerBlock.getState());
             state.getPersistentDataContainer().set(new NamespacedKey(EzChestShop.DATA_NAMESPACE, "dbuy"), PersistentDataType.INTEGER, 0);
             state.update();
             player.sendMessage(lm.disableBuyingOffInChat());
             ShopContainer.getShopSettings(containerBlock.getLocation()).setDbuy(false);
             ShopHologram.getHologram(containerBlock.getState().getLocation(), player).updateDbuy();
         }
         if (Config.settings_zero_equals_disabled && !isBuy && shop.getSellPrice() == 0 && price != 0) {
             TileState state = ((TileState)containerBlock.getState());
             state.getPersistentDataContainer().set(new NamespacedKey(EzChestShop.DATA_NAMESPACE, "dsell"), PersistentDataType.INTEGER, 0);
             state.update();
             player.sendMessage(lm.disableSellingOffInChat());
             ShopContainer.getShopSettings(containerBlock.getLocation()).setDsell(false);
             ShopHologram.getHologram(containerBlock.getState().getLocation(), player).updateDsell();
         }
         // Disable buy/sell
         if (price == 0 && Config.settings_zero_equals_disabled) {
             if (isBuy && shop.getBuyPrice() != 0) {
                 TileState state = ((TileState)containerBlock.getState());
                 state.getPersistentDataContainer().set(new NamespacedKey(EzChestShop.DATA_NAMESPACE, "dbuy"), PersistentDataType.INTEGER, 1);
                 state.update();
                 player.sendMessage(lm.disableBuyingOffInChat());
                 ShopContainer.getShopSettings(containerBlock.getLocation()).setDbuy(true);
                 ShopHologram.getHologram(containerBlock.getState().getLocation(), player).updateBuyPrice();
             }
             if (!isBuy && shop.getSellPrice() != 0) {
                 TileState state = ((TileState)containerBlock.getState());
                 state.getPersistentDataContainer().set(new NamespacedKey(EzChestShop.DATA_NAMESPACE, "dsell"), PersistentDataType.INTEGER, 1);
                 state.update();
                 player.sendMessage(lm.disableSellingOffInChat());
                 ShopContainer.getShopSettings(containerBlock.getLocation()).setDsell(true);
                 ShopHologram.getHologram(containerBlock.getState().getLocation(), player).updateSellPrice();
             }
         }
         return true;
     }

     public static void openCustomMessageEditor(Player player, Location location) {
         player.closeInventory();
         player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 1.0f, 1.0f);

         // How many lines this player is allowed to set.
         int maxLines = Config.settings_hologram_message_line_count_default;
         if (Config.permission_hologram_message_line_count) {
             int perm = Utils.getMaxPermission(player, "ecs.shops.hologram.messages.lines.");
             maxLines = perm == -1 ? 4 : perm == 0 ? 1 : perm;
         }

         // The old fake-sign editor broke on newer versions; collect the lines from
         // chat instead, one per message. 'done' finishes early, 'cancel' aborts.
         player.sendMessage(Utils.colorify("&eType your hologram message &7(up to &f" + maxLines
                 + " &7line" + (maxLines == 1 ? "" : "s") + ", one per message)&e."));
         collectHologramLines(player, location, maxLines, new ArrayList<>());
     }

     /** Recursively collect hologram message lines from chat until full / 'done'. */
     private static void collectHologramLines(Player player, Location location, int maxLines, List<String> collected) {
         String prompt = "&7Line &f" + (collected.size() + 1) + "&7/&f" + maxLines
                 + "&7 (or &fdone&7 to finish):";
         ChatInput.request(player, prompt, input -> {
             if (input.equalsIgnoreCase("done")) {
                 saveHologramMessage(player, location, collected);
                 return;
             }
             if (!input.trim().isEmpty()) collected.add(input);
             if (collected.size() >= maxLines) {
                 saveHologramMessage(player, location, collected);
             } else {
                 collectHologramLines(player, location, maxLines, collected);
             }
         });
     }

     private static void saveHologramMessage(Player player, Location location, List<String> messages) {
         List<String> cleaned = messages.stream()
                 .filter(s -> s != null && !s.trim().isEmpty())
                 .collect(Collectors.toList());
         if (!ShopContainer.isShop(location)) {
             player.sendMessage(lm.chestShopProblem());
             return;
         }
         ShopContainer.getShopSettings(location).setCustomMessages(cleaned);
         ShopHologram.getHologram(location, player).setCustomHologramMessage(cleaned);
         player.sendMessage(Utils.colorify("&aHologram message updated (&f" + cleaned.size() + " &aline"
                 + (cleaned.size() == 1 ? "" : "s") + ")."));
     }





}
