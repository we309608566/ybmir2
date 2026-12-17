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

    companion object {
        /** Use when the caller already holds the mir2 directory rather than filesDir. */
        fun fromDirectory(directory: File): AssetRoot = AssetRoot(directory.canonicalFile, "directory")
    }
}
