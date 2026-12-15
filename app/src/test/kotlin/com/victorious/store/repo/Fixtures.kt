package com.victorious.store.repo

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Real files captured from https://victorious93.github.io/fleet-fdroid/repo on Dec 14, 2026
 * (entry.jar signed by the fleet-fdroid key, and the index-v2.json it points to).
 */
object Fixtures {
    val entryJar: ByteArray = resource("fleet-fdroid/entry.jar")
    val indexJson: ByteArray = resource("fleet-fdroid/index-v2.json")
    val pinned: Fingerprint = TrustedRepo.FleetFdroid.signerFingerprint

    private fun resource(path: String): ByteArray =
        checkNotNull(Fixtures::class.java.classLoader!!.getResourceAsStream(path)) { "missing $path" }.use { it.readBytes() }

    /** Rebuilds the jar, letting the test change or add entries while keeping the old signature files. */
    fun rewriteJar(
        replace: Map<String, ByteArray> = emptyMap(),
        add: Map<String, ByteArray> = emptyMap(),
        dropSignatureFiles: Boolean = false,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            ZipInputStream(ByteArrayInputStream(entryJar)).use { zin ->
                while (true) {
                    val e = zin.nextEntry ?: break
                    if (dropSignatureFiles && e.name.startsWith("META-INF/") && e.name != "META-INF/MANIFEST.MF") continue
                    zip.putNextEntry(ZipEntry(e.name))
                    zip.write(replace[e.name] ?: zin.readBytes())
                    zip.closeEntry()
                }
            }
            for ((name, data) in add) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(data)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }
}
