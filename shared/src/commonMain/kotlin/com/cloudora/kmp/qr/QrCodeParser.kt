package com.cloudora.kmp.qr

/**
 * Parses Cloudora / third-party device QR codes across URL query strings,
 * hash-fragment queries (e.g. `https://cloud.hnkzy.com/h5/?atype=1&id=860000000000001#/pages/app/index`
 * or `https://host/h5/#/pages/app/index?id=...`), nested encoded URLs,
 * path segments, and plain numeric/alphanumeric device or QR IDs.
 */
object QrCodeParser {

    private val QR_ID_KEYS = listOf("id", "qrId", "qrid", "qr", "code", "q", "did", "devId", "deviceId", "sn")
    private val DEVICE_ID_KEYS = listOf("did", "devId", "deviceId", "id", "sn", "code")
    private val NESTED_URL_KEYS = listOf("url", "redirect", "target", "link", "u", "q")
    private val NUMERIC_ID_REGEX = Regex("^[0-9]{6,24}$")
    private val ALPHANUM_TOKEN_REGEX = Regex("^[A-Za-z0-9_-]{6,64}$")

    /** Removes BOM, zero-width spaces, control chars, and trims surrounding whitespace. */
    fun sanitize(raw: String): String {
        return raw
            .replace("\uFEFF", "")
            .replace("\u200B", "")
            .replace("\u200C", "")
            .replace("\u200D", "")
            .replace("\r", "")
            .replace("\n", "")
            .trim()
    }

    fun isHttpUrl(raw: String): Boolean {
        val cleaned = sanitize(raw)
        return cleaned.startsWith("http://", ignoreCase = true) ||
            cleaned.startsWith("https://", ignoreCase = true)
    }

    /**
     * Returns an ordered, deduplicated list of candidate IDs to pass to `/api/v1/qr/use?id=...`.
     */
    fun extractQrCandidates(rawQr: String): List<String> {
        val cleaned = sanitize(rawQr)
        if (cleaned.isEmpty()) return emptyList()

        val candidates = LinkedHashSet<String>()

        // 1. Collect query params from both main query and hash-fragment query
        val allParams = parseAllQueryParams(cleaned)
        for (key in QR_ID_KEYS) {
            allParams.firstOrNull { it.first.equals(key, ignoreCase = true) }
                ?.second
                ?.let { value ->
                    val decoded = percentDecode(value).trim()
                    if (decoded.isNotEmpty()) {
                        candidates.add(decoded)
                    }
                }
        }

        // 2. Inspect nested URL parameters (e.g. ?url=https%3A%2F%2F...%3Fid%3D12345)
        for (nestedKey in NESTED_URL_KEYS) {
            allParams.filter { it.first.equals(nestedKey, ignoreCase = true) }
                .forEach { (_, rawValue) ->
                    val decoded = percentDecode(rawValue).trim()
                    if (decoded != cleaned && (isHttpUrl(decoded) || decoded.contains('='))) {
                        candidates.addAll(extractQrCandidates(decoded))
                    }
                }
        }

        // 3. Extract meaningful last path segment for URLs without query params (e.g. https://host/q/860000000000001)
        if (isHttpUrl(cleaned)) {
            extractPathCandidate(cleaned)?.let { candidates.add(it) }
        } else {
            // Plain ID or non-URL string
            candidates.add(cleaned)
        }

        // 4. Keep raw cleaned string as last resort if not already present
        if (candidates.isEmpty()) {
            candidates.add(cleaned)
        }

        return candidates.toList()
    }

    /**
     * Extracts a direct device ID fallback when `/api/v1/qr/use` does not return `dev.id`.
     */
    fun extractDirectDeviceId(rawQr: String): String? {
        val cleaned = sanitize(rawQr)
        if (cleaned.isEmpty()) return null

        val allParams = parseAllQueryParams(cleaned)
        for (key in DEVICE_ID_KEYS) {
            val value = allParams.firstOrNull { it.first.equals(key, ignoreCase = true) }
                ?.second
                ?.let { percentDecode(it).trim() }
                ?.takeIf { it.isNotEmpty() }
            if (value != null && (key.equals("did", ignoreCase = true) || NUMERIC_ID_REGEX.matches(value))) {
                return value
            }
        }

        // Nested URL fallback
        for (nestedKey in NESTED_URL_KEYS) {
            val nested = allParams.firstOrNull { it.first.equals(nestedKey, ignoreCase = true) }
                ?.second
                ?.let { percentDecode(it).trim() }
            if (!nested.isNullOrBlank() && nested != cleaned && (isHttpUrl(nested) || nested.contains('='))) {
                extractDirectDeviceId(nested)?.let { return it }
            }
        }

        // Path segment numeric ID (e.g. https://host/dev/860000000000001)
        if (isHttpUrl(cleaned)) {
            val pathSeg = extractPathCandidate(cleaned)
            if (pathSeg != null && NUMERIC_ID_REGEX.matches(pathSeg)) {
                return pathSeg
            }
        }

        if (NUMERIC_ID_REGEX.matches(cleaned)) {
            return cleaned
        }

        return null
    }

    /**
     * Extracts all (key, value) query pairs from both before `#` and inside `#...?...`.
     */
    internal fun parseAllQueryParams(raw: String): List<Pair<String, String>> {
        val result = mutableListOf<Pair<String, String>>()
        val hashIndex = raw.indexOf('#')
        val beforeHash = if (hashIndex >= 0) raw.substring(0, hashIndex) else raw
        val afterHash = if (hashIndex >= 0) raw.substring(hashIndex + 1) else ""

        appendQuerySegment(beforeHash, result)
        if (afterHash.isNotEmpty()) {
            appendQuerySegment(afterHash, result)
        }
        return result
    }

    private fun appendQuerySegment(segment: String, out: MutableList<Pair<String, String>>) {
        val qIndex = segment.indexOf('?')
        val queryPart = when {
            qIndex >= 0 -> segment.substring(qIndex + 1)
            !segment.contains("://") && segment.contains('=') -> segment
            else -> return
        }
        queryPart.split('&').forEach { part ->
            if (part.isBlank()) return@forEach
            val eqIndex = part.indexOf('=')
            if (eqIndex > 0) {
                val key = part.substring(0, eqIndex).trim()
                val value = part.substring(eqIndex + 1).trim()
                if (key.isNotEmpty() && value.isNotEmpty()) {
                    out.add(key to value)
                }
            }
        }
    }

    private fun extractPathCandidate(url: String): String? {
        val withoutQuery = url.substringBefore('?').substringBefore('#')
        val afterScheme = withoutQuery.substringAfter("://", "")
        val path = afterScheme.substringAfter('/', "")
        if (path.isBlank()) return null
        val segments = path.split('/').filter { it.isNotBlank() }
        val last = segments.lastOrNull() ?: return null
        if (last.equals("index", ignoreCase = true) ||
            last.equals("h5", ignoreCase = true) ||
            last.contains('.')
        ) {
            return null
        }
        return last.takeIf { NUMERIC_ID_REGEX.matches(it) || ALPHANUM_TOKEN_REGEX.matches(it) }
    }

    internal fun percentDecode(input: String): String {
        if (!input.contains('%') && !input.contains('+')) return input
        val bytes = ArrayList<Byte>(input.length)
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            when {
                ch == '%' && i + 2 < input.length -> {
                    val hi = input[i + 1].digitToIntOrNull(16)
                    val lo = input[i + 2].digitToIntOrNull(16)
                    if (hi != null && lo != null) {
                        bytes.add(((hi shl 4) or lo).toByte())
                        i += 3
                    } else {
                        bytes.add(ch.code.toByte())
                        i += 1
                    }
                }
                ch == '+' -> {
                    bytes.add(' '.code.toByte())
                    i += 1
                }
                else -> {
                    val encoded = ch.toString().encodeToByteArray()
                    for (b in encoded) bytes.add(b)
                    i += 1
                }
            }
        }
        return bytes.toByteArray().decodeToString()
    }
}
