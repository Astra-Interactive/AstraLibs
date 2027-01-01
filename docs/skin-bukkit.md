# Module skin-bukkit

Player heads with the skin a server's skin plugin has for the player. SkinsRestorer is supported and stays optional:
without it every head keeps the skin the server knows. The head itself never makes the server ask Mojang; the
SkinsRestorer lookup may ask it, by the settings of SkinsRestorer.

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
plugin on every lookup, so it can be created at any time. A lookup of a skin plugin blocks its thread, so pass a
dispatcher that limits how many run at once. `toCached` keeps each answer, a failed one too, for five minutes.

```kotlin
val skinSource: SkinSource = AutoSkinSource(dispatchers.IO.limitedParallelism(8)).toCached()
```

Ask for a skin outside the main thread and put it on the head:

```kotlin
val skin: PlayerSkin? = skinSource.loadSkin(SkinOwner(uuid = player.uniqueId, name = playerName)).getOrNull()

val item = ItemStack(Material.PLAYER_HEAD)
item.editMeta(SkullMeta::class.java) { meta ->
    meta.applyHead(player, skin)
}
```
