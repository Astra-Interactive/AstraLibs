package ru.astrainteractive.astralibs.testing.player

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import ru.astrainteractive.astralibs.server.annotation.InternalPlatformApi
import ru.astrainteractive.astralibs.server.location.KLocation
import ru.astrainteractive.astralibs.server.player.OnlineKPlayer
import ru.astrainteractive.astralibs.testing.permission.FakeKPermissible
import java.net.InetSocketAddress
import java.util.Locale
import java.util.UUID

/**
 * In-memory [OnlineKPlayer] that records sent messages, dispatched commands, and teleports.
 *
 * Inherits [FakeKPermissible] so permissions and numeric permission sizes can be mutated during a test.
 */
@OptIn(InternalPlatformApi::class)
public class FakeOnlineKPlayer(
    override val uuid: UUID = UUID.randomUUID(),
    override val name: String = "Player",
    override val locale: Locale = Locale.ROOT,
    override val address: InetSocketAddress = InetSocketAddress.createUnresolved("127.0.0.1", 25565),
    initialLocation: KLocation = KLocation(x = 0.0, y = 64.0, z = 0.0, worldName = "world"),
    private val playedBefore: Boolean = true,
    grantedPermissions: Set<String> = emptySet(),
    permissionSizes: Map<String, Int> = emptyMap()
) : FakeKPermissible(
    grantedPermissions = grantedPermissions,
    permissionSizes = permissionSizes
),
    OnlineKPlayer {
    private val _sentComponents: MutableList<Component> = mutableListOf()

    /** All [Component] messages delivered to this player in order. */
    public val sentComponents: List<Component>
        get() = _sentComponents.toList()

    /** All delivered messages rendered as plain text in order. */
    public val sentPlainMessages: List<String>
        get() = _sentComponents.map { component ->
            PlainTextComponentSerializer.plainText().serialize(component)
        }

    private val _dispatchedCommands: MutableList<String> = mutableListOf()

    /** All commands dispatched by this player in order. */
    public val dispatchedCommands: List<String>
        get() = _dispatchedCommands.toList()

    private val _teleportedTo: MutableList<KLocation> = mutableListOf()

    /** All locations this player has been teleported to in order. */
    public val teleportedTo: List<KLocation>
        get() = _teleportedTo.toList()

    private var currentLocation: KLocation = initialLocation

    override fun hasPlayedBefore(): Boolean = playedBefore

    override fun getLocation(): KLocation = currentLocation

    override fun teleport(kLocation: KLocation) {
        _teleportedTo.add(kLocation)
        currentLocation = kLocation
    }

    override fun sendMessage(component: Component) {
        _sentComponents.add(component)
    }

    override fun dispatchCommand(command: String) {
        _dispatchedCommands.add(command)
    }
}
