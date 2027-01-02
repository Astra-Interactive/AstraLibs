# Module skin-bukkit

Player heads with the skins of their players. A skin comes from online player profiles, a shared disk cache,
SkinsRestorer when the server has it, and Mojang. SkinsRestorer stays optional.

## Installation

```kotlin
dependencies {
    implementation("ru.astrainteractive.astralibs:skin-bukkit:<version>")
}
```

Add `SkinsRestorer` to the `softdepend` list of the plugin. The module expects the plugin to bring `mikro-core`,
`kotlinx-coroutines-core`, `core`, and `menu-bukkit` (when using `MenuSkinBinder`).

## SkinRepository (Recommended)

Keep one `SkinRepository` for the whole plugin so menus share memory cache, priority queues, single-flight lookups,
and live event sync (`PlayerJoinEvent` and SkinsRestorer `SkinApplyEvent`).

```kotlin
val skinRepositoryFactory: SkinRepository.Factory = BukkitSkinRepositoryFactory(
    plugin = plugin,
    ioDispatcher = dispatchers.IO
)
val skinRepository: SkinRepository = skinRepositoryFactory.create(SkinRepositoryConfig())
```

Wire `skinRepository.lifecycle` into plugin startup and shutdown:

```kotlin
override fun onEnable() {
    skinRepository.lifecycle.onEnable()
}

override fun onDisable() {
    skinRepository.lifecycle.onDisable()
}
```

### Shared Multi-Plugin Disk Cache

`BukkitSkinRepositoryFactory` stores skins as per-UUID `.skin` files in `plugins/AstraLibs/skin-cache` via
`resolveSharedSkinCacheDirectory(plugin)` and `FileSkinDiskStore`. Multiple Astra-Interactive plugins on the same server
share this cache safely via atomic temp-file renames without `FileChannel.lock()`.

Defaults in `SkinRepositoryConfig`:
- `maxMemoryEntries = 1000` (bounded in-memory cache with 10% batch eviction and weak skin interning)
- `maxDiskEntries = 5000` (pruned asynchronously on `lifecycle.onEnable()`)
- `diskWriteThrottle = 5.minutes` (throttles redundant disk rewrites of unchanged skins)

Disk entries are read on demand per UUID (O(1) file read) during menu requests and `warmUp` rather than loading every
file into memory at startup.

### Lookup Tiers & Stale-While-Revalidate

1. **L0 (Online profile)**: `BukkitOnlineSkinReader` reads textures directly from online players.
2. **L1 (Memory cache)**: Bounded in-memory cache (`maxMemoryEntries = 1000`, `freshTtl = 15.minutes`,
   `missTtl = 60.seconds`, `errorTtl = 15.seconds`). Stale skins stay visible while background revalidation runs and are
   preserved on miss or error.
3. **L2 (Shared disk cache)**: O(1) per-UUID `.skin` file lookup on storage workers (`storageConcurrency = 3`).
4. **Phase 1 (Fast DB-only)**: `SkinsRestorerStoredSkinSource` reads stored SkinsRestorer database entries with zero
   Mojang HTTP requests.
5. **Phase 2 (Network)**: `SkinsRestorerPlayerSkinSource` and `MinecraftMojangSkinSource` run on dedicated network
   workers (`networkConcurrency = 1`) with priority given to the newest open menu page.

### Background Warm-Up

Preload frequently viewed owners (for example leaderboard or catalog entries) from L2 disk / storage / network at lower
priority than open menus:

```kotlin
skinRepository.warmUp(owners)
```

### Menu Integration (`DefaultMenuSkinBinderFactory`)

`DefaultMenuSkinBinder` renders cached skins immediately and patches only changed `PLAYER_HEAD` slots in place as
background lookups finish, without re-rendering the entire inventory:

```kotlin
val menuSkinBinderFactory: MenuSkinBinder.Factory = DefaultMenuSkinBinderFactory(
    skinRepository = skinRepository
)

class MyMenu(
    menuSkinBinderFactory: MenuSkinBinder.Factory
) : Menu() {
    private val skinBinder: MenuSkinBinder = menuSkinBinderFactory.create()

    override fun onInventoryOpenEvent(e: InventoryOpenEvent) {
        skinBinder.attach(this)
        render()
    }

    override fun render() {
        clear()
        val headSlots = mutableMapOf<Int, SkinOwner>()
        // For each head item:
        val item = ItemStack(Material.PLAYER_HEAD)
        val cachedSkin = skinBinder.findCached(owner.uuid)
        if (cachedSkin != null) {
            item.editMeta(SkullMeta::class.java) { meta -> meta.applySkin(owner.uuid, cachedSkin) }
        }
        inventory.setItem(slotIndex, item)
        headSlots[slotIndex] = owner

        skinBinder.updateSlots(this, headSlots)
    }
}
```

When the menu closes (`menuScope` is cancelled), `DefaultMenuSkinBinder` cancels its pending repository request
automatically. Call `skinBinder.clear()` when clearing or switching to a view with no player heads.

## Simple `SkinSource` API

For one-off lookups outside menus, the lower-level `SkinSource` API (`AutoSkinSource`, `toCached`, `associateBySkin`,
`skinsFlow`, `SkullMeta.applySkin`) remains available:

```kotlin
val skinSource: SkinSource = AutoSkinSource().toCached(dispatchers.IO.limitedParallelism(4))
val skins: Map<SkinOwner, PlayerSkin> = skinSource.associateBySkin(owners)
val skinsStream: Flow<Map<SkinOwner, PlayerSkin>> = skinSource.skinsFlow(owners)
```
