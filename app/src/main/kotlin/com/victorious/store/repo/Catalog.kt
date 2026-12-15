package com.victorious.store.repo

/** One installable version of an app, ready for the UI. Nothing here is invented: it is all from the verified index. */
data class CatalogVersion(
    val versionName: String,
    val versionCode: Long,
    val apkUrl: String,
    val apkSha256: String,
    val sizeBytes: Long,
    val minSdk: Int?,
    val targetSdk: Int?,
    val signerSha256: List<String>,
    val permissions: List<String>,
    val abis: List<String>,
    val channel: String,
)

data class CatalogApp(
    val packageName: String,
    val name: String,
    val summary: String?,
    val description: String?,
    val license: String?,
    val categories: List<String>,
    val webSite: String?,
    val sourceCode: String?,
    val lastUpdated: Long?,
    val versions: List<CatalogVersion>,
) {
    /** The newest stable version, or the newest of any channel if there is no stable one. */
    val suggested: CatalogVersion?
        get() =
            versions.filter { it.channel == CHANNEL_STABLE }.maxByOrNull { it.versionCode }
                ?: versions.maxByOrNull { it.versionCode }

    companion object {
        const val CHANNEL_STABLE = "stable"
        const val CHANNEL_UNSPECIFIED = "Unspecified"
    }
}

data class Catalog(
    val repoName: String,
    val repoUrl: String,
    /** Index timestamp in epoch milliseconds, as signed by the repository. */
    val indexTimestampMs: Long,
    val signer: Fingerprint,
    val apps: List<CatalogApp>,
)
