# Module skin-bukkit

Player head skins loaded from installed skin plugins or Mojang and cached on disk in a shared server directory.
SkinsRestorer stays optional.

## Installation

```kotlin
dependencies {
    implementation("ru.astrainteractive.astralibs:skin-bukkit:<version>")
}
```

Add `SkinsRestorer` to the `softdepend` list of the plugin. The module expects the plugin to bring `mikro-core`,
`kotlinx-coroutines-core`, and `kotlinx-serialization-json`.

## Usage

Create a `SkinSource` from the plugin and wrap it with the shared on-disk cache:

```kotlin
val skinSource: SkinSource = plugin.createSkinSource()
val cachedSkinSource: CachedSkinSource = skinSource.toCached(
    pluginsDirectory = plugin.server.pluginsFolder
)

val skin: PlayerSkin = cachedSkinSource.loadSkin(owner).getOrNull() ?: return
```

`createSkinSource()` checks whether `SkinsRestorer` is enabled and builds a composite source (`SkinsRestorer` when
enabled, followed by online player profiles and Mojang for version 4 UUIDs).

`toCached(pluginsDirectory, cacheTtl, maxConcurrentLoads)` returns the receiver as-is if it is already a
`CachedSkinSource`, otherwise stores skins as `.json` files under `<pluginsDirectory>/AstraLibs/skin-cache` so all
plugins on the server share the same cache without keeping skins in RAM. Disk writes use atomic temp-file renames, and
upstream loads are bounded with a coroutine `Semaphore`.

Apply a loaded skin to a player head:

```kotlin
val item = ItemStack(Material.PLAYER_HEAD)
item.editMeta(SkullMeta::class.java) { meta ->
    meta.applySkin(owner.uuid, skin)
}
```
