package me.rhunk.snapenhance

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File
import me.rhunk.snapenhance.action.EnumQuickActions
import me.rhunk.snapenhance.common.action.EnumAction
import me.rhunk.snapenhance.storage.resolveTileIds
import org.junit.Assert.*
import org.junit.Test

class LocaleRegressionTest {
    private val languages = File("../common/src/main/assets/lang")
    private fun load(file: File) = file.bufferedReader().use { JsonParser.parseReader(it).asJsonObject }

    @Test fun frenchContainsEveryEnglishKeyAndPlaceholder() {
        val variables = Regex("""\{[^{}]+}""")
        fun check(path: String, english: JsonObject, french: JsonObject) {
            for ((key, source) in english.entrySet()) {
                val name = "$path.$key"
                assertTrue(name, french.has(key))
                val target = french[key]
                if (source.isJsonObject) {
                    check(name, source.asJsonObject, target.asJsonObject)
                } else {
                    fun tokens(text: String) = variables.findAll(text).map { it.value }.sorted().toList()
                    assertEquals(name, tokens(source.asString), tokens(target.asString))
                }
            }
        }
        check("lang", load(languages.resolve("en_US.json")), load(languages.resolve("fr_FR.json")))
    }

    @Test fun everyBundledShortcutLabelResolvesToItsOriginalAction() {
        val ids = (EnumAction.entries.map { it.key } + EnumQuickActions.entries.map { it.key }).toSet()
        val labels = languages.listFiles().orEmpty().filter { it.extension == "json" }.map { file ->
            val actions = load(file).getAsJsonObject("actions")
            ids.mapNotNull { id ->
                actions?.getAsJsonObject(id)?.get("name")?.asString?.let { id to it }
            }.toMap()
        }
        assertTrue(labels.isNotEmpty())
        assertEquals(ids, labels.flatMap { it.keys }.toSet())
        for (locale in labels) {
            assertEquals(locale.keys.toList(), resolveTileIds(locale.values.toList(), ids, labels))
        }
    }
}
