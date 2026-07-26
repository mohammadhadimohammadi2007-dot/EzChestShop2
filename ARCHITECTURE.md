# EzChestShop2 — Architecture

A map of how this fork is put together, for anyone reading the code. For
**config** questions (which file controls what), see
[`core/src/main/resources/CONFIG-GUIDE.txt`](core/src/main/resources/CONFIG-GUIDE.txt)
instead — that one ships to server owners.

---

## 1. Maven modules

This is a multi-module Maven project. The version-independent code lives in
`core`; each Minecraft NMS revision gets its own thin module that implements the
version-specific bits behind an interface.

```
EzChestShop-parent (pom.xml)
├── core                     ← all real logic, version-independent
├── craftbukkit_1_16_R3      ← NMS glue for 1.16
├── craftbukkit_1_17_R1      ← NMS glue for 1.17
├── craftbukkit_1_18_R2      …
├── craftbukkit_1_19_R3
├── craftbukkit_1_20_R3
├── craftbukkit_1_21_R7      ← NMS glue for current 1.21.x
└── dist                     ← shades everything into the final jar
```

* **`core`** never imports NMS. Anything version-specific goes through the
  abstract `utils/VersionUtils` class; each `craftbukkit_*` module provides a
  `v1_xx_Rx` subclass plus helpers (`MenuOpener_v1_xx`, `ChannelHandler_v1_xx`).
  `Utils.versionUtils` is picked at runtime by detecting the server version
  (Folia always uses the newest supported revision).
* **`dist`** runs the shade plugin and produces `target/EzChestShop2-<ver>.jar`.

Some 1.21 sub-revisions (R1–R4) are commented out in the parent `pom.xml`
because their Spigot artifacts aren't in the local `.m2`; R7 covers current
Paper 1.21.x.

### Build

```bash
export JAVA_HOME=/path/to/jdk-21
mvn clean package -s maven-settings.xml
```

Output: `target/EzChestShop2-2.0.1.jar`. Needs Spigot remapped-mojang jars in
the local `.m2` (produced by BuildTools) for each NMS module. If the
specialsource remap step fails with a transient "plexus IOUtil missing", just
re-run.

---

## 2. `core` package layout

```
me.deadlight.ezchestshop
├── EzChestShop.java         Plugin entry point (onEnable/onLoad, wiring).
│
├── commands/                /ecs, /ecsadmin, /checkprofits, /shop handlers.
├── data/                    Config + persistence + the shop registry.
│   ├── Config.java              Loads config.yml into static fields.
│   ├── ShopSystemConfig.java    Loads shop-system/ (the /shop browser).
│   ├── ShopContainer.java       THE shop registry + buy/sell core (see §3).
│   ├── gui/                     Reads guis.yml into ContainerGui models.
│   ├── sqlite/ , mysql/         Storage backends.
│   └── …                        LanguageManager, ShopExpiry, LecternModels…
│
├── guis/                    Every inventory GUI (triumph-gui based).
│   ├── NonOwnerShopGUI          The window you get clicking someone's shop.
│   ├── OwnerShopGUI / SettingsGUI / AdminShopGUI / ServerShopGUI
│   ├── ShopBrowserGUI / ShopCategoryGUI / ShopListingActionGUI   (/shop)
│   ├── LecternShopFinderGUI     Lectern "catalog of an owner's shops".
│   ├── TransactionAmountGUI     Shared +/- amount picker (buy or sell).
│   └── GuiHelper                Palette, small-caps, the dupe-safe lock.
│
├── listeners/               Bukkit event handlers (block break/place, chat,
│                            transactions, lectern clicks, join/leave, …).
├── events/                  Custom events (PlayerTransactEvent).
├── integrations/            Soft hooks into other plugins (AdvancedRegion
│                            Market, PlayerWarpsHook — see §5).
├── tasks/                   Scheduled jobs (LoadedChunksTask).
├── enums/                   Small shared enums (LogType, …).
└── utils/                   Everything else: holograms, Utils, TaxManager,
    ├── objects/             SafeTeleport, TeleportGuard, ShopTransactions,
    ├── holograms/           SignMenuFactory, VersionUtils, …
    └── worldguard/
```

`tr.zeltuv.ezql` is a bundled tiny SQL helper library, kept as-is.

---

## 3. The one rule that matters: buying/selling

**All money/item movement goes through `data/ShopContainer`** —
`buyItem`, `sellItem`, `buyServerItem`, `sellServerItem`. These run on the main
thread and re-read the live container inventory before moving anything, which is
what keeps the plugin dupe-safe. Every alternative entry point funnels back here:

* the chest GUI (`NonOwnerShopGUI`) calls them directly;
* the `/shop` browser and the lectern finder go through
  `utils/ShopTransactions`, which re-reads the shop's PDC and then calls
  `ShopContainer`.

Shop identity/settings are stored in the block's **PersistentDataContainer**.
All keys use the fixed namespace `EzChestShop.DATA_NAMESPACE = "ezchestshop"`
(NOT the plugin name) so the plugin can be renamed without breaking existing
shops.

### GUI dupe-safety

triumph-gui's `new Gui(rows, title)` cancels **nothing** by default. Every GUI
must call `GuiHelper.lockInteractions(gui)` (cancels default/player-inventory/
outside/drag clicks) so the cursor can never carry an item. Buttons then do
their own thing after also cancelling.

---

## 4. Config files → loaders

| File | Loaded by | Into |
|------|-----------|------|
| `config.yml` | `data/Config#loadConfig` | static fields on `Config` |
| `guis.yml` | `data/gui/GuiData` | `ContainerGui` models |
| `shopCommands.yml` | `data/ShopCommandManager` | command runners |
| `shop-system/shop.yml` | `data/ShopSystemConfig#load` | static fields |
| `shop-system/categorys.yml` | `data/ShopSystemConfig#load` | `Category` list |
| `translations/Locale_*.yml` | `data/LanguageManager` | messages |

Categories now carry their **items inline** in `categorys.yml`; the loader still
falls back to the old per-category `items-file:` layout for older installs.

Note: Bukkit's `YamlConfiguration.save()` strips comments, so the auto-upgrade
path in `Config.checkForConfigYMLupdate` will wipe header comments on servers
that trigger an upgrade — the comments are there for fresh installs. The
never-rewritten `CONFIG-GUIDE.txt` is the durable documentation.

---

## 5. Fork-specific features

Added on top of upstream EzChestShop, all in `core`:

* **Tax** (`utils/TaxManager`, `economy.tax.*`) — customer bears tax, owner gets
  the base price; prices shown with tax in holograms + customer GUIs.
* **Empty-shop owner notification** (`notification.notify-owner-when-empty`).
* **Lectern shop-finder** — a lectern holding a written book titled with an
  owner's name opens a paginated catalog of that owner's in-range shops.
* **`/shop` global browser** (`shop-system/`) — main menu → categories →
  per-shop listings, buy remotely (with a fee) or teleport to the shop.
* **Teleport guard** (`utils/TeleportGuard`) — stand-still warm-up + cooldown on
  the /shop teleport button; `SafeTeleport` rejects unsafe destinations
  (inside blocks, liquids, lava/fire/cactus/… hazards).
* **PlayerWarps integration** (`integrations/PlayerWarpsHook`) — **pure
  reflection** (PlayerWarps publishes no maven artifact, so never add a compile
  dependency). Links a shop to a nearby warp of the same owner, can teleport to
  the warp, credits visits, and shows a warp badge in the browser.
