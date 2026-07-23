# EzChestShop2

**EzChestShop2** is a feature-extended fork of the popular
[EzChestShop](https://www.spigotmc.org/resources/90411/) chest-shop plugin,
maintained by **Calix**. It keeps everything that made the original great and
adds a set of features aimed at **large, ranked servers**: a global shop
browser, a lectern shop-finder with decorative display models, purchase tax,
out-of-stock notifications, inactive-shop expiry, and a full permission system.

> Built on top of the open-source EzChestShop by ItzAmirreza, ElitoGame and
> contributors. All upstream credit belongs to them — see [Credits](#credits).

---

## ✨ What this fork adds

- **Universal version support** — one JAR that runs from **1.16 up to the latest
  Minecraft release** (NMS version detection hardened for modern, unversioned
  CraftBukkit packages).
- **`/shop` global browser** — a configurable GUI of categories → items →
  listings. Every chest shop selling an item shows up (with its own price and
  live stock), sorted so buyers compare offers at a glance.
  - **Remote buy** straight from the GUI, with a configurable convenience fee
    (percentage or flat).
  - **Teleport** to a shop's location (permission-gated, safe-spot spawn).
- **Lectern shop-finder** — put a **signed book** (title = a shop owner's name)
  on a lectern; right-click opens a catalog of that owner's shops within a
  configurable **cube or sphere** range. Buy and sell right from the GUI.
- **Lectern admin panel** (owner shift-right-clicks) — refill all in-range shops
  from your inventory, manage **co-admins** (they can restock; profit still goes
  to the owner), pick a **lectern glow** colour, and choose a **decorative
  display model**.
- **Display models (block-display)** — paste any [block-display.com](https://block-display.com)
  `/summon` command into `shop-system/lectern-models.yml`. Models:
  - render **on demand** (spawn only when a player is within range, despawn when
    everyone leaves — no idle entities, no console spam, clear-lag safe),
  - auto-**center and rotate** to the lectern's facing (90° rotate button),
  - support a global and per-model **`scale`** multiplier.
- **Purchase tax** — a configurable percentage added on buy (and optionally
  sell); displayed prices in holograms and GUIs include it.
- **Out-of-stock notifications** — the owner is told when a shop runs empty
  (in-game and on next join).
- **Inactive-shop expiry** — shops of players offline past a per-rank number of
  days convert back into plain chests (contents kept) to cut server load.
- **Full permission system** — see [Permissions](#permissions).

---

## 🔧 Building

Requires **JDK 21** and Maven. NMS modules are built with Spigot BuildTools
artifacts in your local `~/.m2`.

```bash
mvn clean package
```

The shaded, universal plugin JAR is produced at:

```
target/EzChestShop2-<version>.jar
```

---

## 🔐 Permissions

| Node | Description | Default |
|------|-------------|---------|
| `ecs.admin` | Full admin access (all `ecs.admin.*`) | op |
| `ecs.admin.create` / `.remove` / `.reload` / `.transfer` / `.clear` / `.view` | Individual admin actions | op |
| `ecs.checkprofits` | `/checkprofits` | true |
| `ecs.shop.use` | Open the `/shop` browser | true |
| `ecs.shop.teleport` | Teleport to a shop from browser / lectern | true |
| `ecs.shop.remotebuy` | Buy remotely without walking to the shop | true |
| `ecs.lectern.panel` | Open the admin panel on your own lectern | true |
| `ecs.lectern.admin` | Open the admin panel on **any** lectern (staff) | op |
| `ecs.lectern.refill` | "Refill all shops" button | true |
| `ecs.lectern.admins` | Manage co-admins | true |
| `ecs.lectern.glow` | Choose a lectern glow colour (rank perk) | **false** |
| `ecs.lectern.models` | Choose / rotate a display model (rank perk) | **false** |
| `ecs.shops.limit.<n>` | Max shops a player may own | — |

`ecs.lectern.glow` and `ecs.lectern.models` default to **false** so they can be
handed out per rank (e.g. VIP+).

---

## 🗂️ Configuration

- `config.yml` — main settings (tax, lectern finder, shop expiry, model render
  distance, …).
- `shop-system/` — the `/shop` browser: `shop.yml` (main menu), `categorys.yml`
  (categories), one file per category (e.g. `building.yml`), and
  `lectern-models.yml` (display models + `scale`).

---

## Credits

- **EzChestShop2 fork:** Calix
- **Original EzChestShop:** ItzAmirreza, ElitoGame and the EzChestShop
  contributors — <https://www.spigotmc.org/resources/90411/>

Licensed under the same terms as the upstream project — see [LICENSE](LICENSE).
