package com.z80asm.plugin.documentation

/**
 * Minimal parser for the `---` delimited front matter block used by the bundled
 * documentation markdown files.
 *
 * This is deliberately a small YAML subset rather than a full YAML implementation:
 * block mappings, block sequences, nested mappings inside sequences and plain or
 * double-quoted scalars. That is everything the documentation format needs, and it
 * avoids pulling a YAML dependency into the plugin distribution.
 */
internal object FrontMatter {

    sealed interface Node {
        data class Scalar(val value: String) : Node
        data class Sequence(val items: List<Node>) : Node
        data class Mapping(val entries: Map<String, Node>) : Node
    }

    data class Document(val frontMatter: Node.Mapping, val body: String)

    /**
     * Splits [text] into its front matter and markdown body.
     *
     * The front matter must be the very first thing in the file, delimited by a
     * `---` line at the start and another `---` line afterwards. A document
     * without front matter yields an empty mapping.
     */
    fun parse(text: String): Document {
        val normalized = text.replace("\r\n", "\n").replace('\r', '\n')
        if (!normalized.startsWith("---\n") && normalized.trimEnd() != "---") {
            return Document(Node.Mapping(emptyMap()), normalized)
        }

        val lines = normalized.lines()
        if (lines.firstOrNull()?.trim() != "---") {
            return Document(Node.Mapping(emptyMap()), normalized)
        }

        val end = (1 until lines.size).firstOrNull { lines[it].trim() == "---" }
            ?: return Document(Node.Mapping(emptyMap()), normalized)

        val (node, _) = parseNode(lines, 1, 0)
        val body = lines.drop(end + 1).joinToString("\n").trim('\n')

        return Document(node as? Node.Mapping ?: Node.Mapping(emptyMap()), body)
    }

    private fun parseNode(lines: List<String>, start: Int, indent: Int): Pair<Node, Int> {
        var i = start
        while (i < lines.size && isSkippable(lines[i])) i++
        if (i >= lines.size) return Node.Scalar("") to i

        return if (lines[i].trimStart().startsWith("- ") || lines[i].trimStart() == "-") {
            parseSequence(lines, i, indentOf(lines[i]))
        } else {
            parseMapping(lines, i, indentOf(lines[i]))
        }
    }

    private fun parseMapping(lines: List<String>, start: Int, indent: Int): Pair<Node, Int> {
        val entries = LinkedHashMap<String, Node>()
        var i = start

        while (i < lines.size) {
            if (isSkippable(lines[i])) {
                i++
                continue
            }
            val currentIndent = indentOf(lines[i])
            if (currentIndent < indent) break
            if (currentIndent > indent) {
                // Unexpected extra indentation - treat as a continuation and skip it.
                i++
                continue
            }
            val trimmed = lines[i].trimStart()
            if (trimmed.startsWith("- ") || trimmed == "-") break

            val colon = keySeparatorIndex(trimmed)
            if (colon < 0) {
                i++
                continue
            }

            val key = trimmed.substring(0, colon).trim()
            val rest = trimmed.substring(colon + 1).trim()

            if (rest.isEmpty()) {
                // Value lives in the nested block below.
                var j = i + 1
                while (j < lines.size && isSkippable(lines[j])) j++
                if (j < lines.size && indentOf(lines[j]) > indent) {
                    val (child, next) = parseNode(lines, j, indentOf(lines[j]))
                    entries[key] = child
                    i = next
                } else {
                    entries[key] = Node.Scalar("")
                    i++
                }
            } else {
                entries[key] = Node.Scalar(unquote(rest))
                i++
            }
        }

        return Node.Mapping(entries) to i
    }

    private fun parseSequence(lines: List<String>, start: Int, indent: Int): Pair<Node, Int> {
        val items = mutableListOf<Node>()
        var i = start

        while (i < lines.size) {
            if (isSkippable(lines[i])) {
                i++
                continue
            }
            val currentIndent = indentOf(lines[i])
            if (currentIndent != indent) break

            val trimmed = lines[i].trimStart()
            if (!trimmed.startsWith("- ") && trimmed != "-") break

            val rest = if (trimmed == "-") "" else trimmed.substring(2).trim()
            val itemIndent = indent + 2

            if (rest.isEmpty()) {
                var j = i + 1
                while (j < lines.size && isSkippable(lines[j])) j++
                if (j < lines.size && indentOf(lines[j]) > indent) {
                    val (child, next) = parseNode(lines, j, indentOf(lines[j]))
                    items.add(child)
                    i = next
                } else {
                    items.add(Node.Scalar(""))
                    i++
                }
                continue
            }

            val colon = keySeparatorIndex(rest)
            if (colon < 0) {
                items.add(Node.Scalar(unquote(rest)))
                i++
                continue
            }

            // Inline mapping start, e.g. `- name: Category`. Rebuild it as a nested
            // block so the regular mapping parser can pick up the sibling keys.
            val nested = StringBuilder()
            nested.append(" ".repeat(itemIndent)).append(rest).append('\n')
            var j = i + 1
            while (j < lines.size && isSkippable(lines[j])) j++
            var consumed = j
            while (consumed < lines.size) {
                if (isSkippable(lines[consumed])) {
                    consumed++
                    continue
                }
                if (indentOf(lines[consumed]) < itemIndent) break
                nested.append(lines[consumed]).append('\n')
                consumed++
            }
            val (child, _) = parseMapping(nested.toString().lines(), 0, itemIndent)
            items.add(child)
            i = consumed
        }

        return Node.Sequence(items) to i
    }

    /** Returns the index of the `:` that terminates a mapping key, or -1. */
    private fun keySeparatorIndex(line: String): Int {
        var quote: Char? = null
        for (i in line.indices) {
            val c = line[i]
            when {
                quote != null -> if (c == quote) quote = null
                c == '"' || c == '\'' -> quote = c
                c == ':' && (i + 1 == line.length || line[i + 1] == ' ' || line[i + 1] == '\t') -> return i
            }
        }
        return -1
    }

    private fun isSkippable(line: String): Boolean {
        val trimmed = line.trim()
        return trimmed.isEmpty() || trimmed.startsWith("#")
    }

    private fun indentOf(line: String): Int = line.indexOfFirst { !it.isWhitespace() }.let { if (it < 0) 0 else it }

    private fun unquote(value: String): String {
        if (value.length >= 2 &&
            ((value.startsWith("\"") && value.endsWith("\"")) ||
                (value.startsWith("'") && value.endsWith("'")))
        ) {
            return value.substring(1, value.length - 1)
        }
        return value
    }
}

/** Reads `this[key]` as a scalar, returning [fallback] when absent or blank. */
internal fun FrontMatter.Node.Mapping.string(key: String, fallback: String = ""): String =
    (entries[key] as? FrontMatter.Node.Scalar)?.value?.takeIf { it.isNotEmpty() } ?: fallback

/** Reads `this[key]` as a comma separated scalar list. */
internal fun FrontMatter.Node.Mapping.stringList(key: String): List<String> =
    string(key).split(',')
        .map { it.trim().trim('"', '\'') }
        .filter { it.isNotEmpty() }

/** Reads `this[key]` as a block sequence. */
internal fun FrontMatter.Node.Mapping.sequence(key: String): List<FrontMatter.Node> =
    (entries[key] as? FrontMatter.Node.Sequence)?.items ?: emptyList()
