package me.rhunk.snapenhance.storage

import com.google.gson.JsonParser
import me.rhunk.snapenhance.common.util.ktx.getStringOrNull

internal fun resolveTileIds(
    saved: List<String>,
    ids: Set<String>,
    labels: List<Map<String, String>>
): List<String> {
    val aliases = mutableMapOf<String, MutableSet<String>>()
    for (locale in labels) {
        for ((key, name) in locale) {
            if (key in ids) aliases.getOrPut(name) { mutableSetOf() }.add(key)
        }
    }
    // Never guess the action behind an ambiguous or unknown label.
    return saved.map { if (it in ids) it else aliases[it]?.singleOrNull() ?: it }.distinct()
}

fun AppDatabase.getQuickTiles(ids: Set<String>, currentLabels: Map<String, String>): List<String> {
    val saved = database.rawQuery("SELECT `key` FROM quick_tiles ORDER BY position ASC", null).use { cursor ->
        buildList { while (cursor.moveToNext()) cursor.getStringOrNull("key")?.let { add(it) } }
    }
    if (saved.all { it in ids }) return saved

    // Previous versions stored the visible text. The user may already have changed language.
    val assets = context.androidContext.assets
    val labels = assets.list("lang").orEmpty().filter { it.endsWith(".json") }.mapNotNull { file ->
        runCatching {
            assets.open("lang/$file").bufferedReader().use { reader ->
                val actions = JsonParser.parseReader(reader).asJsonObject.getAsJsonObject("actions")
                buildMap {
                    for (id in ids) {
                        val label = actions?.getAsJsonObject(id)?.get("name")?.asString ?: continue
                        put(id, label)
                    }
                }
            }
        }.getOrNull()
    }
    val resolved = resolveTileIds(saved, ids, labels + listOf(currentLabels))
    if (resolved != saved) setQuickTiles(resolved)
    return resolved
}

fun AppDatabase.setQuickTiles(keys: List<String>) {
    executeAsync {
        database.beginTransaction()
        try {
            database.execSQL("DELETE FROM quick_tiles")
            keys.distinct().forEachIndexed { index, key ->
                database.execSQL("INSERT INTO quick_tiles (`key`, position) VALUES (?, ?)", arrayOf<Any>(key, index))
            }
            database.setTransactionSuccessful()
        } finally {
            database.endTransaction()
        }
    }
}
