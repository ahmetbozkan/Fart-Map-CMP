package com.ahmetbozkan.fartmap.catalog

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.io.File

/** Reads the catalog files in `backend/catalog/` from the repository (JVM host tests only). */
object CatalogFiles {
    const val STARTER = "starter-catalog.json"
    const val LAUNCH = "launch-catalog.json"

    private fun file(name: String): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            val candidate = File(dir, "backend/catalog/$name")
            if (candidate.isFile) return candidate
            dir = dir.parentFile
        }
        error("backend/catalog/$name not found above ${System.getProperty("user.dir")}")
    }

    /** The `items` array of catalog file [name], each item as a JSON object. */
    fun items(name: String): List<JsonObject> =
        Json.parseToJsonElement(file(name).readText()).jsonObject.getValue("items").jsonArray.map { it.jsonObject }
}
