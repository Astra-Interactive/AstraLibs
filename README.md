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
- [command](./docs/command.md)
- [command-bukit](./docs/command-bukkit.md)

---

## Modules

| Module           | Platform | Description                                                             |
|------------------|----------|-------------------------------------------------------------------------|
| `core`           | Any      | Lifecycle, EconomyFacade, players, serialization utilities              |
| `localization`   | Any      | Per-player translations, text markup parsing                            |
| `core-bukkit`    | Paper    | BukkitDispatchers, FlowEvent, VaultEconomy, PlaceholderAPI              |
| `core-minecraft` | Modded   | Players, teleport, text and commands over Mojang's own server classes   |
| `core-neoforge`  | NeoForge | NeoForge event bindings, command registration, server lifecycle         |
| `core-forge`     | Forge    | Forge event bindings, command registration, server lifecycle            |
| `core-fabric`    | Fabric   | Fabric event bindings, command registration, server lifecycle           |
| `command`        | Any      | Brigadier DSL core, typed argument converters, exception-driven parsing |
| `command-bukkit` | Paper    | Paper command registration, Bukkit argument converters                  |
| `menu-bukkit`    | Paper    | Inventory GUI framework with layouts and pagination                     |

### Modded servers

`core-minecraft`, `core-neoforge`, `core-forge` and `core-fabric` are built for Minecraft 1.21.1. The same sources are also published for every version in [minecraft-versions.json](./gradle/minecraft-versions.json), from 1.21 to 26.2:

| Artifact                  | Example                 |
|---------------------------|-------------------------|
| `core-mc-<minecraft>`       | `core-mc-26.2`          |
| `core-neoforge-<minecraft>` | `core-neoforge-1.21.11` |
| `core-forge-<minecraft>`    | `core-forge-1.21.4`     |
| `core-fabric-<minecraft>`   | `core-fabric-1.21.8`    |

```kotlin
implementation("ru.astrainteractive.astralibs:core-neoforge-1.21.11:<version>")
```

- Take one artifact per server version. The packages are the same in all of them, so `core-mc-26.2` next to `core-minecraft` or `core-mc-1.21.4` puts two copies of one class on the classpath.
- `core-neoforge-<minecraft>`, `core-forge-<minecraft>` and `core-fabric-<minecraft>` bring `core-mc-<minecraft>` with them.
- An artifact is compiled for the Java its Minecraft version requires: 21 up to 1.21.11, 25 from 26.1 on. `core`, `localization` and `command` are compiled for Java 21.
- Forge has no build for 1.21.2, so there is no `core-forge-1.21.2`.
- From Forge 1.21.6 on, `flowEvent` takes a `Byte` priority and cannot cancel an event: a listener that cancels is registered on the event's own bus.

On Fabric:

- Add Fabric API to the mod yourself, `core-fabric` does not bring it.
- Create `FabricCommandRegistrarContext` in `onInitialize`: created after the server has started, it has missed the command events and registers nothing until the next `/reload`.
- Up to Minecraft 1.21.11 a Fabric server runs on intermediary names, and the AstraLibs artifacts are published in Mojang's names. Compile the mod with `loom.officialMojangMappings()`, add AstraLibs with `implementation`, shade it into the mod and pass the shaded jar to `remapJar`. `include` packs AstraLibs without renaming, and such a mod fails on the server. From 26.1 on there is nothing to rename.
- `flowEvent` takes the event and a listener that sends into the flow. Fabric cannot remove a listener, so it stays in the event after the flow is cancelled: collect the flow once and share it.
- `flowEvent` only observes. A listener that decides the outcome of an event is registered on the event itself.

```kotlin
flowEvent(ServerLifecycleEvents.SERVER_STARTED) {
    ServerLifecycleEvents.ServerStarted { server -> trySend(server) }
}
```

To add a version, add its row to `gradle/minecraft-versions.json` in release order; `java` is `java_version` of `version.json` in the server jar. The build needs a JDK of every version named there, now 21 and 25. `main` holds the code of 1.21.1. Where a version needs other code, `<module>/src/<version>/kotlin` holds a file with the same path, which replaces the one in `main` from that version on, until a newer directory replaces it again. A function the old versions cannot have is `error("Not implemented")` in `main`.

The IDE works with 1.21.1. `-Pminecraft.version=26.2` switches the modules themselves to another version for detekt and the tests (`core-forge` does not compile on 1.21.2). It is neither for publishing, the version artifacts are published without it, nor for the IDE, which reports the replaced files as duplicates.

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