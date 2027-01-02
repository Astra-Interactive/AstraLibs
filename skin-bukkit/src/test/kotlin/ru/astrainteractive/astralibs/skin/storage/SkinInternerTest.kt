package ru.astrainteractive.astralibs.skin.storage

import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame

class SkinInternerTest {
    @Test
    fun GIVEN_equal_player_skin_instances_WHEN_interned_THEN_returns_same_reference() {
        val interner = SkinInterner()
        val first = PlayerSkin(
            value = String("shared-skin-value".toCharArray()),
            signature = String("shared-skin-sig".toCharArray())
        )
        val second = PlayerSkin(
            value = String("shared-skin-value".toCharArray()),
            signature = String("shared-skin-sig".toCharArray())
        )
        assertNotSame(first, second)

        val internedFirst = interner.intern(first)
        val internedSecond = interner.intern(second)

        assertSame(internedFirst, internedSecond)
        assertEquals(first, internedSecond)
    }

    @Test
    fun GIVEN_distinct_player_skins_WHEN_interned_THEN_keeps_distinct_instances() {
        val interner = SkinInterner()
        val signedSkin = PlayerSkin(value = "skin-a", signature = "sig-a")
        val differentSignatureSkin = PlayerSkin(value = "skin-a", signature = "sig-b")
        val unsignedSkin = PlayerSkin(value = "skin-a", signature = null)
        val differentValueSkin = PlayerSkin(value = "skin-b", signature = "sig-a")

        val internedSigned = interner.intern(signedSkin)
        val internedDifferentSig = interner.intern(differentSignatureSkin)
        val internedUnsigned = interner.intern(unsignedSkin)
        val internedDifferentVal = interner.intern(differentValueSkin)

        assertNotSame(internedSigned, internedDifferentSig)
        assertNotSame(internedSigned, internedUnsigned)
        assertNotSame(internedSigned, internedDifferentVal)
        assertEquals(signedSkin, internedSigned)
        assertEquals(differentSignatureSkin, internedDifferentSig)
        assertEquals(unsignedSkin, internedUnsigned)
        assertEquals(differentValueSkin, internedDifferentVal)
    }
}
