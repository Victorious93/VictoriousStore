package com.victorious.store.extensions

import com.victorious.extensions.Manifest
import com.victorious.extensions.PackageSource
import com.victorious.extensions.VictorExtensions
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

private val bundles = mapOf(
    "VictorRoot" to listOf("health.vext", "review.vflow", "night.vtheme"),
    "VictorFiles" to listOf("archive.vext"),
    "VictorSuite" to listOf("plugins.vflow"),
)

internal class Example(
    val filename: String,
    val manifest: Manifest,
    private val bytes: ByteArray,
) {
    fun matches(query: String): Boolean = with(manifest) {
        (listOf(filename, name, id, host) + requests + requires.keys)
            .any { it.contains(query.trim(), ignoreCase = true) }
    }

    fun export(output: () -> OutputStream, reopen: () -> InputStream) {
        output().use { it.write(bytes) }
        reopen().use { input ->
            for (byte in bytes) check(input.read() == (byte.toInt() and 255))
            check(input.read() == -1)
        }
    }
}

internal fun examples(open: (String) -> InputStream): List<Example> =
    bundles.flatMap { (host, names) ->
        val files = names.associateWith { name -> open("extensions/$name").use { it.readBytes() } }
        val sources = files.map { (name, bytes) -> PackageSource(name) { bytes.inputStream() } }
        // Review returns dependency order, which can differ from the asset order.
        val byDigest = files.entries.associateBy { (_, bytes) ->
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        }
        VictorExtensions.review(host, sources).map { manifest ->
            val (name, bytes) = byDigest.getValue(manifest.sha256)
            require(manifest.id == "demo." + name.substringBefore('.'))
            Example(name, manifest, bytes)
        }
    }

internal fun exportOrder(all: List<Example>, item: Example): List<Example> {
    val needed = mutableSetOf(item.manifest.id)
    for (entry in all.asReversed()) {
        if (entry.manifest.host == item.manifest.host && entry.manifest.id in needed) {
            needed.addAll(entry.manifest.requires.keys)
        }
    }
    return all.filter { it.manifest.host == item.manifest.host && it.manifest.id in needed }
}
