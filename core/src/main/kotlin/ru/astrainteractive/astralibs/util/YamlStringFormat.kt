package ru.astrainteractive.astralibs.util

import com.charleskorn.kaml.PolymorphismStyle
import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlConfiguration
import kotlinx.serialization.StringFormat

/**
 * [StringFormat] wrapping [Yaml] with `encodeDefaults = true` and `strictMode = false`.
 */
@Suppress("MemberVisibilityCanBePrivate", "ConstructorDefaultDependency")
public class YamlStringFormat(
    public val configuration: YamlConfiguration = Yaml.default.configuration.copy(
        encodeDefaults = true,
        strictMode = false
    ),
    public val yaml: Yaml = Yaml(
        serializersModule = Yaml.default.serializersModule,
        configuration = configuration
    )
) : StringFormat by yaml {
    public companion object {
        /**
         * Creates a [YamlStringFormat] configured with [PolymorphismStyle.Property] for sealed hierarchies.
         */
        public fun withPropertyPolymorphism(
            configuration: YamlConfiguration = Yaml.default.configuration.copy(
                encodeDefaults = true,
                strictMode = false,
                polymorphismStyle = PolymorphismStyle.Property
            )
        ): YamlStringFormat {
            return YamlStringFormat(
                configuration = configuration.copy(polymorphismStyle = PolymorphismStyle.Property)
            )
        }
    }
}
