# Module skin-bukkit

Player heads with the skins of their players. A skin comes from SkinsRestorer when the server has it, else from the
server itself and Mojang. SkinsRestorer stays optional.

## Installation

```kotlin
dependencies {
    implementation("ru.astrainteractive.astralibs:skin-bukkit:<version>")
}
```

Add `SkinsRestorer` to the `softdepend` list of the plugin. The module expects the plugin to bring `mikro-core` and
`kotlinx-coroutines-core`.

## Sources

`AutoSkinSource` asks in this order and takes the first skin found:

1. SkinsRestorer, when it is enabled. The lookup may ask Mojang, by the settings of SkinsRestorer.
2. Minecraft itself, which needs no plugin. An online player whose profile has a skin gives that one. Otherwise Mojang
   is asked for a version 4 UUID, the kind a Mojang account has, on an offline-mode server too. Any other UUID has no
   skin and is not sent to Mojang.

A failed lookup is logged and the next source is asked. The same type of error is logged at most once per
`errorLogInterval`, five minutes by default.

## Usage

Keep one source for the whole plugin, so that all menus share its cache. `AutoSkinSource` looks for an enabled skin
plugin on every lookup, so it can be created at any time. A lookup blocks its thread: `toCached` runs it on the given
dispatcher, which also limits how many run at once. SkinsRestorer 15.12.7 sends ten names to Mojang at a time and records
the rest as having no account, so keep the limit low when several plugins show heads.

`toCached` keeps a found skin for `timeToLive`, five minutes by default. A missing skin and a failure are kept for
`missTimeToLive`, 30 seconds by default, since Mojang reports an outage as a missing skin. A lookup that has started is
stored even when its caller is cancelled.

```kotlin
val skinSource: SkinSource = AutoSkinSource().toCached(dispatchers.IO.limitedParallelism(4))
```

Ask for the skins of a whole menu page outside the main thread. `associateBySkin` runs at most `maxConcurrentLookups`
lookups at once, 4 by default, and leaves out owners with no skin or a failed lookup:

```kotlin
val skins: Map<SkinOwner, PlayerSkin> = skinSource.associateBySkin(owners)
```

`skinsFlow` shows skins as they load: it emits a new map, with every skin found so far, each time a lookup finishes:

```kotlin
val skins: Flow<Map<SkinOwner, PlayerSkin>> = skinSource.skinsFlow(owners)
```

Put a found skin on the head. A head without one stays plain:

```kotlin
val item = ItemStack(Material.PLAYER_HEAD)
val skin = skins[owner]
if (skin != null) {
    item.editMeta(SkullMeta::class.java) { meta -> meta.applySkin(owner.uuid, skin) }
}
```
