package com.structurecreator.app

import android.content.ContentResolver
import android.webkit.MimeTypeMap
import androidx.documentfile.provider.DocumentFile
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

/**
 * All folder/file access goes through Android's Storage Access Framework
 * (DocumentFile), because scoped storage does not allow plain java.io.File
 * access to arbitrary user-picked folders on modern Android versions.
 */

private fun guessMime(fileName: String): String {
    val ext = fileName.substringAfterLast('.', "")
    if (ext.isEmpty()) return "application/octet-stream"
    return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.lowercase())
        ?: "application/octet-stream"
}

class FolderOpsException(message: String) : Exception(message)

private fun getOrCreateDir(base: DocumentFile, relPath: String): DocumentFile {
    var current = base
    for (part in relPath.split("/").filter { it.isNotEmpty() }) {
        val existing = current.findFile(part)
        current = when {
            existing != null && existing.isDirectory -> existing
            existing != null -> throw FolderOpsException("'$part' already exists as a file, expected a folder")
            else -> current.createDirectory(part)
                ?: throw FolderOpsException("Failed to create folder '$part'")
        }
    }
    return current
}

private fun splitParentAndName(relPath: String): Pair<String, String> {
    val idx = relPath.lastIndexOf('/')
    return if (idx >= 0) relPath.substring(0, idx) to relPath.substring(idx + 1)
    else "" to relPath
}

private fun getOrCreateFile(base: DocumentFile, relPath: String): DocumentFile {
    val (parentPath, fileName) = splitParentAndName(relPath)
    val parentDir = if (parentPath.isNotEmpty()) getOrCreateDir(base, parentPath) else base
    val existing = parentDir.findFile(fileName)
    if (existing != null) {
        if (existing.isDirectory) throw FolderOpsException("'$fileName' already exists as a folder")
        return existing
    }
    return parentDir.createFile(guessMime(fileName), fileName)
        ?: throw FolderOpsException("Failed to create file '$fileName'")
}

/** Port of `create_paths`: creates every folder/file in [structure], skipping files that already exist. */
fun createPaths(baseDir: DocumentFile, structure: List<StructureEntry>): Pair<Int, String?> {
    var created = 0
    for (entry in structure) {
        try {
            if (entry.isDir) {
                getOrCreateDir(baseDir, entry.path)
            } else {
                getOrCreateFile(baseDir, entry.path)
            }
            created++
        } catch (e: Exception) {
            return created to (e.message ?: "Unknown error")
        }
    }
    return created to null
}

/** Port of `write_files`: creates (or reuses) each file and overwrites its full content. */
fun writeFiles(
    baseDir: DocumentFile,
    blocks: List<Pair<String, String>>,
    resolver: ContentResolver
): Pair<Int, String?> {
    var written = 0
    for ((fname, content) in blocks) {
        try {
            val fileDoc = getOrCreateFile(baseDir, fname)
            val out = resolver.openOutputStream(fileDoc.uri, "wt")
                ?: throw FolderOpsException("Could not open '$fname' for writing")
            out.use { it.write(content.toByteArray(Charsets.UTF_8)) }
            written++
        } catch (e: Exception) {
            return written to (e.message ?: "Unknown error")
        }
    }
    return written to null
}

/**
 * A DocumentFile paired with its resolved (non-null) name. Kotlin cannot
 * smart-cast a nullable Java-getter property (DocumentFile.name) across
 * repeated accesses, so we resolve the name once per child here and pass
 * this wrapper around instead of touching `.name` again later.
 */
private data class NamedDoc(val doc: DocumentFile, val name: String)

private fun namedChildren(dir: DocumentFile): List<NamedDoc> =
    dir.listFiles().mapNotNull { child -> child.name?.let { NamedDoc(child, it) } }

/** Port of `folder_to_tree`: box-drawing tree of names only, no file contents. */
fun folderToTree(root: DocumentFile): String {
    val rootName = root.name ?: "root"
    val lines = mutableListOf("$rootName/")

    fun walk(dir: DocumentFile, prefix: String) {
        val children = namedChildren(dir)
        val dirs = children.filter { it.doc.isDirectory }.sortedBy { it.name }
        val files = children.filter { !it.doc.isDirectory }.sortedBy { it.name }
        val entries = dirs + files
        entries.forEachIndexed { idx, entry ->
            val isLast = idx == entries.size - 1
            val connector = if (isLast) "└── " else "├── "
            lines.add(prefix + connector + entry.name + if (entry.doc.isDirectory) "/" else "")
            if (entry.doc.isDirectory) {
                val ext = if (isLast) "    " else "│   "
                walk(entry.doc, prefix + ext)
            }
        }
    }
    walk(root, "")
    return lines.joinToString("\n")
}

private fun tryDecodeUtf8(bytes: ByteArray): String? {
    return try {
        val decoder = Charsets.UTF_8.newDecoder()
        decoder.onMalformedInput(CodingErrorAction.REPORT)
        decoder.onUnmappableCharacter(CodingErrorAction.REPORT)
        decoder.decode(ByteBuffer.wrap(bytes)).toString()
    } catch (e: Exception) {
        null
    }
}

/** Port of `folder_to_full_text`: tree + every file's relative path & full content. */
fun folderToFullText(root: DocumentFile, resolver: ContentResolver, maxFileSize: Long = 200_000L): String {
    val parts = mutableListOf(folderToTree(root), "", "=".repeat(60), "")

    fun walk(dir: DocumentFile, relBase: String) {
        val children = namedChildren(dir)
        val dirs = children
            .filter { it.doc.isDirectory && it.name !in SKIP_DIRS }
            .sortedBy { it.name }
        val files = children.filter { !it.doc.isDirectory }.sortedBy { it.name }

        for (f in files) {
            val rel = if (relBase.isEmpty()) f.name else "$relBase/${f.name}"
            parts.add(rel)
            try {
                val size = f.doc.length()
                if (size > maxFileSize) {
                    parts.add("[skipped — file too large: $size bytes]")
                } else {
                    val bytes = resolver.openInputStream(f.doc.uri)?.use { it.readBytes() } ?: ByteArray(0)
                    val text = tryDecodeUtf8(bytes)
                    parts.add(text ?: "[skipped — binary file]")
                }
            } catch (e: Exception) {
                parts.add("[error reading file: ${e.message}]")
            }
            parts.add("")
        }

        for (d in dirs) {
            val rel = if (relBase.isEmpty()) d.name else "$relBase/${d.name}"
            walk(d.doc, rel)
        }
    }
    walk(root, "")
    return parts.joinToString("\n")
}
