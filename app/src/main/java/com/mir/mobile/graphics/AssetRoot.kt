package com.mir.mobile.graphics

import java.io.File

/** Single resolver for the private filesDir/mir2 resource tree. */
class AssetRoot(filesDir: File) {
    val directory: File = File(filesDir, "mir2")

    fun resolve(relativePath: String): File {
        require(relativePath.isNotBlank()) { "Resource path is blank" }
        val rootPath = directory.canonicalFile
        val resolved = File(rootPath, relativePath).canonicalFile
        require(resolved.path == rootPath.path || resolved.path.startsWith(rootPath.path + File.separator)) {
            "Resource path escapes mir2 root: $relativePath"
        }
        return resolved
    }
}
