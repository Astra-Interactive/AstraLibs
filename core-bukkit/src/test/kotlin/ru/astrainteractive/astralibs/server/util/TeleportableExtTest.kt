@file:Suppress("FunctionNaming")

package ru.astrainteractive.astralibs.server.util

import be.seeseemelk.mockbukkit.MockBukkit
import be.seeseemelk.mockbukkit.ServerMock
import org.bukkit.Location
import ru.astrainteractive.astralibs.server.location.KLocation
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class TeleportableExtTest {
    private lateinit var server: ServerMock

    @BeforeTest
    fun setup() {
        server = MockBukkit.mock()
    }

    @AfterTest
    fun tearDown() {
        MockBukkit.unmock()
    }

    @Test
    fun GIVEN_player_WHEN_teleported_to_other_world_THEN_player_moves_to_target_keeping_rotation() {
        val startWorld = server.addSimpleWorld("world")
        val targetWorld = server.addSimpleWorld("target")
        val player = server.addPlayer()
        player.teleport(Location(startWorld, 0.0, 5.0, 0.0, 90f, 45f))

        player.asTeleportable().teleport(KLocation(x = 100.5, y = 64.0, z = -20.5, worldName = "target"))

        assertEquals(Location(targetWorld, 100.5, 64.0, -20.5, 90f, 45f), player.location)
    }
}
