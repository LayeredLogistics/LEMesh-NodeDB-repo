package us.lemesh.nodedb

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SaveableKeyAuditTest {
    @Test
    fun everyRememberSaveableUsesAnExplicitKeyAndSafeHelper() {
        val root = File("src/main/java")
        val offenders = mutableListOf<String>()
        root.walkTopDown().filter { it.extension == "kt" && it.name != "SafeSaveableState.kt" }.forEach { file ->
            file.readLines().forEachIndexed { index, line ->
                if (!line.contains("rememberSaveable")) return@forEachIndexed
                val safe = line.contains("rememberSaveableBoolean") ||
                    line.contains("rememberSaveableString") ||
                    line.contains("rememberSaveableNullableString") ||
                    line.contains("rememberSaveableNullableInt") ||
                    line.contains("rememberSaveableNullableLong") ||
                    line.contains("rememberSaveableInt") ||
                    line.contains("rememberSaveableEnum")
                if (!safe) offenders += "${file.name}:${index + 1}: ${line.trim()}"
            }
        }
        assertTrue(offenders.joinToString("\n"), offenders.isEmpty())
    }
}
