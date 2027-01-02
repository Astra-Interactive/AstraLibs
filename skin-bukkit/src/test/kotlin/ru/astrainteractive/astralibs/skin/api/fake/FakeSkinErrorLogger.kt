package ru.astrainteractive.astralibs.skin.api.fake

import ru.astrainteractive.astralibs.skin.api.SkinErrorLogger
import java.util.concurrent.CopyOnWriteArrayList

internal class FakeSkinErrorLogger : SkinErrorLogger {
    private val _errors = CopyOnWriteArrayList<RecordedError>()

    val errors: List<RecordedError>
        get() = _errors.toList()

    fun clearRecorded() {
        _errors.clear()
    }

    override fun log(t: Throwable, context: String) {
        _errors.add(RecordedError(throwable = t, context = context))
    }

    data class RecordedError(
        val throwable: Throwable,
        val context: String
    )
}
