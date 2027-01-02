package ru.astrainteractive.astralibs.testing

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.arguments.StringArgumentType
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.text.Component
import ru.astrainteractive.astralibs.command.api.brigadier.command.MultiplatformCommand
import ru.astrainteractive.astralibs.localization.locale.MinecraftLocales
import ru.astrainteractive.astralibs.localization.text.LocalizedText
import ru.astrainteractive.astralibs.server.annotation.InternalPlatformApi
import ru.astrainteractive.astralibs.server.location.KLocation
import ru.astrainteractive.astralibs.server.permission.Permission
import ru.astrainteractive.astralibs.server.player.KPlayer
import ru.astrainteractive.astralibs.testing.command.FakeMultiplatformCommands
import ru.astrainteractive.astralibs.testing.command.RecordingConsoleKCommandSender
import ru.astrainteractive.astralibs.testing.economy.FakeEconomyFacade
import ru.astrainteractive.astralibs.testing.permission.FakeKPermissible
import ru.astrainteractive.astralibs.testing.player.FakeOnlineKPlayer
import ru.astrainteractive.astralibs.testing.server.FakePlatformServer
import ru.astrainteractive.astralibs.testing.server.FakePluginStatusProvider
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@Suppress("TestFunctionName")
class TestFixturesTest {
    private data class TestPermission(override val value: String) : Permission

    @OptIn(InternalPlatformApi::class)
    private class TestOfflinePlayer(
        override val uuid: UUID,
        override val name: String?
    ) : KPlayer {
        override fun hasPlayedBefore(): Boolean = true
    }

    @Test
    fun GIVEN_fake_permissible_WHEN_grant_and_revoke_called_THEN_exact_permission_matches_updated() {
        val perm = TestPermission("plugin.command.use")
        val other = TestPermission("plugin.command.use.extra")
        val permissible = FakeKPermissible(grantedPermissions = setOf(other.value))

        assertFalse(permissible.hasPermission(perm))
        assertTrue(permissible.hasPermission(other))

        permissible.grant(perm)
        assertTrue(permissible.hasPermission(perm))

        permissible.revoke(perm)
        assertFalse(permissible.hasPermission(perm))
        assertTrue(permissible.hasPermission(other))
    }

    @Test
    fun GIVEN_fake_permissible_WHEN_sizes_configured_THEN_max_and_min_resolved() {
        val homesLimit = TestPermission("homes.limit")
        val permissible = FakeKPermissible(
            grantedPermissions = setOf("homes.limit.3", "homes.limit.7", "homes.limit.invalid"),
            permissionSizes = mapOf("warps.limit" to 5)
        )

        assertEquals(7, permissible.maxPermissionSize(homesLimit))
        assertEquals(3, permissible.minPermissionSize(homesLimit))
        assertEquals(5, permissible.maxPermissionSize(TestPermission("warps.limit")))
        assertNull(permissible.maxPermissionSize(TestPermission("missing.limit")))

        permissible.setPermissionSize(homesLimit, 12)
        assertEquals(12, permissible.maxPermissionSize(homesLimit))

        permissible.clearPermissionSize(homesLimit)
        assertEquals(7, permissible.maxPermissionSize(homesLimit))
    }

    @Test
    fun GIVEN_fake_online_player_WHEN_actions_performed_THEN_messages_commands_and_teleports_recorded() {
        val start = KLocation(x = 1.0, y = 64.0, z = 2.0, worldName = "world")
        val destination = KLocation(x = 10.0, y = 70.0, z = -5.0, worldName = "nether")
        val greeting = LocalizedText.build {
            translation(MinecraftLocales.EN_US, "Hello")
            translation(MinecraftLocales.RU_RU, "Привет")
        }
        val player = FakeOnlineKPlayer(
            name = "Steve",
            locale = MinecraftLocales.RU_RU,
            initialLocation = start
        )

        player.sendMessage(Component.text("Raw"))
        player.sendMessage(greeting)
        player.dispatchCommand("spawn")
        player.teleport(destination)

        assertEquals(2, player.sentComponents.size)
        assertEquals(listOf("Raw", "Привет"), player.sentPlainMessages)
        assertEquals(listOf("spawn"), player.dispatchedCommands)
        assertEquals(listOf(destination), player.teleportedTo)
        assertEquals(destination, player.getLocation())
    }

    @Test
    fun GIVEN_fake_platform_server_WHEN_looking_up_players_THEN_matches_uuid_and_name_case_insensitively() {
        val onlineUuid = UUID.randomUUID()
        val offlineUuid = UUID.randomUUID()
        val online = FakeOnlineKPlayer(uuid = onlineUuid, name = "Alex")
        val offline = TestOfflinePlayer(uuid = offlineUuid, name = "Notch")
        val server = FakePlatformServer(
            onlinePlayers = listOf(online),
            offlinePlayers = listOf(offline)
        )

        assertEquals(listOf(online), server.getOnlinePlayers())
        assertEquals(online, server.findOnlinePlayer(onlineUuid))
        assertEquals(online, server.findOnlinePlayer("aLeX"))
        assertNull(server.findOnlinePlayer(offlineUuid))
        assertNull(server.findOnlinePlayer("notch"))

        assertEquals(offline, server.findOfflinePlayer(offlineUuid))
        assertEquals(offline, server.findOfflinePlayer("NOTCH"))
        assertEquals(online, server.findOfflinePlayer(onlineUuid))
        assertEquals(online, server.findOfflinePlayer("ALEX"))
    }

    @Test
    fun GIVEN_fake_economy_WHEN_adding_and_taking_money_THEN_balances_updated_and_insufficient_rejected() = runTest {
        val uuid = UUID.randomUUID()
        val unknownUuid = UUID.randomUUID()
        val economy = FakeEconomyFacade(initialBalances = mapOf(uuid to 50.0))

        assertEquals(50.0, economy.getBalance(uuid))
        assertNull(economy.getBalance(unknownUuid))
        assertTrue(economy.hasAtLeast(uuid, 50.0))
        assertFalse(economy.hasAtLeast(uuid, 51.0))

        assertTrue(economy.addMoney(uuid, 25.0))
        assertEquals(75.0, economy.balanceOf(uuid))

        assertTrue(economy.takeMoney(uuid, 30.0))
        assertEquals(45.0, economy.balanceOf(uuid))

        assertFalse(economy.takeMoney(uuid, 100.0))
        assertFalse(economy.takeMoney(uuid, -5.0))
        assertEquals(45.0, economy.balanceOf(uuid))

        economy.setBalance(unknownUuid, 10.0)
        assertEquals(10.0, economy.balanceOf(unknownUuid))
    }

    @Test
    fun GIVEN_failing_fake_economy_WHEN_transactions_attempted_THEN_returns_false_without_mutation() = runTest {
        val uuid = UUID.randomUUID()
        val economy = FakeEconomyFacade(
            initialBalances = mapOf(uuid to 100.0),
            shouldFailTransactions = true
        )

        assertFalse(economy.addMoney(uuid, 20.0))
        assertFalse(economy.takeMoney(uuid, 20.0))
        assertEquals(100.0, economy.getBalance(uuid))
    }

    @Test
    fun GIVEN_fake_commands_and_console_sender_WHEN_command_dispatched_THEN_sender_receives_output() {
        val console = RecordingConsoleKCommandSender(grantedPermissions = setOf("test.echo"))
        val commands = FakeMultiplatformCommands { console }
        val dsl = MultiplatformCommand(commands)
        val dispatcher = CommandDispatcher<Any>()

        val node = with(dsl) {
            command("echo") {
                argument("text", StringArgumentType.greedyString()) { textArg ->
                    runs { context ->
                        val sender = commands.getSender(context)
                        if (sender.hasPermission(TestPermission("test.echo"))) {
                            val text = context.requireArgument(textArg)
                            sender.sendMessage(Component.text("Echo: $text"))
                            sender.dispatchCommand("say $text")
                        }
                    }
                }
            }
        }
        dispatcher.register(node)

        val result = dispatcher.execute("echo hello world", Any())

        assertEquals(1, result)
        assertEquals(listOf("Echo: hello world"), console.sentPlainMessages)
        assertEquals(listOf("say hello world"), console.dispatchedCommands)
    }

    @Test
    fun GIVEN_fake_commands_with_default_sender_provider_WHEN_resolving_sender_THEN_throws_illegal_state() {
        val commands = FakeMultiplatformCommands()
        val dispatcher = CommandDispatcher<Any>()
        var capturedError: IllegalStateException? = null

        val dsl = MultiplatformCommand(commands)
        val node = with(dsl) {
            command("fail") {
                runs { context ->
                    capturedError = assertFailsWith<IllegalStateException> {
                        commands.getSender(context)
                    }
                }
            }
        }
        dispatcher.register(node)
        dispatcher.execute("fail", Any())

        assertEquals("Sender resolution is not configured", capturedError?.message)
    }

    @Test
    fun GIVEN_fake_plugin_status_provider_WHEN_initialized_and_toggled_THEN_reports_enabled_state() {
        val provider = FakePluginStatusProvider(enabledPlugins = listOf("Vault"))

        assertTrue(provider.isPluginEnabled("Vault"))
        assertFalse(provider.isPluginEnabled("PlaceholderAPI"))

        provider.setEnabled("PlaceholderAPI", true)
        assertTrue(provider.isPluginEnabled("PlaceholderAPI"))

        provider.setEnabled("Vault", false)
        assertFalse(provider.isPluginEnabled("Vault"))
    }
}
