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

Add `SkinsRestorer` to the `softdepend` list of the plugin. The module expects the plugin to bring AstraLibs `core`,
`mikro-core` and `kotlinx-coroutines-core`.

## Usage

Create one `SkinModule` when the plugin enables, so that all menus share its cache.

```kotlin
val skinModule = SkinModule(dispatchers)
```

A menu owns a `HeadSkinsComponent`, tells it which heads are visible and renders again when a skin arrives. Call
`onHeadsShown` on the main thread. `skinArrivals` emits at most once per 250 ms and also after the last arrival.

```kotlin
val headSkinsComponent = HeadSkinsComponent(skinModule.skinSource, dispatchers)

headSkinsComponent.skinArrivals
    .onEach { render() }
    .launchIn(menuScope)

headSkinsComponent.onHeadsShown(listOf(HeadOwner(uuid = uuid, name = name)))

val item = ItemStack(Material.PLAYER_HEAD)
item.editMeta(SkullMeta::class.java) { meta ->
    meta.applyHead(Bukkit.getOfflinePlayer(uuid), headSkinsComponent.skins.value[uuid])
}
```
