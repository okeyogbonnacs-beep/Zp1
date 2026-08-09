package com.structurecreator.app

/**
 * Ported from the original Python `parse_structure` / `create_paths` logic.
 * Parses a pasted "tree" of folders/files (indentation OR box-drawing
 * characters ├ └ │ ─) into a flat list of relative paths.
 */

data class StructureEntry(val path: String, val isDir: Boolean)

private val SEP_REGEX = Regex("^[\\s│├└─#]+$")
private val LEADING_TREE_REGEX = Regex("^[\\s│├└─]+")
private val TRAILING_COMMENT_REGEX = Regex("\\s*#.*$")

private fun cleanName(raw: String): String {
    var s = LEADING_TREE_REGEX.replace(raw, "")
    s = TRAILING_COMMENT_REGEX.replace(s, "")
    return s.trim()
}

fun parseStructure(text: String): List<StructureEntry> {
    val results = mutableListOf<StructureEntry>()
    // stack of (indent, path)
    val stack = mutableListOf<Pair<Int, String>>()

    for (raw in text.lines()) {
        if (raw.isBlank() || SEP_REGEX.matches(raw)) continue
        var name = cleanName(raw)
        if (name.isEmpty()) continue

        val strippedLen = LEADING_TREE_REGEX.replace(raw, "").length
        val indent = raw.length - strippedLen

        val isDir = name.endsWith("/")
        if (isDir) name = name.trimEnd('/')

        while (stack.isNotEmpty() && stack.last().first >= indent) {
            stack.removeAt(stack.size - 1)
        }

        val parent = if (stack.isNotEmpty()) stack.last().second else ""
        val fullPath = if (parent.isNotEmpty()) "$parent/$name" else name

        results.add(StructureEntry(fullPath, isDir))
        if (isDir) stack.add(indent to fullPath)
    }
    return results
}

/**
 * Ported from `parse_write_blocks`. A line at column 0 that looks like a
 * bare filename/relative path starts a new file block; everything after it
 * (until the next such line) is that file's content.
 */
private val FNAME_REGEX = Regex("^([\\w\\-][\\w\\-.]*(?:/[\\w\\-][\\w\\-.]*)*)\\s*$")

fun parseWriteBlocks(text: String): List<Pair<String, String>> {
    val blocks = mutableListOf<Pair<String, String>>()
    var currentName: String? = null
    val currentLines = mutableListOf<String>()

    for (raw in text.lines()) {
        val m = FNAME_REGEX.matchEntire(raw)
        if (m != null) {
            if (currentName != null) {
                blocks.add(currentName to currentLines.joinToString("\n").trimEnd())
            }
            currentName = m.groupValues[1]
            currentLines.clear()
        } else {
            if (currentName != null) currentLines.add(raw)
        }
    }
    if (currentName != null) {
        blocks.add(currentName to currentLines.joinToString("\n").trimEnd())
    }
    return blocks
}

val SKIP_DIRS = setOf(
    ".git", "__pycache__", "node_modules", ".venv", "venv",
    ".idea", ".vscode", ".mypy_cache", ".pytest_cache", "build", "dist"
)
