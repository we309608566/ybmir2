package com.mir2.android.resource

import android.content.Context
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.InputStream

/**
 * Single path policy for Mir2 data:
 * - external game resources are read-only under /sdcard/mir2;
 * - packaged fallback resources are read from assets/mir2;
 * - mutable application data is stored only below filesDir.
 */
class Mir2PathResolver(
    context: Context,
    private val externalRoot: File = File("/sdcard/mir2")
) {
    private val appContext = context.applicationContext
    private val privateRoot = File(appContext.filesDir, "mir2")

    fun openResource(relativePath: String): InputStream {
        val safePath = normalizeRelativePath(relativePath)
        val external = File(externalRoot, safePath)
        if (Mir2StorageAccess.canReadFixedResourceDirectory() &&
            external.isFile && external.canRead()
        ) {
            return FileInputStream(external)
        }

        return try {
            appContext.assets.open("mir2/$safePath")
        } catch (assetError: FileNotFoundException) {
            throw FileNotFoundException(
                "Mir2 resource not found in external root or APK assets: $safePath"
            ).also { it.initCause(assetError) }
        }
    }

    /** Returns a read-only resource file if it exists on external storage. */
    fun findExternalResource(relativePath: String): File? {
        val file = File(externalRoot, normalizeRelativePath(relativePath))
        return file.takeIf {
            Mir2StorageAccess.canReadFixedResourceDirectory() && it.isFile && it.canRead()
        }
    }

    /** Resolves a writable app-private file; parent directories are created on demand. */
    fun privateDataFile(relativePath: String): File {
        val file = File(privateRoot, normalizeRelativePath(relativePath))
        val rootPath = privateRoot.canonicalFile.toPath()
        val targetPath = file.canonicalFile.toPath()
        require(targetPath.startsWith(rootPath)) { "Path escapes private Mir2 data directory" }
        targetPath.parent?.toFile()?.let { parent ->
            check(parent.isDirectory || parent.mkdirs()) {
                "Cannot create private Mir2 data directory: $parent"
            }
        }
        return targetPath.toFile()
    }

    private fun normalizeRelativePath(value: String): String {
        require(value.isNotBlank()) { "Resource path must not be blank" }
        require(!value.startsWith('/') && !value.startsWith('\\')) {
            "Resource path must be relative"
        }
        val normalized = value.replace('\\', '/')
        val segments = normalized.split('/')
        require(segments.none { it.isBlank() || it == "." || it == ".." }) {
            "Resource path contains an invalid segment"
        }
        return segments.joinToString("/")
    }
}
