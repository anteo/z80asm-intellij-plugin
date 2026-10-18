package com.z80asm.plugin.assembler

data class Z80LineHex(
    val address: Int? = null,
    val hexBytes: String = "",
    val addressHex: String = ""
) {
    val isEmpty: Boolean get() = hexBytes.isBlank()
}

object Z80ListingParser {

    private val FILE_START_REGEX = Regex("""^#\s+File\s+(.+)$""", RegexOption.IGNORE_CASE)
    private val FILE_END_REGEX = Regex("""^#\s+End\s+of\s+file(?:\s+(.+))?$""", RegexOption.IGNORE_CASE)
    private val INCLUDE_REGEX = Regex("""^\s*(?:include|incbin)\s+["'<]?([^"'>\s]+)["'>]?""", RegexOption.IGNORE_CASE)

    private data class FileContext(
        val filename: String,
        var currentLineIndex: Int = 0
    )

    /**
     * Parses listing text emitted by `z80asm --list=- -o /dev/null`.
     *
     * @param listingText The raw output from z80asm listing
     * @param rootFileName The root file name (or null) to assign to lines before any # File header or for stdin
     * @return Map of filename/path to (0-based line number to Z80LineHex info)
     */
    fun parseListingMultiFile(listingText: String, rootFileName: String? = null): Map<String, Map<Int, Z80LineHex>> {
        val result = mutableMapOf<String, MutableMap<Int, Z80LineHex>>()
        if (listingText.isBlank()) return result

        val lines = listingText.lines()
        val fileStack = ArrayDeque<FileContext>()
        var rootFileSeen = false

        for (rawLine in lines) {
            val trimmedLine = rawLine.trim()

            // Check file start header: "# File <filename>"
            val startMatch = FILE_START_REGEX.find(trimmedLine)
            if (startMatch != null) {
                val fname = startMatch.groupValues[1].trim()
                if (fileStack.isNotEmpty() && normalizeFileName(fileStack.last().filename).equals(normalizeFileName(fname), ignoreCase = true)) {
                    // Already in this file context (e.g. from an include directive)
                } else {
                    fileStack.addLast(FileContext(fname, 0))
                }
                rootFileSeen = true
                continue
            }

            // Check file end header: "# End of file [<filename>]"
            val endMatch = FILE_END_REGEX.find(trimmedLine)
            if (endMatch != null) {
                if (fileStack.isNotEmpty()) {
                    fileStack.removeLast()
                }
                continue
            }

            // If we haven't seen a file header yet, or stack is empty after root file end
            if (fileStack.isEmpty()) {
                if (!rootFileSeen && trimmedLine.isNotEmpty()) {
                    // Fallback for single-stream listing without explicit "# File" header
                    fileStack.addLast(FileContext(rootFileName ?: "stdin", 0))
                } else {
                    continue
                }
            }

            val currentContext = fileStack.last()
            val parsedHex = parseListingLine(rawLine)
            val lineNum = currentContext.currentLineIndex
            currentContext.currentLineIndex++

            if (parsedHex != null) {
                val fileMap = result.getOrPut(currentContext.filename) { mutableMapOf() }
                fileMap[lineNum] = parsedHex
            }

            // Check if this line was an include directive that pushes a new file context
            val sourcePortion = if (rawLine.contains('\t')) rawLine.substringAfter('\t').trim() else ""
            val includeMatch = INCLUDE_REGEX.find(sourcePortion)
            if (includeMatch != null) {
                val includedFile = includeMatch.groupValues[1].trim()
                fileStack.addLast(FileContext(includedFile, 0))
            }
        }

        return result
    }

    /**
     * Parses listing text emitted by `z80asm --list=- -o /dev/null` for a single target file.
     *
     * @param listingText The raw output from z80asm listing
     * @param targetFileName The name or path of the target file whose lines we want (or null for root file / all lines)
     * @return Map of 0-based line numbers to Z80LineHex info
     */
    fun parseListing(listingText: String, targetFileName: String? = null): Map<Int, Z80LineHex> {
        val multi = parseListingMultiFile(listingText, targetFileName)
        if (targetFileName == null) {
            return multi.values.firstOrNull() ?: emptyMap()
        }

        val targetNormalized = normalizeFileName(targetFileName)
        for ((fname, lineMap) in multi) {
            if (isMatchingFile(normalizeFileName(fname), targetNormalized)) {
                return lineMap
            }
        }

        return emptyMap()
    }

    private fun parseListingLine(line: String): Z80LineHex? {
        if (line.isBlank() || line.startsWith("#")) return null

        val prefix = if (line.contains('\t')) {
            line.substringBefore('\t').trim()
        } else {
            // In case tabs are expanded to spaces, look at first column (address + bytes)
            line.trim()
        }

        if (prefix.isBlank()) return null

        val tokens = prefix.split(Regex("""\s+""")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return null

        val addrHex = tokens[0]
        val addr = addrHex.toIntOrNull(16) ?: return null

        // Remaining tokens are hex bytes or placeholders (like "..")
        val byteTokens = tokens.drop(1).takeWhile { isHexByteToken(it) }
        if (byteTokens.isEmpty()) {
            return Z80LineHex(address = addr, hexBytes = "", addressHex = addrHex.uppercase())
        }

        val formattedBytes = byteTokens.joinToString(" ") { it.uppercase() }
        return Z80LineHex(
            address = addr,
            hexBytes = formattedBytes,
            addressHex = addrHex.uppercase()
        )
    }

    private fun isHexByteToken(token: String): Boolean {
        if (token == ".." || token.endsWith("...") || token.startsWith("0x", ignoreCase = true)) return true
        return token.length <= 4 && token.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' }
    }

    private fun normalizeFileName(path: String): String {
        val clean = path.trim().replace('\\', '/')
        return clean.substringAfterLast('/')
    }

    private fun isMatchingFile(actual: String, target: String): Boolean {
        if (actual == "-" || target == "-") return true
        if (actual.equals(target, ignoreCase = true)) return true
        return false
    }
}
