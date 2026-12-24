package com.oratakashi.wwm.guard

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class ResourcesTest {
    private fun texts(dir: String) =
        Regex("""<string name="(\w+)">(.*?)</string>""").findAll(File("src/main/res/$dir/strings.xml").readText())
            .associate { it.groupValues[1] to it.groupValues[2] }

    @Test
    fun bothLanguagesHaveTheSameTexts() {
        val (id, en) = texts("values") to texts("values-en")
        assertEquals(id.keys, en.keys)
        val arguments = Regex("""%\d\\${'$'}\w""")
        for ((name, text) in id) {
            assertEquals(name, arguments.findAll(text).map { it.value }.toSet(), arguments.findAll(en.getValue(name)).map { it.value }.toSet())
        }
        assertEquals("id" to "en", id["language_code"] to en["language_code"])
    }
}
