package ru.astrainteractive.astralibs.menu.slot

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import net.kyori.adventure.text.Component
import org.bukkit.Material
import org.bukkit.inventory.ItemStack
import ru.astrainteractive.astralibs.menu.core.Menu
import ru.astrainteractive.astralibs.menu.core.setInventorySlot
import ru.astrainteractive.klibs.mikro.core.logging.Logger
import ru.astrainteractive.klibs.mikro.core.logging.StubLogger
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * Animated border loading indicator for a [Menu].
 *
 * Calls [display] and [stop] safely under a [Mutex]; cancelling [parentScope]
 * (by default [Menu.menuScope]) automatically stops the animation.
 */
public class GuiLoadingIndicator(
    private val menu: Menu,
    private val titleProvider: LoadingTitleProvider,
    private val slotIndices: List<Int> = DEFAULT_BORDER_SLOTS,
    private val materials: List<Material> = DEFAULT_MATERIALS,
    frameDelay: Duration = DEFAULT_FRAME_DELAY,
    private val parentScope: CoroutineScope = menu.menuScope,
    private val logger: Logger = StubLogger
) {
    private val mutex = Mutex()
    private val animationScope: CoroutineScope = parentScope.coroutineContext.job
        .let(::SupervisorJob)
        .let(parentScope.coroutineContext::plus)
        .let(::CoroutineScope)
    private val effectiveFrameDelay: Duration = if (frameDelay > Duration.ZERO) {
        frameDelay
    } else {
        logger.warn {
            "#GuiLoadingIndicator invalid frameDelay=$frameDelay, falling back to $DEFAULT_FRAME_DELAY"
        }
        DEFAULT_FRAME_DELAY
    }

    /**
     * Starts the animation in [animationScope], stopping any previous run first.
     * Invokes [titleProvider] on start so locale changes take effect on re-display.
     */
    public suspend fun display() {
        mutex.withLock {
            cancelAndJoinChildren()
            if (slotIndices.isEmpty() || materials.isEmpty()) return
            val title = titleProvider.provide()
            val frames = materials.indices.map { step -> buildFrameSlots(step, title) }
            animationScope.launch {
                var step = 0
                while (isActive) {
                    menu.setInventorySlot(frames[step])
                    step = (step + 1) % frames.size
                    delay(effectiveFrameDelay)
                }
            }
        }
    }

    /** Stops the active animation and suspends until its coroutine finishes. */
    public suspend fun stop() {
        mutex.withLock {
            cancelAndJoinChildren()
        }
    }

    private suspend fun cancelAndJoinChildren() {
        animationScope.coroutineContext.job.children
            .toList()
            .forEach { child -> child.cancelAndJoin() }
    }

    private fun buildFrameSlots(step: Int, title: Component): List<InventorySlot> {
        return slotIndices.mapIndexed { position, slotIndex ->
            val material = materials[(position + step) % materials.size]
            buildLoadingSlot(
                slotIndex = slotIndex,
                material = material,
                title = title
            )
        }
    }

    private fun buildLoadingSlot(
        slotIndex: Int,
        material: Material,
        title: Component
    ): InventorySlot {
        val itemStack = ItemStack(material)
        itemStack.editMeta { meta ->
            meta.displayName(title)
        }
        return InventorySlot.Builder()
            .setIndex(slotIndex)
            .setItemStack(itemStack)
            .build()
    }

    public companion object {
        /** Clockwise perimeter slot indices of a 5-row (`InventorySize.L`, 45-slot) inventory. */
        public val DEFAULT_BORDER_SLOTS: List<Int> = listOf(
            0, 1, 2, 3, 4, 5, 6, 7, 8,
            17, 26, 35,
            44, 43, 42, 41, 40, 39, 38, 37, 36,
            27, 18, 9
        )

        public val DEFAULT_MATERIALS: List<Material> = listOf(
            Material.WHITE_STAINED_GLASS_PANE,
            Material.LIGHT_BLUE_STAINED_GLASS_PANE,
            Material.CYAN_STAINED_GLASS_PANE,
            Material.BLUE_STAINED_GLASS_PANE,
            Material.GRAY_STAINED_GLASS_PANE
        )

        public val DEFAULT_FRAME_DELAY: Duration = 150.milliseconds
    }
}
