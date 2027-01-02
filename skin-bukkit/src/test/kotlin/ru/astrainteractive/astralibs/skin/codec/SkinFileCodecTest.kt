package ru.astrainteractive.astralibs.skin.codec

import ru.astrainteractive.astralibs.skin.model.CachedSkin
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinFileParseError
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Instant

class SkinFileCodecTest {
    private val codec = SkinFileCodec()

    @Test
    fun GIVEN_signed_cached_skin_WHEN_formatted_and_parsed_THEN_round_trips_entry() {
        val entry = CachedSkin(
            skin = PlayerSkin(value = "signed-value", signature = "signed-sig"),
            updatedAt = Instant.fromEpochMilliseconds(10_000L)
        )

        val raw = codec.format(entry)
        val parsed = codec.parse(raw)

        assertEquals(Result.success(entry), parsed)
    }

    @Test
    fun GIVEN_unsigned_cached_skin_WHEN_formatted_and_parsed_THEN_round_trips_entry() {
        val entry = CachedSkin(
            skin = PlayerSkin(value = "unsigned-value", signature = null),
            updatedAt = Instant.fromEpochMilliseconds(20_000L)
        )

        val raw = codec.format(entry)
        val parsed = codec.parse(raw)

        assertEquals(Result.success(entry), parsed)
    }

    @Test
    fun GIVEN_crlf_and_lf_variants_WHEN_parsed_THEN_returns_expected_cached_skins() {
        val crlf = "$CR$LF"
        val crlfSigned = listOf("v1", "10000", "signed-val", "signed-sig", "").joinToString(crlf)
        val crlfThreeLine = listOf("v1", "20000", "unsigned-3-line", "").joinToString(crlf)
        val crlfFourLineBlankSig = listOf("v1", "30000", "unsigned-4-line", "", "").joinToString(crlf)
        val lfThreeLineNoTrailing = """
            v1
            40000
            unsigned-no-nl
        """.trimIndent()

        assertEquals(
            Result.success(
                CachedSkin(
                    skin = PlayerSkin(value = "signed-val", signature = "signed-sig"),
                    updatedAt = Instant.fromEpochMilliseconds(10_000L)
                )
            ),
            codec.parse(crlfSigned)
        )
        assertEquals(
            Result.success(
                CachedSkin(
                    skin = PlayerSkin(value = "unsigned-3-line", signature = null),
                    updatedAt = Instant.fromEpochMilliseconds(20_000L)
                )
            ),
            codec.parse(crlfThreeLine)
        )
        assertEquals(
            Result.success(
                CachedSkin(
                    skin = PlayerSkin(value = "unsigned-4-line", signature = null),
                    updatedAt = Instant.fromEpochMilliseconds(30_000L)
                )
            ),
            codec.parse(crlfFourLineBlankSig)
        )
        assertEquals(
            Result.success(
                CachedSkin(
                    skin = PlayerSkin(value = "unsigned-no-nl", signature = null),
                    updatedAt = Instant.fromEpochMilliseconds(40_000L)
                )
            ),
            codec.parse(lfThreeLineNoTrailing)
        )
    }

    @Test
    fun GIVEN_blank_or_version_mismatch_input_WHEN_parsed_THEN_fails_with_parse_error() {
        val badVersion = """
            v99
            1000
            value
            sig
        """.trimIndent()
        val missingTimestamp = """
            v1
            1000
        """.trimIndent()

        listOf("", "   ", "v1", badVersion, missingTimestamp).forEach { raw ->
            val result = codec.parse(raw)
            assertTrue(result.isFailure)
            assertIs<SkinFileParseError>(result.exceptionOrNull())
        }
    }

    @Test
    fun GIVEN_invalid_timestamp_or_blank_value_WHEN_parsed_THEN_fails_with_parse_error() {
        val badTimestamp = """
            v1
            not-a-long
            value
            sig
        """.trimIndent()
        val blankValue = """
            v1
            1000
               
            sig
        """.trimIndent()
        val emptyValue = """
            v1
            1000

            sig
        """.trimIndent()

        listOf(badTimestamp, blankValue, emptyValue).forEach { raw ->
            val result = codec.parse(raw)
            assertTrue(result.isFailure)
            assertIs<SkinFileParseError>(result.exceptionOrNull())
        }
    }

    @Test
    fun GIVEN_extra_trailing_line_WHEN_parsed_THEN_fails_with_parse_error() {
        val extraLine = """
            v1
            1000
            value
            sig
            extra
        """.trimIndent() + LF

        val result = codec.parse(extraLine)

        assertTrue(result.isFailure)
        assertIs<SkinFileParseError>(result.exceptionOrNull())
    }

    private companion object {
        const val CR: Char = '\r'
        const val LF: Char = '\n'
    }
}
