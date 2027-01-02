package ru.astrainteractive.astralibs.command.fake

import ru.astrainteractive.klibs.mikro.core.logging.Logger

internal class RecordingLogger : Logger {
    @Suppress("VariableNaming")
    override val TAG: String = "RecordingLogger"

    val errors: MutableList<Throwable?> = mutableListOf()
    val errorMessages: MutableList<String> = mutableListOf()

    override fun error(logMessage: () -> String) {
        errors.add(null)
        errorMessages.add(logMessage.invoke())
    }

    override fun error(error: Throwable?, logMessage: () -> String) {
        errors.add(error)
        errorMessages.add(logMessage.invoke())
    }

    override fun warn(logMessage: () -> String) = Unit

    override fun info(logMessage: () -> String) = Unit

    override fun verbose(logMessage: () -> String) = Unit

    override fun debug(logMessage: () -> String) = Unit
}
