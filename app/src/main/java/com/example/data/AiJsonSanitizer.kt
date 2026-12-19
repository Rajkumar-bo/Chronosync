package com.example.data

/**
 * Pure-Kotlin sanitizer and candidate extractor for AI-generated JSON pasted from
 * ChatGPT, Gemini, Claude, Grok, DeepSeek, or mobile web/app clipboards.
 *
 * Handles real-world AI output quirks that make Android's strict org.json.JSONObject throw:
 * - Smart/curly quotes, non-breaking spaces, zero-width characters, BOM
 * - Markdown fences (```json, ```jsonc, ```js, ```txt, unclosed fences) and "Copy code" headers
 * - Single-line (//) and block (/* ... */) comments outside strings
 * - Raw unescaped newlines/tabs inside JSON string literals
 * - Trailing commas before '}' or ']'
 * - Double-encoded JSON strings ("{\"reply\":...}")
 * - Multiple consecutive top-level JSON objects (wrapped into {"actions":[...]})
 * - Slightly truncated JSON missing closing ']' or '}' delimiters
 */
object AiJsonSanitizer {

    private val unclosedFenceHeaderRegex = Regex(
        pattern = """```[a-zA-Z0-9_-]*[ \t]*\r?\n?"""
    )

    private val mobileCopyHeaderRegex = Regex(
        pattern = """^(?:jsonc?|javascript|js|text|txt)?\s*(?:copy\s*code)?\s*(?=[{\[])""",
        options = setOf(RegexOption.IGNORE_CASE)
    )

    /**
     * Fast linear-time extraction of markdown fenced code blocks (no regex backtracking on huge replies).
     */
    fun extractFencedBlocksFast(normalized: String): List<String> {
        val result = mutableListOf<String>()
        var searchFrom = 0
        while (searchFrom < normalized.length) {
            val openIdx = normalized.indexOf("```", startIndex = searchFrom)
            if (openIdx < 0) break
            val headerEnd = normalized.indexOf('\n', startIndex = openIdx + 3)
            val contentStart = if (headerEnd >= 0) {
                headerEnd + 1
            } else {
                // Single-line fence like ```{"a":1}```
                var pos = openIdx + 3
                while (pos < normalized.length && (normalized[pos].isLetterOrDigit() || normalized[pos] == '_' || normalized[pos] == '-')) {
                    pos++
                }
                while (pos < normalized.length && (normalized[pos] == ' ' || normalized[pos] == '\t')) {
                    pos++
                }
                pos
            }
            val closeIdx = normalized.indexOf("```", startIndex = contentStart)
            if (closeIdx < 0) {
                val remainder = normalized.substring(contentStart).trim()
                if (remainder.isNotEmpty()) result.add(remainder)
                break
            }
            val block = normalized.substring(contentStart, closeIdx).trim()
            if (block.isNotEmpty()) result.add(block)
            searchFrom = closeIdx + 3
        }
        return result
    }

    /**
     * Fast O(N) check whether a JSON string starts with '{' or '[' and has balanced delimiters outside strings.
     */
    fun isBalancedJson(text: String): Boolean {
        if (text.isEmpty() || (text[0] != '{' && text[0] != '[')) return false
        var depth = 0
        var inString = false
        var escaped = false
        for (ch in text) {
            if (inString) {
                if (escaped) escaped = false
                else if (ch == '\\') escaped = true
                else if (ch == '"') inString = false
            } else {
                when (ch) {
                    '"' -> inString = true
                    '{', '[' -> depth++
                    '}', ']' -> {
                        depth--
                        if (depth < 0) return false
                    }
                }
            }
        }
        return !inString && depth == 0
    }

    fun normalizeClipboardText(input: String): String {
        return input
            .replace('\u201C', '"')
            .replace('\u201D', '"')
            .replace('\u201E', '"')
            .replace('\u201F', '"')
            .replace('\u2018', '\'')
            .replace('\u2019', '\'')
            .replace('\u00A0', ' ')
            .replace("\uFEFF", "")
            .replace("\u200B", "")
            .replace("\u200C", "")
            .replace("\u200D", "")
            .replace("\u2060", "")
            .replace('\u2028', '\n')
            .replace('\u2029', '\n')
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .trim()
    }

    /**
     * Cleans JSON5/JSONC quirks (comments, raw newlines in strings, trailing commas,
     * double-encoded string wrappers) while preserving string contents like URLs intact.
     */
    fun sanitizeJsonPayload(raw: String): String {
        var text = normalizeClipboardText(raw)
        if (text.isEmpty()) return ""

        // Strip common clipboard headers like "json\nCopy code\n{..."
        text = mobileCopyHeaderRegex.replaceFirst(text, "").trim()

        // Unwrap double-encoded JSON strings: "{\"reply\":...}"
        if (text.length >= 2 && text.startsWith("\"") && text.endsWith("\"")) {
            val unwrapped = unescapeJsonStringLiteral(text.substring(1, text.length - 1)).trim()
            if (unwrapped.startsWith("{") || unwrapped.startsWith("[")) {
                text = unwrapped
            }
        }

        val noCommentsAndEscaped = stripCommentsAndEscapeStringControlChars(text)
        return removeTrailingCommas(noCommentsAndEscaped).trim()
    }

    /**
     * Repairs a JSON snippet that is truncated near the end (e.g. missing final '}' or ']').
     * Returns null if text does not start with '{' or '['.
     */
    fun repairTruncatedJson(raw: String): String? {
        val cleaned = sanitizeJsonPayload(raw)
        if (cleaned.isEmpty() || (cleaned[0] != '{' && cleaned[0] != '[')) return null

        val stack = ArrayDeque<Char>()
        var inString = false
        var escaped = false

        for (ch in cleaned) {
            if (inString) {
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == '"') {
                    inString = false
                }
            } else {
                when (ch) {
                    '"' -> inString = true
                    '{' -> stack.addLast('}')
                    '[' -> stack.addLast(']')
                    '}', ']' -> {
                        if (stack.isNotEmpty() && stack.last() == ch) {
                            stack.removeLast()
                        }
                    }
                }
            }
        }

        if (!inString && stack.isEmpty()) return cleaned

        val sb = StringBuilder(cleaned)
        if (inString) {
            if (escaped) sb.append('\\')
            sb.append('"')
        }

        // Trim dangling comma or colon before closing containers
        var trimmed = sb.toString().trimEnd()
        while (trimmed.endsWith(",") || trimmed.endsWith(":")) {
            trimmed = trimmed.dropLast(1).trimEnd()
        }

        val repaired = StringBuilder(trimmed)
        while (stack.isNotEmpty()) {
            repaired.append(stack.removeLast())
        }
        return removeTrailingCommas(repaired.toString())
    }

    /**
     * Produces ordered JSON candidate strings extracted from arbitrary AI text without
     * redundant sanitization passes or backtracking regex overhead.
     */
    fun extractCandidates(raw: String): List<String> {
        val normalized = normalizeClipboardText(raw)
        if (normalized.isEmpty()) return emptyList()

        val seen = LinkedHashSet<String>()
        val sanitizedCache = HashMap<String, String>(8)

        fun sanitizeCached(piece: String): String =
            sanitizedCache.getOrPut(piece) { sanitizeJsonPayload(piece) }

        fun addCandidate(rawPiece: String): String? {
            val trimmed = rawPiece.trim()
            if (trimmed.isEmpty()) return null
            val sanitized = sanitizeCached(trimmed)
            return if (sanitized.startsWith("{") || sanitized.startsWith("[")) {
                seen.add(sanitized)
                sanitized
            } else null
        }

        // 1. Direct full text
        val fullSanitized = addCandidate(normalized)

        // 2. Fenced markdown blocks (linear scan, handles unclosed fences too)
        val fencedBlocks = extractFencedBlocksFast(normalized)
        for (block in fencedBlocks) {
            val blockSanitized = addCandidate(block)
            if (blockSanitized == null || !isBalancedJson(blockSanitized)) {
                repairTruncatedJson(block)?.let { seen.add(it) }
            }
            extractBalancedBlocks(block).forEach { addCandidate(it) }
        }

        // 3. Unclosed fence header fallback only if no fenced block was found
        if (fencedBlocks.isEmpty()) {
            val firstFence = unclosedFenceHeaderRegex.find(normalized)
            if (firstFence != null) {
                val afterFence = normalized.substring(firstFence.range.last + 1).trim()
                val san = addCandidate(afterFence)
                if (san == null || !isBalancedJson(san)) {
                    repairTruncatedJson(afterFence)?.let { seen.add(it) }
                }
            }
        }

        // 4. Balanced JSON objects/arrays scanned across full text
        val balanced = extractBalancedBlocks(normalized)
        val topLevelObjects = mutableListOf<String>()
        for (seg in balanced) {
            val san = addCandidate(seg)
            if (san != null && san.startsWith("{") && san.endsWith("}")) {
                topLevelObjects.add(san)
            }
        }

        if (topLevelObjects.size >= 2) {
            seen.add("[${topLevelObjects.joinToString(",")}]")
        }

        // 5. Outermost braces/brackets fallback
        val firstBrace = normalized.indexOf('{')
        val lastBrace = normalized.lastIndexOf('}')
        if (firstBrace >= 0 && lastBrace > firstBrace && (firstBrace > 0 || lastBrace < normalized.lastIndex)) {
            addCandidate(normalized.substring(firstBrace, lastBrace + 1))
        }
        val firstBracket = normalized.indexOf('[')
        val lastBracket = normalized.lastIndexOf(']')
        if (firstBracket >= 0 && lastBracket > firstBracket && (firstBracket > 0 || lastBracket < normalized.lastIndex)) {
            addCandidate(normalized.substring(firstBracket, lastBracket + 1))
        }

        // 6. Truncated JSON repair only when not already balanced
        if (fullSanitized == null || !isBalancedJson(fullSanitized)) {
            if (firstBrace >= 0) {
                repairTruncatedJson(normalized.substring(firstBrace))?.let { seen.add(it) }
            }
            if (firstBracket >= 0) {
                repairTruncatedJson(normalized.substring(firstBracket))?.let { seen.add(it) }
            }
        }

        return seen.toList()
    }

    /**
     * Scans for balanced {...} and [...] segments. Unlike greedy scanners that skip everything
     * inside an invalid bracketed prose snippet, this finds nested starts if needed.
     */
    fun extractBalancedBlocks(text: String): List<String> {
        val blocks = mutableListOf<String>()
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch == '{' || ch == '[') {
                val closeChar = if (ch == '{') '}' else ']'
                var depth = 0
                var inString = false
                var escaped = false
                var j = i
                var closed = false
                while (j < text.length) {
                    val c = text[j]
                    if (inString) {
                        if (escaped) {
                            escaped = false
                        } else if (c == '\\') {
                            escaped = true
                        } else if (c == '"') {
                            inString = false
                        }
                    } else {
                        when (c) {
                            '"' -> inString = true
                            ch -> depth++
                            closeChar -> {
                                depth--
                                if (depth == 0) {
                                    blocks.add(text.substring(i, j + 1))
                                    closed = true
                                    break
                                }
                            }
                        }
                    }
                    j++
                }
                if (closed) {
                    // Only jump past the block if it looks like real JSON (contains ':' or '{')
                    val snippet = blocks.last()
                    if (snippet.contains(':') || snippet.contains('{')) {
                        i = j + 1
                        continue
                    }
                }
            }
            i++
        }
        return blocks
    }

    private fun stripCommentsAndEscapeStringControlChars(input: String): String {
        val sb = StringBuilder(input.length)
        var i = 0
        var inString = false
        var escaped = false

        while (i < input.length) {
            val c = input[i]
            if (inString) {
                if (escaped) {
                    sb.append(c)
                    escaped = false
                } else {
                    when (c) {
                        '\\' -> {
                            sb.append(c)
                            escaped = true
                        }
                        '"' -> {
                            sb.append(c)
                            inString = false
                        }
                        '\n' -> sb.append("\\n")
                        '\t' -> sb.append("\\t")
                        else -> {
                            if (c.code >= 0x20) sb.append(c)
                        }
                    }
                }
                i++
            } else {
                // Single-line comment // ...
                if (c == '/' && i + 1 < input.length && input[i + 1] == '/') {
                    i += 2
                    while (i < input.length && input[i] != '\n') i++
                    continue
                }
                // Block comment /* ... */
                if (c == '/' && i + 1 < input.length && input[i + 1] == '*') {
                    i += 2
                    while (i + 1 < input.length && !(input[i] == '*' && input[i + 1] == '/')) i++
                    i = (i + 2).coerceAtMost(input.length)
                    continue
                }
                if (c == '"') {
                    inString = true
                }
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }

    private fun removeTrailingCommas(input: String): String {
        val sb = StringBuilder(input.length)
        var i = 0
        var inString = false
        var escaped = false

        while (i < input.length) {
            val c = input[i]
            if (inString) {
                sb.append(c)
                if (escaped) {
                    escaped = false
                } else if (c == '\\') {
                    escaped = true
                } else if (c == '"') {
                    inString = false
                }
                i++
            } else {
                if (c == '"') {
                    inString = true
                    sb.append(c)
                    i++
                } else if (c == ',') {
                    var lookahead = i + 1
                    while (lookahead < input.length && input[lookahead].isWhitespace()) {
                        lookahead++
                    }
                    if (lookahead < input.length && (input[lookahead] == '}' || input[lookahead] == ']')) {
                        // Drop trailing comma
                        i++
                    } else {
                        sb.append(c)
                        i++
                    }
                } else {
                    sb.append(c)
                    i++
                }
            }
        }
        return sb.toString()
    }

    private fun unescapeJsonStringLiteral(escaped: String): String {
        val sb = StringBuilder(escaped.length)
        var i = 0
        while (i < escaped.length) {
            val c = escaped[i]
            if (c == '\\' && i + 1 < escaped.length) {
                when (val next = escaped[i + 1]) {
                    '"' -> sb.append('"')
                    '\\' -> sb.append('\\')
                    '/' -> sb.append('/')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    else -> {
                        sb.append('\\')
                        sb.append(next)
                    }
                }
                i += 2
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }
}
