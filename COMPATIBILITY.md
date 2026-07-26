# EzChestShop2 — Version compatibility of the new features

Audit of the fork-specific features against the Minecraft versions this build
supports. "Supported versions" = the NMS modules compiled into the jar:

| Module | MC versions |
|--------|-------------|
| craftbukkit_1_16_R3 | 1.16.5 |
| craftbukkit_1_17_R1 | 1.17.1 |
| craftbukkit_1_18_R2 | 1.18.2 |
| craftbukkit_1_19_R3 | 1.19.4 |
| craftbukkit_1_20_R3 | 1.20.2–1.20.4 |
| craftbukkit_1_21_R7 | 1.21.6–1.21.11 |

> **Build gap (not a code issue):** the `1_21_R1..R4` modules are commented out in
> `pom.xml` (their Spigot artifacts weren't in the local `.m2`). So the current
> jar does **not** include NMS for **1.21.0–1.21.5**. On those exact versions the
> plugin falls back to the newest available NMS and most things work, but to
> officially support them, produce those BuildTools jars and re-enable the modules.

## Feature-by-feature

Legend: ✅ works everywhere · ⚠️ works with a caveat · 🅿️ Paper-only bonus (safe fallback on Spigot)

| Feature | 1.16–1.17 | 1.18–1.21 | Notes |
|---------|-----------|-----------|-------|
| Chat numeric input (price / amount) | ✅ | ✅ | Plain `AsyncPlayerChatEvent`. Same mechanism the plugin already used. |
| Custom-buy → amount picker | ✅ | ✅ | triumph-gui, version-independent. |
| Teleport cooldown + warm-up | ✅ | ✅ | Scheduler only. |
| Safe-teleport hazard checks | ✅ | ✅ | Hazard materials missing on a version (e.g. `POWDER_SNOW` <1.17) are skipped safely. |
| `teleportAsync` for cross-region TP | 🅿️ | 🅿️ | Paper only; Spigot falls back to `teleport()` (fine — Spigot has no regions). |
| PlayerWarps integration | ✅ | ✅ | Pure reflection; independent of MC version. |
| Server-shop categories + buy/sell | ✅ | ✅ | Bukkit inventory/economy APIs. |
| Delivery (item / command / both) | ✅ | ✅ | `dispatchCommand` + inventory give. |
| `/ecsadmin deliver`, `/ecsadmin logs` | ✅ | ✅ | — |
| Purchase logging (file + console) | ✅ | ✅ | Plain file IO, async. |
| Compact / DecimalFormat number format | ✅ | ✅ | Pure Java. |
| Max buy/sell price limit | ✅ | ✅ | Config + checks. |
| Operators get all permissions (`ecs.*`) | ✅ | ✅ | plugin.yml umbrella, `default: op`. |
| Lectern panel shows real owner + owner head | ✅ | ✅ | `setOwningPlayer` (1.12+); owner skin is cached so it renders on any mode. |
| **Custom head skins (base64 / URL)** | ⚠️→✅ | ✅ | See below. |
| Custom head skins (player-name spec) | ⚠️ | ⚠️ | Online-mode only, and only for accounts the server has seen. Use base64/URL otherwise — that's version- and mode-independent. |

### The one that needed extra care: custom head skins

`HeadUtil` sets a head's texture. The clean Bukkit `PlayerProfile` API
(`Bukkit.createPlayerProfile` + `SkullMeta.setOwnerProfile`) only exists on
**1.18.1+**. To also support **1.16.5 / 1.17.1**, `HeadUtil` falls back to
reflecting a `com.mojang.authlib.GameProfile` onto the skull meta. So base64/URL
head skins now work on **all** supported versions.

Player-name head specs (e.g. `head: MHF_Creeper`) are inherently limited: the
server can only supply a skin for a name it has cached (online-mode). This is a
Mojang/Bukkit limitation, not something the plugin can fix — the docs steer
owners to base64/URL for guaranteed results.

## Verdict

Everything is either fully supported on 1.16–1.21 or degrades gracefully with a
clear reason. The only items that are *intentionally* limited are Paper-only
`teleportAsync` (harmless on Spigot) and player-name head skins (a Mojang
online-mode limitation, with base64/URL as the universal alternative).
