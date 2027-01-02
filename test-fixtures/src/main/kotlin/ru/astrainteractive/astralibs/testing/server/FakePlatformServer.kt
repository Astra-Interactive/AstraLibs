package ru.astrainteractive.astralibs.testing.server

import ru.astrainteractive.astralibs.server.bridge.PlatformServer
import ru.astrainteractive.astralibs.server.player.KPlayer
import ru.astrainteractive.astralibs.server.player.OnlineKPlayer
import java.util.UUID

/**
 * In-memory [PlatformServer] backed by mutable online and offline player lists.
 *
 * Name lookups are case-insensitive, and [findOfflinePlayer] falls back to searching online players
 * when no match exists in the offline list.
 */
public class FakePlatformServer(
    onlinePlayers: List<OnlineKPlayer> = emptyList(),
    offlinePlayers: List<KPlayer> = emptyList()
) : PlatformServer {
    private val onlinePlayers: MutableList<OnlineKPlayer> = onlinePlayers.toMutableList()
    private val offlinePlayers: MutableList<KPlayer> = offlinePlayers.toMutableList()

    /** Adds [player] to the online player list. */
    public fun addOnlinePlayer(player: OnlineKPlayer) {
        onlinePlayers.add(player)
    }

    /** Removes [player] from the online player list. */
    public fun removeOnlinePlayer(player: OnlineKPlayer) {
        onlinePlayers.remove(player)
    }

    /** Adds [player] to the offline player list. */
    public fun addOfflinePlayer(player: KPlayer) {
        offlinePlayers.add(player)
    }

    override fun getOnlinePlayers(): List<OnlineKPlayer> {
        return onlinePlayers.toList()
    }

    override fun findOnlinePlayer(uuid: UUID): OnlineKPlayer? {
        return onlinePlayers.firstOrNull { player -> player.uuid == uuid }
    }

    override fun findOfflinePlayer(uuid: UUID): KPlayer? {
        return offlinePlayers.firstOrNull { player -> player.uuid == uuid }
            ?: findOnlinePlayer(uuid)
    }

    override fun findOnlinePlayer(name: String): OnlineKPlayer? {
        return onlinePlayers.firstOrNull { player -> player.name.equals(name, ignoreCase = true) }
    }

    override fun findOfflinePlayer(name: String): KPlayer? {
        return offlinePlayers.firstOrNull { player -> player.name?.equals(name, ignoreCase = true) == true }
            ?: findOnlinePlayer(name)
    }
}
