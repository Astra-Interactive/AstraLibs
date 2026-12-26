package ru.astrainteractive.astralibs.buildlogic

import groovy.json.JsonSlurper

class MinecraftVersionTable(json: String) {
    private val versions = (JsonSlurper().parseText(json) as List<*>)
        .map { row -> row as Map<*, *> }
        .map { row ->
            MinecraftVersion(
                id = row["minecraft"] as String,
                java = row["java"] as String,
                server = row["server"] as String,
                mappings = row["mappings"] as String?,
                fabric = row["fabric"] as String,
                neoforge = row["neoforge"] as String,
                forge = row["forge"] as String?,
                eventbus = row["eventbus"] as String?
            )
        }

    fun getVersion(id: String): MinecraftVersion {
        return versions.single { version -> version.id == id }
    }

    fun selectNotAfter(id: String, candidates: List<String>): List<String> {
        val ids = versions.map(MinecraftVersion::id)
        require(ids.containsAll(candidates)) { "${candidates - ids.toSet()} are not in the version table" }
        return ids.take(ids.indexOf(id) + 1).filter(candidates::contains)
    }
}
