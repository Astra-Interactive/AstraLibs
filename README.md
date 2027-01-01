[![Reposilite](https://img.shields.io/maven-metadata/v?metadataUrl=https%3A%2F%2Freposilite.astrainteractive.ru%2Freleases%2Fru%2Fastrainteractive%2Fastralibs%2Fcore%2Fmaven-metadata.xml&style=flat-square&label=reposilite)](https://reposilite.astrainteractive.ru/#/releases/ru/astrainteractive/astralibs/core)

# AstraLibs

**Stop writing the same Minecraft plugin boilerplate. Again.**

AstraLibs is a Kotlin-first toolkit that handles the repetitive parts of plugin and mod development - so you focus on what makes your plugin unique, not on wiring up commands, GUIs, and lifecycle hooks for the hundredth time.

Used in production across [EmpireProjekt.ru](https://www.EmpireProjekt.ru) plugins.

---

## Why AstraLibs?

**Commands without the noise.**
Declare full Brigadier command trees in a clean Kotlin DSL. Arguments are parsed by typed converters; errors bubble up to a single handler. No null checks, no `if`/`else` forests, no boilerplate. Just your logic. - [command docs](./docs/command.md) · [command-bukkit docs](./docs/command-bukkit.md)

**Inventory GUIs that don't leak.**
Build chest-style menus with a fluent slot builder, semantic layout mapping, and reactive pagination driven by `StateFlow`. The menu's coroutine scope is tied to its lifecycle and cancelled the moment the player closes it - zero manual cleanup. - [menu-bukkit docs](./docs/menu-bukkit.md)

**Every player reads their own language.**
Write a text once per language in Kotlin or YAML and send it with a plain `sendMessage(text)`: each receiver gets the translation for their client language, the console gets the default one. MiniMessage tags and legacy `&` codes mix in one string, and placeholders insert player input as plain text. - [localization docs](./docs/localization.md)

**One codebase, multiple platforms.**
Core abstractions - lifecycle, economy, players, events - work identically on Paper, NeoForge, and Fabric. Swap the platform module, keep your logic untouched.

**Kotlin all the way down.**
Coroutine dispatchers, `Flow`-based event streams, extension-function DSLs. No Java compatibility layers, no compromises on the API surface.

---

## Documentation

For documentation you can open specific module

- [localization](./docs/localization.md)
- [menu-bukkit](./docs/menu-bukkit.md)
- [skin-bukkit](./docs/skin-bukkit.md)
- [command](./docs/command.md)
- [command-bukit](./docs/command-bukkit.md)

---

## Modules

| Module           | Platform | Description                                                             |
|------------------|----------|-------------------------------------------------------------------------|
| `core`           | Any      | Lifecycle, EconomyFacade, players, serialization utilities              |
| `localization`   | Any      | Per-player translations, text markup parsing                            |
| `core-bukkit`    | Paper    | BukkitDispatchers, FlowEvent, VaultEconomy, PlaceholderAPI              |
| `core-neoforge`  | NeoForge | ForgeDispatchers, NeoForge event bindings, KPlayer adapter              |
| `core-fabric`    | Fabric   | FabricDispatchers, Fabric command registration                          |
| `command`        | Any      | Brigadier DSL core, typed argument converters, exception-driven parsing |
| `command-bukkit` | Paper    | Paper command registration, Bukkit argument converters                  |
| `menu-bukkit`    | Paper    | Inventory GUI framework with layouts and pagination                     |
| `skin-bukkit`    | Paper    | Player head skins from the installed skin plugin                        |

---

## Installation

```kotlin
repositories {
    mavenCentral()
    maven("https://reposilite.astrainteractive.ru/releases")
}

dependencies {
    implementation("ru.astrainteractive.astralibs:core:<version>")
    implementation("ru.astrainteractive.astralibs:core-bukkit:<version>")
    implementation("ru.astrainteractive.astralibs:command:<version>")
    implementation("ru.astrainteractive.astralibs:command-bukkit:<version>")
    implementation("ru.astrainteractive.astralibs:menu-bukkit:<version>")
    implementation("ru.astrainteractive.astralibs:skin-bukkit:<version>")
}
```

### Version catalog

```toml
[versions]
astralibs = "<latest-version>"

[libraries]
astralibs-core = { module = "ru.astrainteractive.astralibs:core", version.ref = "astralibs" }
astralibs-localization = { module = "ru.astrainteractive.astralibs:localization", version.ref = "astralibs" }
astralibs-core-bukkit = { module = "ru.astrainteractive.astralibs:core-bukkit", version.ref = "astralibs" }
astralibs-core-neoforge = { module = "ru.astrainteractive.astralibs:core-neoforge", version.ref = "astralibs" }
astralibs-core-fabric = { module = "ru.astrainteractive.astralibs:core-fabric", version.ref = "astralibs" }
astralibs-command = { module = "ru.astrainteractive.astralibs:command", version.ref = "astralibs" }
astralibs-command-bukkit = { module = "ru.astrainteractive.astralibs:command-bukkit", version.ref = "astralibs" }
astralibs-menu-bukkit = { module = "ru.astrainteractive.astralibs:menu-bukkit", version.ref = "astralibs" }
astralibs-skin-bukkit = { module = "ru.astrainteractive.astralibs:skin-bukkit", version.ref = "astralibs" }
```

---

## Example project

- [AstraTemplate](https://github.com/Astra-Interactive/AstraTemplate) - a multi-platform (Velocity / Fabric / Bukkit) plugin template built entirely on AstraLibs. Good starting point for any new plugin.
- [AstraMarket](https://github.com/Astra-Interactive/AstraAuctions)
- [MessageBridge](https://github.com/Astra-Interactive/TelegramBridge)
- [AstraRating](https://github.com/Astra-Interactive/AstraRating)
- [SoulKeeper](https://github.com/Astra-Interactive/SoulKeeper)
- [AspeKt](https://github.com/Astra-Interactive/AspeKt)

---

> Free to use in any project except pay-to-win servers.

---

## 💜 Support Us

If our projects help you, consider supporting their development.

<table>
<tr>
<td align="center" width="130">
<img src="https://cdn.simpleicons.org/bitcoin/F7931A" width="25" alt="BTC"/><br/>
<sub><b>Bitcoin</b></sub>
</td>
<td>

```text
bc1q9a8dr55jgfae0mhevw3vvczegjv0khfp0ngrnv
```

</td>
</tr>
<tr>
<td align="center" width="130">
<img src="https://cdn.simpleicons.org/ethereum/627EEA" width="25" alt="ETH"/><br/>
<sub><b>Ethereum</b></sub>
</td>
<td>

```text
0x0BaAeEA44Ce08c8DC139224ff57563695B30d423
```

</td>
</tr>
<tr>
<td align="center" width="130">
<img src="https://cdn.simpleicons.org/boosty/F15F2C" width="25" alt="Boosty"/><br/>
<sub><b>Boosty</b></sub>
</td>
<td align="center">
<a href="https://boosty.to/empireprojekt/donate">
<img width="70%" src="https://img.shields.io/badge/Donate-Boosty-F15F2C?style=for-the-badge&logo=boosty&logoColor=white" alt="Donate on Boosty"/>
</a>
</td>
</tr>
</table>

---