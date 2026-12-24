package com.victorious.store.extensions

import java.io.ByteArrayOutputStream
import org.junit.Assert.*
import org.junit.Test

class ExtensionCatalogTest {
    private fun asset(path: String) = checkNotNull(javaClass.getResourceAsStream("/$path"))
    private val all = examples(::asset)

    @Test fun packagedFilesRoundTrip() {
        assertEquals(5, all.size)
        assertEquals(setOf("VictorRoot", "VictorFiles", "VictorSuite"), all.map { it.manifest.host }.toSet())
        all.forEach { item ->
            val output = ByteArrayOutputStream()
            item.export({ output }, { output.toByteArray().inputStream() })
            assertArrayEquals(asset("extensions/" + item.filename).use { it.readBytes() }, output.toByteArray())
        }
    }

    @Test fun searchKeepsDependenciesAvailable() {
        val review = all.single { it.matches(" MODULES.summary ") }
        assertEquals(listOf("health.vext", "review.vflow"), exportOrder(all, review).map { it.filename })
        assertEquals(3, all.count { it.matches("victorroot") })
        assertEquals("archive.vext", all.single { it.matches("VictorFiles") }.filename)
        assertTrue(all.none { it.matches("unknown") })
    }

    @Test fun incorrectVersionsBlockReview() {
        assertThrows(IllegalArgumentException::class.java) {
            examples { path ->
                val bytes = asset(path).use { it.readBytes() }
                if (path.endsWith("health.vext")) bytes.decodeToString().replace("1.0.0", "2.0.0").byteInputStream()
                else bytes.inputStream()
            }
        }
    }

    @Test fun corruptCopiesFailReadback() {
        val bytes = asset("extensions/health.vext").use { it.readBytes() }
        val health = all.single { it.filename == "health.vext" }
        for (bad in listOf(bytes.copyOf(12), bytes + 0.toByte(), bytes.clone().apply { this[0] = 0 })) {
            assertThrows(IllegalStateException::class.java) {
                health.export({ ByteArrayOutputStream() }, { bad.inputStream() })
            }
        }
    }
}
