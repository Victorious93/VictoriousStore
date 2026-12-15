package com.victorious.store.repo

import java.io.File

/** What was saved after a verified sync. It is verified again every time it is loaded. */
class CachedRepo(
    val entryJar: ByteArray,
    val indexJson: ByteArray,
    val fetchedAtMs: Long,
)

/** Keeps the last verified copy of a repository so the catalog can be browsed offline. */
class CatalogCache(private val root: File) {
    fun save(
        repoId: String,
        result: SyncResult,
        fetchedAtMs: Long,
    ) {
        val dir = repoDir(repoId).apply { mkdirs() }
        writeAtomic(File(dir, ENTRY), result.entryJar)
        writeAtomic(File(dir, INDEX), result.indexJson)
        writeAtomic(File(dir, META), fetchedAtMs.toString().toByteArray())
    }

    fun load(repoId: String): CachedRepo? {
        val dir = repoDir(repoId)
        val entry = File(dir, ENTRY)
        val index = File(dir, INDEX)
        val meta = File(dir, META)
        if (!entry.isFile || !index.isFile || !meta.isFile) return null
        val fetchedAt = meta.readText().trim().toLongOrNull() ?: return null
        return CachedRepo(entry.readBytes(), index.readBytes(), fetchedAt)
    }

    fun clear(repoId: String) {
        repoDir(repoId).deleteRecursively()
    }

    private fun repoDir(repoId: String): File {
        require(repoId.matches(Regex("[a-z0-9-]{1,40}"))) { "bad repo id" }
        return File(root, repoId)
    }

    private fun writeAtomic(
        target: File,
        bytes: ByteArray,
    ) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(target)) {
            tmp.delete()
            throw java.io.IOException("Could not save " + target.name)
        }
    }

    private companion object {
        const val ENTRY = "entry.jar"
        const val INDEX = "index-v2.json"
        const val META = "fetched-at.txt"
    }
}
