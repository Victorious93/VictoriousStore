package com.victorious.store.repo

import java.net.URI

/** Turns a checked [IndexV2] into the catalog the UI shows. Rejects entries that look unsafe. */
object CatalogBuilder {
    private val PACKAGE_NAME = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+$")
    private val SHA256_HEX = Regex("^[0-9a-fA-F]{64}$")
    private val SAFE_FILE = Regex("^[A-Za-z0-9._+~@-]{1,200}$")

    fun build(
        index: IndexV2,
        repoUrl: String,
        signer: Fingerprint,
    ): Catalog {
        val base = requireHttpsBase(repoUrl)
        val apps =
            index.packages
                .mapNotNull { (packageName, entry) ->
                    if (!PACKAGE_NAME.matches(packageName)) return@mapNotNull null
                    toApp(packageName, entry, base)
                }.sortedBy { it.name.lowercase() }
        return Catalog(
            repoName = index.repo.name.localized() ?: "Unnamed repository",
            repoUrl = base,
            indexTimestampMs = index.repo.timestamp,
            signer = signer,
            apps = apps,
        )
    }

    private fun toApp(
        packageName: String,
        entry: PackageEntry,
        base: String,
    ): CatalogApp? {
        val versions =
            entry.versions.values.mapNotNull { v ->
                val url = apkUrl(base, v.file.name) ?: return@mapNotNull null
                if (!SHA256_HEX.matches(v.file.sha256) || v.file.size <= 0) return@mapNotNull null
                CatalogVersion(
                    versionName = v.manifest.versionName,
                    versionCode = v.manifest.versionCode,
                    apkUrl = url,
                    apkSha256 = v.file.sha256.lowercase(),
                    sizeBytes = v.file.size,
                    minSdk = v.manifest.usesSdk?.minSdkVersion,
                    targetSdk = v.manifest.usesSdk?.targetSdkVersion,
                    signerSha256 = v.manifest.signer?.sha256.orEmpty().filter { SHA256_HEX.matches(it) }.map { it.lowercase() },
                    permissions = v.manifest.usesPermission.map { it.name },
                    abis = v.manifest.nativecode,
                    channel = v.releaseChannels.firstOrNull { it.isNotBlank() } ?: CatalogApp.CHANNEL_UNSPECIFIED,
                )
            }
        if (versions.isEmpty()) return null
        val m = entry.metadata
        return CatalogApp(
            packageName = packageName,
            name = m.name.localized() ?: packageName,
            summary = m.summary.localized(),
            description = m.description.localized(),
            license = m.license,
            categories = m.categories,
            webSite = m.webSite?.takeIf { isHttps(it) },
            sourceCode = m.sourceCode?.takeIf { isHttps(it) },
            lastUpdated = m.lastUpdated,
            versions = versions.sortedByDescending { it.versionCode },
        )
    }

    /**
     * The APK URL is always built from the repository URL we were configured with, never from an
     * address inside the index. The file name must be a plain name: no folders, no "..", no scheme.
     */
    internal fun apkUrl(
        base: String,
        indexFileName: String,
    ): String? {
        val name = indexFileName.removePrefix("/")
        if (!SAFE_FILE.matches(name) || name == "." || name == "..") return null
        return "$base/$name"
    }

    private fun requireHttpsBase(url: String): String {
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: throw RepoException.InsecureUrl(url)
        if (uri.scheme != "https" || uri.host.isNullOrBlank() || uri.userInfo != null || uri.query != null || uri.fragment != null) {
            throw RepoException.InsecureUrl(url)
        }
        return url.trim().trimEnd('/')
    }

    private fun isHttps(url: String): Boolean = runCatching { URI(url).scheme == "https" }.getOrDefault(false)

    private fun Map<String, String>.localized(): String? = this["en-US"] ?: this["en"] ?: values.firstOrNull()
}
