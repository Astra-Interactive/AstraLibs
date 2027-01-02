package ru.astrainteractive.astralibs.testing.economy

import ru.astrainteractive.astralibs.economy.EconomyFacade
import java.util.UUID

/**
 * In-memory [EconomyFacade] backed by a mutable map of player balances.
 *
 * When [shouldFailTransactions] is `true`, [takeMoney] and [addMoney] always return `false`
 * without modifying balances.
 */
public class FakeEconomyFacade(
    initialBalances: Map<UUID, Double> = emptyMap(),
    private val shouldFailTransactions: Boolean = false
) : EconomyFacade {
    private val balances: MutableMap<UUID, Double> = initialBalances.toMutableMap()

    /** Sets the balance for [uuid] directly. */
    public fun setBalance(uuid: UUID, amount: Double) {
        balances[uuid] = amount
    }

    /** Returns the current balance for [uuid], or `null` if no entry exists. */
    public fun balanceOf(uuid: UUID): Double? {
        return balances[uuid]
    }

    override suspend fun getBalance(uuid: UUID): Double? {
        return balances[uuid]
    }

    override suspend fun takeMoney(uuid: UUID, amount: Double): Boolean {
        if (shouldFailTransactions || amount < 0.0 || !amount.isFinite()) return false
        val current = balances[uuid] ?: return false
        if (current < amount) return false
        balances[uuid] = current - amount
        return true
    }

    override suspend fun addMoney(uuid: UUID, amount: Double): Boolean {
        if (shouldFailTransactions || amount < 0.0 || !amount.isFinite()) return false
        val current = balances[uuid] ?: 0.0
        balances[uuid] = current + amount
        return true
    }

    override suspend fun hasAtLeast(uuid: UUID, amount: Double): Boolean {
        val current = balances[uuid] ?: return false
        return current >= amount
    }
}
