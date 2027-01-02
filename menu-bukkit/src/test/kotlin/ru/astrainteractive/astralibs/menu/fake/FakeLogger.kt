package ru.astrainteractive.astralibs.menu.fake

import ru.astrainteractive.klibs.mikro.core.logging.Logger

internal class FakeLogger : Logger {
    @Suppress("VariableNaming")
    override val TAG: String = "FakeLogger"

    val errors: MutableList<Throwable?> = mutableListOf()
    val errorMessages: MutableList<String> = mutableListOf()
    val warnings: MutableList<String> = mutableListOf()
    val debugMessages: MutableList<String> = mutableListOf()

    override fun error(logMessage: () -> String) {
        errors.add(null)
        errorMessages.add(logMessage.invoke())
    }

    override fun error(error: Throwable?, logMessage: () -> String) {
        errors.add(error)
        errorMessages.add(logMessage.invoke())
    }

    override fun warn(logMessage: () -> String) {
        warnings.add(logMessage.invoke())
    }

    override fun info(logMessage: () -> String) = Unit

    override fun verbose(logMessage: () -> String) = Unit

    override fun debug(logMessage: () -> String) {
        debugMessages.add(logMessage.invoke())
    }
}
