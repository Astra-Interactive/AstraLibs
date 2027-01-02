package ru.astrainteractive.astralibs.util

import com.charleskorn.kaml.YamlException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.StringFormat
import kotlinx.serialization.serializer
import ru.astrainteractive.klibs.kstorage.api.impl.DefaultMutableKrate
import ru.astrainteractive.klibs.kstorage.api.value.ValueFactory
import ru.astrainteractive.klibs.kstorage.suspend.impl.DefaultSuspendMutableKrate
import ru.astrainteractive.klibs.mikro.core.logging.Logger
import ru.astrainteractive.klibs.mikro.core.logging.StubLogger
import java.io.File

/** Deserializes [file] using [deserializer]; returns a failure if the file is missing or unparseable. */
public fun <T> StringFormat.parse(deserializer: DeserializationStrategy<T>, file: File): Result<T> = runCatching {
    if (!file.exists()) error("Could not find file ${file.absolutePath}")
    decodeFromString(deserializer, file.readText())
}

/** Deserializes [file] using the default serializer for [T]. */
public inline fun <reified T> StringFormat.parse(file: File): Result<T> {
    return parse(serializer(), file)
}

/** Deserializes [file]; returns `null` on any failure. */
public fun <T : Any> StringFormat.parseOrNull(deserializer: DeserializationStrategy<T>, file: File): T? {
    return parse<T>(deserializer, file).getOrNull()
}

/** Deserializes [file] using the default serializer; returns `null` on any failure. */
public inline fun <reified T : Any> StringFormat.parseOrNull(file: File): T? {
    return parseOrNull(serializer(), file)
}

/** Deserializes [file]; returns [factory]'s value when the file is missing or unparseable. */
public fun <T> StringFormat.parseOrDefault(deserializer: DeserializationStrategy<T>, file: File, factory: () -> T): T {
    if (!file.exists() || file.length() == 0L) return factory.invoke()
    return parse(deserializer, file).getOrElse { factory.invoke() }
}

/** Deserializes [file] using the default serializer; returns [factory]'s value on failure. */
public inline fun <reified T> StringFormat.parseOrDefault(file: File, noinline factory: () -> T): T {
    return parseOrDefault(serializer(), file, factory)
}

/** Serializes [value] and writes it to [file], creating parent directories and the file if absent. */
public fun <T> StringFormat.writeIntoFile(serializer: SerializationStrategy<T>, value: T, file: File) {
    val string = encodeToString(serializer, value)
    if (file.parentFile?.exists() != true) file.parentFile?.mkdirs()
    if (!file.exists()) file.createNewFile()
    file.writeText(string)
}

/** Serializes [value] using the default serializer and writes it to [file]. */
public inline fun <reified T> StringFormat.writeIntoFile(value: T, file: File) {
    writeIntoFile(serializer(), value, file)
}

/**
 * Tries to parse [file]; on failure logs the file name, the error type and, for a [YamlStringFormat], the position,
 * writes [default] to a fallback file, and returns [default].
 * On success, writes the parsed value back to [file] and returns it.
 *
 * The fallback file is [file] itself when missing/empty, or `<name>.default.<ext>` otherwise.
 */
public fun <T> StringFormat.parseOrWriteIntoDefault(
    serializer: KSerializer<T>,
    file: File,
    logger: Logger = StubLogger,
    default: () -> T
): T {
    val folder = file.parentFile
    if (!folder.exists()) folder.mkdirs()
    return parse(serializer, file)
        .onFailure { t ->
            val place = when {
                this is YamlStringFormat && t is YamlException -> " at line ${t.line}, column ${t.column}"
                else -> ""
            }
            logger.error {
                "#parseOrWriteIntoDefault could not read ${file.name}, the default is used: "
                    .plus("${t::class.simpleName}$place")
            }
            val defaultFile = when {
                !file.exists() || file.length() == 0L -> file
                else -> folder.resolve("${file.nameWithoutExtension}.default.${file.extension}")
            }
            if (!defaultFile.exists()) {
                defaultFile.createNewFile()
            }
            writeIntoFile(serializer, default.invoke(), defaultFile)
        }
        .onSuccess { value -> writeIntoFile(serializer, value, file) }
        .getOrElse { default.invoke() }
}

/** Reified overload of [parseOrWriteIntoDefault]. */
public inline fun <reified T> StringFormat.parseOrWriteIntoDefault(
    file: File,
    logger: Logger = StubLogger,
    noinline default: () -> T
): T = parseOrWriteIntoDefault(
    serializer = serializer(),
    file = file,
    logger = logger,
    default = default
)

/**
 * Creates a [DefaultMutableKrate] backed by [file] whose value is the result of reading it.
 *
 * Loading parses [file] and writes it back; a missing or empty file gets [factory]'s value written into it. A file
 * that cannot be parsed is left untouched and loads as a failure, so the caller decides what to keep instead of
 * getting the default. Saving a success writes its value into [file], or deletes [file] when the value is `null`;
 * saving a failure changes nothing.
 */
public inline fun <reified T> StringFormat.krateOf(
    file: File,
    factory: ValueFactory<T>
): DefaultMutableKrate<Result<T>> = DefaultMutableKrate(
    factory = { Result.success(factory.create()) },
    loader = {
        val result = if (!file.exists() || file.length() == 0L) {
            Result.success(factory.create())
        } else {
            parse<T>(file)
        }
        result.onSuccess { value -> writeIntoFile<T>(value, file) }
    },
    saver = { result ->
        result.onSuccess { value ->
            if (value == null) {
                file.delete()
            } else {
                writeIntoFile<T>(
                    value = value,
                    file = file
                )
            }
        }
    }
)

/**
 * Suspending counterpart of [krateOf] backed by [file], bounding concurrent file I/O on [ioDispatcher] with a
 * [Semaphore] of [concurrencyLimit] permits.
 */
public inline fun <reified T> StringFormat.suspendKrateOf(
    file: File,
    factory: ValueFactory<T>,
    ioDispatcher: CoroutineDispatcher,
    concurrencyLimit: Int = 1
): DefaultSuspendMutableKrate<Result<T>> {
    val semaphore = Semaphore(concurrencyLimit)
    return DefaultSuspendMutableKrate(
        factory = { Result.success(factory.create()) },
        loader = {
            semaphore.withPermit {
                withContext(ioDispatcher) {
                    val result = if (!file.exists() || file.length() == 0L) {
                        Result.success(factory.create())
                    } else {
                        parse<T>(file)
                    }
                    result.onSuccess { value -> writeIntoFile<T>(value, file) }
                }
            }
        },
        saver = { result ->
            semaphore.withPermit {
                withContext(ioDispatcher) {
                    result.onSuccess { value ->
                        if (value == null) {
                            file.delete()
                        } else {
                            writeIntoFile<T>(
                                value = value,
                                file = file
                            )
                        }
                    }
                }
            }
        }
    )
}
