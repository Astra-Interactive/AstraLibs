package ru.astrainteractive.astralibs.skin.decorator

import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import ru.astrainteractive.astralibs.skin.api.fake.FakeSkinSource
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinNotFoundError
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import ru.astrainteractive.astralibs.skin.model.SkinRequestError
import ru.astrainteractive.astralibs.skin.model.SkinSourcesEmptyError
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class CompositeSkinSourceTest {
    @Test
    fun GIVEN_empty_sources_WHEN_load_skin_called_THEN_returns_empty_sources_error(): TestResult {
        return runTest {
            val source = CompositeSkinSource(emptyList())

            val result = source.loadSkin(OWNER)

            assertIs<SkinSourcesEmptyError>(result.exceptionOrNull())
        }
    }

    @Test
    fun GIVEN_first_source_succeeds_WHEN_load_skin_called_THEN_skips_later_sources(): TestResult {
        return runTest {
            val first = FakeSkinSource { _ -> Result.success(PRIMARY_SKIN) }
            val second = FakeSkinSource { _ -> Result.success(FALLBACK_SKIN) }
            val composite = CompositeSkinSource(listOf(first, second))

            val result = composite.loadSkin(OWNER)

            assertEquals(PRIMARY_SKIN, result.getOrThrow())
            assertEquals(1, first.requestedOwners.size)
            assertEquals(0, second.requestedOwners.size)
        }
    }

    @Test
    fun GIVEN_first_source_fails_WHEN_second_succeeds_THEN_returns_second_skin(): TestResult {
        return runTest {
            val first = FakeSkinSource { _ -> Result.failure(SkinNotFoundError("missing")) }
            val second = FakeSkinSource { _ -> Result.success(FALLBACK_SKIN) }
            val composite = CompositeSkinSource(listOf(first, second))

            val result = composite.loadSkin(OWNER)

            assertEquals(FALLBACK_SKIN, result.getOrThrow())
            assertEquals(1, first.requestedOwners.size)
            assertEquals(1, second.requestedOwners.size)
        }
    }

    @Test
    fun GIVEN_all_sources_fail_WHEN_load_skin_called_THEN_returns_last_failure(): TestResult {
        return runTest {
            val firstError = SkinRequestError(IllegalStateException("first"))
            val lastError = SkinNotFoundError("last")
            val first = FakeSkinSource { _ -> Result.failure(firstError) }
            val second = FakeSkinSource { _ -> Result.failure(lastError) }
            val composite = CompositeSkinSource(listOf(first, second))

            val result = composite.loadSkin(OWNER)

            assertEquals(lastError, result.exceptionOrNull())
        }
    }

    private companion object {
        val OWNER: SkinOwner = SkinOwner(
            uuid = UUID.fromString("11111111-1111-4111-8111-111111111111"),
            name = "Steve"
        )
        val PRIMARY_SKIN: PlayerSkin = PlayerSkin.Signed(value = "primary-value", signature = "primary-sig")
        val FALLBACK_SKIN: PlayerSkin = PlayerSkin.Unsigned(value = "fallback-value")
    }
}
