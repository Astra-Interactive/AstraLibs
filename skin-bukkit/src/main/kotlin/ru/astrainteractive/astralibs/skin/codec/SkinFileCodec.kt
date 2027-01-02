package ru.astrainteractive.astralibs.skin.codec

import ru.astrainteractive.astralibs.skin.model.CachedSkin
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinFileParseError
import kotlin.time.Instant

internal class SkinFileCodec {
    fun format(entry: CachedSkin): String {
        return buildString {
            append(FORMAT_VERSION)
            append('\n')
            append(entry.updatedAt.toEpochMilliseconds())
            append('\n')
            append(entry.skin.value)
            append('\n')
            append(entry.skin.signature.orEmpty())
            append('\n')
        }
    }

    fun parse(raw: String): Result<CachedSkin> {
        val contentEnd = when {
            raw.endsWith("\r\n") -> raw.length - "\r\n".length
            raw.endsWith('\n') -> raw.length - 1
            else -> raw.length
        }
        val nl1 = findNewlineIndex(raw, 0..<contentEnd)
            ?: return Result.failure(SkinFileParseError("Missing version line"))
        if (sliceLine(raw, 0..<nl1) != FORMAT_VERSION) {
            return Result.failure(SkinFileParseError("Unsupported skin cache format version"))
        }

        val nl2 = findNewlineIndex(raw, (nl1 + 1)..<contentEnd)
            ?: return Result.failure(SkinFileParseError("Missing timestamp line"))
        val updatedAtEpochMillis = sliceLine(raw, (nl1 + 1)..<nl2).toLongOrNull()
            ?: return Result.failure(SkinFileParseError("Invalid skin cache timestamp"))

        val nl3 = findNewlineIndex(raw, (nl2 + 1)..<contentEnd)
        val valueEnd = nl3 ?: contentEnd
        val value = sliceLine(raw, (nl2 + 1)..<valueEnd).takeIf(String::isNotBlank)
            ?: return Result.failure(SkinFileParseError("Missing skin texture value"))

        if (nl3 == null) {
            val cached = CachedSkin(
                skin = PlayerSkin(value = value, signature = null),
                updatedAt = Instant.fromEpochMilliseconds(updatedAtEpochMillis)
            )
            return Result.success(cached)
        }
        if (findNewlineIndex(raw, (nl3 + 1)..<contentEnd) != null) {
            return Result.failure(SkinFileParseError("Unexpected trailing lines in skin cache file"))
        }
        val signature = sliceLine(raw, (nl3 + 1)..<contentEnd).takeIf(String::isNotBlank)
        val cached = CachedSkin(
            skin = PlayerSkin(value = value, signature = signature),
            updatedAt = Instant.fromEpochMilliseconds(updatedAtEpochMillis)
        )
        return Result.success(cached)
    }

    private fun findNewlineIndex(raw: String, range: IntRange): Int? {
        if (range.isEmpty()) return null
        val index = raw.indexOf('\n', range.first)
        return if (index in range) index else null
    }

    private fun sliceLine(raw: String, range: IntRange): String {
        if (range.isEmpty()) return ""
        val endExclusive = if (raw[range.last] == '\r') range.last else range.last + 1
        return raw.substring(range.first, endExclusive)
    }

    private companion object {
        const val FORMAT_VERSION: String = "v1"
    }
}
