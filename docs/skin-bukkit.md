# Module skin-bukkit

Player heads with the skin a server's skin plugin has for the player. SkinsRestorer is supported and stays optional:
without it every head keeps the skin the server knows. A head of a player without a Mojang account never makes the
server ask Mojang.

## Installation

```kotlin
dependencies {
    implementation("ru.astrainteractive.astralibs:skin-bukkit:<version>")
}
```

Add `SkinsRestorer` to the `softdepend` list of the plugin. The module expects the plugin to bring `mikro-core` and
`kotlinx-coroutines-core`.

## Usage

Keep one source for the whole plugin, so that all menus share its cache. `AutoSkinSource` looks for an enabled skin
plugin on every lookup, so it can be created at any time. `toCached` keeps each answer, a failed one too, for five
minutes.

```kotlin
val skinSource: SkinSource = AutoSkinSource(dispatchers.IO).toCached()
```

`loadSkins` turns the owners of the visible heads into the skins loaded so far. A new list cancels the lookups of the
previous one.

```kotlin
val skins: StateFlow<Map<UUID, PlayerSkin>> = skinSource
    .loadSkins(visibleOwners)
    .flowOn(dispatchers.IO)
    .stateIn(menuScope, SharingStarted.Eagerly, emptyMap())

val item = ItemStack(Material.PLAYER_HEAD)
item.editMeta(SkullMeta::class.java) { meta ->
    meta.applyHead(Bukkit.getOfflinePlayer(uuid), skins.value[uuid])
}
```
