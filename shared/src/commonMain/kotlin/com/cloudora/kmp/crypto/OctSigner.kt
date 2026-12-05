package com.cloudora.kmp.crypto

/**
 * Pure Kotlin Multiplatform implementation of the Cloudora Oct request signer.
 */
object OctSigner {

    const val CONST8: String = "Ys3yx=j7"

    private val NON_ALNUM_REGEX = Regex("[^a-z0-9]")
    private val HEX_UPPER = "0123456789ABCDEF".toCharArray()

    fun last8Pad(s: String?): String =
        (s ?: "").padStart(8, '0').takeLast(8)

    fun mid8(s: String?): String {
        if (s.isNullOrBlank()) return "00000000"
        if (s.length < 8) return s.padStart(8, '0')
        val start = (s.length - 8) / 2
        return s.substring(start, start + 8)
    }

    fun alnum8(s: String?): String =
        (s ?: "")
            .trim()
            .lowercase()
            .replace(NON_ALNUM_REGEX, "")
            .padStart(8, '0')
            .takeLast(8)

    fun sortQuery(query: String?): String {
        if (query.isNullOrEmpty()) return ""
        return query
            .split('&')
            .sortedBy { it.substringBefore('=') }
            .joinToString("&")
    }

    fun tslot(nowMs: Long, localTime: Long = 0L, serveTime: Long = 0L): Long =
        ((nowMs - localTime) + serveTime) / 30000L * 30L

    fun signRaw(msg: ByteArray, x: String, y: String, z: String): String {
        val keyBytes = (CONST8 + z + x + y).encodeToByteArray()
        return Blake3Keyed.hash16Hex(keyBytes, msg)
    }

    fun sign(
        token: String,
        uid: String,
        path: String,
        query: String = "",
        s3: String? = null,
        nowMs: Long,
        localTime: Long = 0L,
        serveTime: Long = 0L,
    ): String {
        val ts = tslot(nowMs, localTime, serveTime)
        val tsStr = ts.toString()
        val msg = if (s3.isNullOrBlank()) {
            sortQuery(query) + tsStr + token.takeLast(8) + uid.takeLast(8)
        } else {
            sortQuery(query)
        }
        val keyToken = if (token.isBlank()) (s3 ?: "") else token
        return signRaw(
            msg = msg.encodeToByteArray(),
            x = mid8(keyToken),
            y = alnum8(path),
            z = last8Pad(tsStr),
        )
    }

    fun buildLoginQuery(un: String, authCode: String): String =
        "un=$un&authCode=$authCode"

    fun buildDevStartQuery(
        did: String,
        upgrade: Boolean?,
        ptype: Int?,
        args: String?,
        rcp: Boolean?,
        cnt: Int?,
    ): String {
        return if (args.isNullOrBlank()) {
            "did=$did&upgrade=$upgrade&ptype=$ptype&rcp=$rcp&cnt=$cnt"
        } else {
            "did=$did&upgrade=$upgrade&ptype=$ptype&args=${urlEncode(args)}&rcp=$rcp&cnt=$cnt"
        }
    }

    fun buildDevEndQuery(did: String, rcp: Boolean?): String =
        "did=$did&rcp=$rcp"

    internal fun urlEncode(value: String): String {
        val bytes = value.encodeToByteArray()
        val sb = StringBuilder(bytes.size)
        for (raw in bytes) {
            val b = raw.toInt() and 0xFF
            when {
                b in 'a'.code..'z'.code ||
                    b in 'A'.code..'Z'.code ||
                    b in '0'.code..'9'.code ||
                    b == '-'.code ||
                    b == '_'.code ||
                    b == '.'.code ||
                    b == '*'.code -> sb.append(b.toChar())
                b == ' '.code -> sb.append('+')
                else -> {
                    sb.append('%')
                    sb.append(HEX_UPPER[b ushr 4])
                    sb.append(HEX_UPPER[b and 0x0F])
                }
            }
        }
        return sb.toString()
    }
}
