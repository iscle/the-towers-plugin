package dev.iscle.thetowers

import org.bukkit.configuration.file.YamlConfiguration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TranslationTest {
    private val english = load("messages.yml")
    private val spanish = load("messages_es.yml")

    @Test
    fun `has the same keys`() {
        assertEquals(english.getKeys(true), spanish.getKeys(true))
    }

    @Test
    fun `uses the same placeholders`() {
        // These are the arguments of a command, which are translated.
        val usages = setOf("general.setteam-usage", "help.commands.setteam")
        for (key in english.getKeys(true) - usages) {
            assertEquals(placeholders(english, key), placeholders(spanish, key), key)
        }
    }

    @Test
    fun `fits the rule book`() {
        for (messages in listOf(english, spanish)) {
            for (page in messages.getStringList("rule-book.pages")) {
                assertTrue(page.length <= 256, page)
                assertTrue(page.split("\n").sumOf(::wrappedLines) <= 14, page)
            }
        }
    }

    private fun load(name: String): YamlConfiguration =
        YamlConfiguration.loadConfiguration(javaClass.getResourceAsStream("/$name")!!.reader())

    private fun placeholders(messages: YamlConfiguration, key: String): Set<String> =
        Regex("<[a-z_]+>").findAll(messages.get(key).toString()).map { it.value }.toSet()

    private fun wrappedLines(text: String): Int {
        var lines = 1
        var width = 0
        for (word in text.split(" ")) {
            if (width > 0 && width + 1 + word.length > 19) {
                lines++
                width = 0
            }
            width += word.length + if (width > 0) 1 else 0
        }
        return lines
    }
}
