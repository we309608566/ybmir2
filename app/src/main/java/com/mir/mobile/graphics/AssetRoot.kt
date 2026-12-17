package com.mir.mobile.graphics

import java.io.File

/** Single resolver for the private filesDir/mir2 resource tree. */
class AssetRoot private constructor(val directory: File, @Suppress("UNUSED_PARAMETER") marker: String) {
    /** Public entry point when the caller supplies Android Context.filesDir. */
    constructor(filesDir: File) : this(File(filesDir, "mir2").canonicalFile, "filesDir")

    fun resolve(relativePath: String): File {
        require(relativePath.isNotBlank()) { "Resource path is blank" }
        val rootPath = directory.canonicalFile
        val resolved = File(rootPath, relativePath).canonicalFile
        require(resolved.path == rootPath.path || resolved.path.startsWith(rootPath.path + File.separator)) {
            "Resource path escapes mir2 root: $relativePath"
        }
        return resolved
    }

    /** Case-insensitive lookup for Android's case-sensitive filesystem. */
    fun find(relativePath: String): File? {
        // resolve() validates traversal before we walk the actual on-disk casing.
        resolve(relativePath)
        val parts = relativePath.replace('\\\\', '/').split('/').filter { it.isNotBlank() }
        var current = directory
        for (part in parts) {
            current = current.listFiles()?.firstOrNull { it.name.equals(part, ignoreCase = true) }
                ?: return null
            val canonical = current.canonicalFile
            require(canonical.path == directory.canonicalPath ||
                canonical.path.startsWith(directory.canonicalPath + File.separator)) {
                "Resource path escapes mir2 root: $relativePath"
            }
            current = canonical
        }
        return current.takeIf { it.isFile }
    }

    companion object {
        /** Use when the caller already holds the mir2 directory rather than filesDir. */
        fun fromDirectory(directory: File): AssetRoot = AssetRoot(directory.canonicalFile, "directory")
    }
}
