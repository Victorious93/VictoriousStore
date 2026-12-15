package com.victorious.store.ui

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Checks the bundled Lottie files are valid JSON in the Lottie shape, are short and small,
 * use only the fleet neon colors, and do not carry image or other assets.
 */
class NeonAnimationAssetsTest {
    private val allowedColors =
        setOf(
            listOf(0.0, 0.898, 1.0), // #00E5FF
            listOf(1.0, 0.169, 0.839), // #FF2BD6
        )

    private fun raw(name: String): File {
        val candidates = listOf(File("src/main/res/raw/$name"), File("app/src/main/res/raw/$name"))
        return candidates.firstOrNull { it.isFile } ?: error("Missing $name; looked in $candidates")
    }

    private fun load(name: String): JsonObject = Json.parseToJsonElement(raw(name).readText()).jsonObject

    private fun walk(e: JsonElement, visit: (JsonObject) -> Unit) {
        when (e) {
            is JsonObject -> {
                visit(e)
                e.values.forEach { walk(it, visit) }
            }
            is JsonArray -> e.forEach { walk(it, visit) }
            else -> Unit
        }
    }

    private val files = listOf("lottie_loading.json", "lottie_empty.json", "lottie_download_complete.json")

    @Test
    fun everyAnimationIsAValidShortSmallLottieFile() {
        for (name in files) {
            val f = raw(name)
            assertTrue("$name is ${f.length()} bytes, should be under 8 KB", f.length() < 8 * 1024)
            val d = load(name)
            for (key in listOf("v", "fr", "ip", "op", "w", "h", "layers")) {
                assertTrue("$name missing $key", key in d)
            }
            val fr = d["fr"]!!.jsonPrimitive.double
            val seconds = (d["op"]!!.jsonPrimitive.double - d["ip"]!!.jsonPrimitive.double) / fr
            assertTrue("$name lasts $seconds s", seconds in 1.0..2.0)
            val layers = d["layers"]!!.jsonArray
            assertTrue("$name has no layers", layers.isNotEmpty())
            layers.forEach { layer ->
                val l = layer.jsonObject
                assertEquals("$name layer type", 4, l["ty"]!!.jsonPrimitive.int) // shape layer
                assertTrue("$name layer has no shapes", l["shapes"]!!.jsonArray.isNotEmpty())
            }
            assertTrue("$name should not use image or other assets", d["assets"]!!.jsonArray.isEmpty())
        }
    }

    @Test
    fun everyAnimationUsesOnlyFleetNeonColors() {
        for (name in files) {
            val colors = mutableListOf<List<Double>>()
            walk(load(name)) { o ->
                val ty = o["ty"]?.jsonPrimitive?.content
                if (ty == "st" || ty == "fl" || ty == "gf" || ty == "gs") {
                    assertTrue("$name uses a gradient, only solid neon colors are allowed", ty == "st" || ty == "fl")
                    val k = o["c"]!!.jsonObject["k"]!!.jsonArray.map { it.jsonPrimitive.double }
                    colors += k.take(3).map { Math.round(it * 1000) / 1000.0 }
                }
            }
            assertTrue("$name has no colors", colors.isNotEmpty())
            colors.forEach { c -> assertTrue("$name uses a color outside the palette: $c", c in allowedColors) }
        }
    }

    @Test
    fun everyAnimationHasAccessibilityText() {
        assertEquals(3, NeonAnimation.entries.size)
        NeonAnimation.entries.forEach { assertTrue(it.description.isNotBlank()) }
        assertEquals(3, files.count { raw(it).isFile })
    }
}
