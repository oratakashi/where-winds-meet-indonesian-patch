package com.oratakashi.wwm.guard

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The packages are one Gradle module, so nothing but this test keeps the layers apart. */
class ArchitectureTest {
    private val root = "com.oratakashi.wwm.guard"
    private val layers = listOf("domain", "data", "presentation", "background", "theme", "text", "di")
    private val forbidden = mapOf(
        "domain" to layers.minus("domain").map { "$root.$it" } + listOf("android.", "androidx.", "org.koin.", "$root.R"),
        "data" to listOf("presentation", "background", "theme", "text", "di").map { "$root.$it" },
        "presentation" to listOf("data", "background", "di").map { "$root.$it" },
        "background" to listOf("data", "presentation", "di").map { "$root.$it" },
        "theme" to layers.minus("theme").map { "$root.$it" },
        // Words shared by the screens and the notifications.
        "text" to layers.minus(listOf("text", "domain")).map { "$root.$it" },
    )

    @Test
    fun layersImportOnlyWhatTheyMay() {
        val broken = forbidden.flatMap { (layer, banned) ->
            val files = File("src/main/java/com/oratakashi/wwm/guard/$layer").walk().filter { it.extension == "kt" }.toList()
            assertTrue("no sources in $layer", files.isNotEmpty())
            files.flatMap { f ->
                // Everywhere, not only in imports: a full name works without one.
                f.readLines()
                    .filterNot { it.startsWith("package ") }
                    .filter { line -> banned.any { line.contains(Regex("\\b" + Regex.escape(it))) } }
                    .map { "${f.name}: ${it.trim()}" }
            }
        }
        assertEquals(emptyList<String>(), broken)
    }

    @Test
    fun dataClassesLiveInModels() {
        val stray = listOf("domain", "data").flatMap { layer ->
            val home = File("src/main/java/com/oratakashi/wwm/guard/$layer")
            assertTrue("no models in $layer", File(home, "models").isDirectory)
            home.walk().filter { it.extension == "kt" && it.parentFile != File(home, "models") }.flatMap { f ->
                f.readLines().filter { it.contains(Regex("\\bdata class\\b")) && !it.contains(Regex("\\bprivate\\b")) }
                    .map { "${f.name}: ${it.trim()}" }
            }
        }
        assertEquals(emptyList<String>(), stray)
    }
}
