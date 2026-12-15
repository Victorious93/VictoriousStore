package com.victorious.store.repo

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The signed `entry.json`: tells us which index file to fetch and its expected hash. */
@Serializable
data class EntryJson(
    val timestamp: Long,
    val version: Long,
    val index: EntryFile,
)

@Serializable
data class EntryFile(
    val name: String,
    val sha256: String,
    val size: Long,
    val numPackages: Int? = null,
)

/** Subset of the F-Droid index-v2 format that the store uses. Unknown fields are ignored. */
@Serializable
data class IndexV2(
    val repo: RepoInfo,
    val packages: Map<String, PackageEntry> = emptyMap(),
)

@Serializable
data class RepoInfo(
    val name: Map<String, String> = emptyMap(),
    val description: Map<String, String> = emptyMap(),
    val address: String? = null,
    val timestamp: Long,
)

@Serializable
data class PackageEntry(
    val metadata: PackageMetadata = PackageMetadata(),
    val versions: Map<String, VersionEntry> = emptyMap(),
)

@Serializable
data class PackageMetadata(
    val name: Map<String, String> = emptyMap(),
    val summary: Map<String, String> = emptyMap(),
    val description: Map<String, String> = emptyMap(),
    val license: String? = null,
    val categories: List<String> = emptyList(),
    val webSite: String? = null,
    val sourceCode: String? = null,
    val added: Long? = null,
    val lastUpdated: Long? = null,
    val preferredSigner: String? = null,
)

@Serializable
data class VersionEntry(
    val added: Long? = null,
    val file: VersionFile,
    val manifest: VersionManifest,
    val releaseChannels: List<String> = emptyList(),
    val antiFeatures: Map<String, Map<String, String>> = emptyMap(),
)

@Serializable
data class VersionFile(
    val name: String,
    val sha256: String,
    val size: Long,
)

@Serializable
data class VersionManifest(
    val versionName: String,
    val versionCode: Long,
    val usesSdk: UsesSdk? = null,
    val signer: SignerInfo? = null,
    val usesPermission: List<PermissionEntry> = emptyList(),
    val nativecode: List<String> = emptyList(),
)

@Serializable
data class UsesSdk(
    val minSdkVersion: Int? = null,
    val targetSdkVersion: Int? = null,
)

@Serializable
data class SignerInfo(
    val sha256: List<String> = emptyList(),
)

@Serializable
data class PermissionEntry(
    val name: String,
    val maxSdkVersion: Int? = null,
)

internal val IndexJson =
    Json {
        ignoreUnknownKeys = true
        isLenient = false
    }
