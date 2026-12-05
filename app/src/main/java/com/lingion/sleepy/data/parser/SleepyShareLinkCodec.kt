package com.lingion.sleepy.data.parser

import com.lingion.sleepy.data.entity.CourseEntity
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.util.Base64
import java.util.zip.Deflater
import java.util.zip.Inflater
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Sleepy 临时网页分享链接编解码器 (Sleepy Web `src/domain/share/shareLink.ts` 1:1 对称实现)。
 *
 * 线缆协议 (v1):
 *   1. 明文: 原始 sleepy-v1 正文 (UTF-8, 无 marker, 无 chk, 不含私有教务来源元数据)
 *   2. 压缩: raw DEFLATE (RFC 1951, BEST_COMPRESSION, nowrap = true)
 *   3. 加密: AES-128-GCM (12 字节随机 IV, 128-bit 认证标签, AAD = "sleepy-share-v1")
 *      密钥 = SHA-256("sleepy-web-share-v1-key")[0..15]
 *   4. 封装: [version=0x01] || [12-byte IV] || [ciphertext || 16-byte GCM tag]
 *   5. 文本编码: Base64URL (无 padding)
 *   6. 链接形态: https://sleepy.is-my.app/preview/#share=<token>
 */
object SleepyShareLinkCodec {

    const val SHARE_LINK_BASE_URL = "https://sleepy.is-my.app/preview/"
    const val SHARE_HASH_PREFIX = "#share="
    const val SHARE_FORMAT_VERSION: Byte = 0x01

    private const val IV_LENGTH = 12
    private const val GCM_TAG_BITS = 128
    private const val GCM_TAG_BYTES = GCM_TAG_BITS / 8
    private const val MIN_ENVELOPE_BYTES = 1 + IV_LENGTH + GCM_TAG_BYTES
    private const val MAX_COMPRESSED_BYTES = 65_536
    private const val MAX_DECOMPRESSED_BYTES = 524_288

    /** SHA-256("sleepy-web-share-v1-key")[0..15] */
    private val SHARE_KEY_BYTES = byteArrayOf(
        0x63.toByte(), 0xb5.toByte(), 0xd1.toByte(), 0x60.toByte(),
        0x6a.toByte(), 0x83.toByte(), 0xe3.toByte(), 0x01.toByte(),
        0x0a.toByte(), 0xff.toByte(), 0x2c.toByte(), 0x99.toByte(),
        0xcf.toByte(), 0x70.toByte(), 0x9b.toByte(), 0xc4.toByte(),
    )

    private val SHARE_AAD_BYTES = "sleepy-share-v1".toByteArray(Charsets.UTF_8)
    private val SHARE_KEY_SPEC = SecretKeySpec(SHARE_KEY_BYTES, "AES")
    private val SECURE_RANDOM = SecureRandom()
    private val HASH_TOKEN_REGEX = Regex("""^#/?share=([A-Za-z0-9_-]+={0,2})(?:&.*)?$""", RegexOption.IGNORE_CASE)

    /** 将课表直接编码为完整的网页预览分享链接 */
    fun encodeScheduleLink(
        tableName: String,
        startDate: String,
        maxWeek: Int,
        nodesPerDay: Int,
        timeJson: String,
        courses: List<CourseEntity>,
        periodTable: SleepyNativeExporter.PeriodTableExport? = null,
        baseUrl: String = SHARE_LINK_BASE_URL,
    ): String {
        val body = SleepyNativeExporter.exportRawBody(
            tableName = tableName,
            startDate = startDate,
            maxWeek = maxWeek,
            nodesPerDay = nodesPerDay,
            timeJson = timeJson,
            courses = courses,
            periodTable = periodTable,
        )
        return encodeLink(body, baseUrl = baseUrl)
    }

    /** 将 sleepy-v1 原始正文编码为完整网页预览分享链接 */
    fun encodeLink(
        sleepyV1Body: String,
        baseUrl: String = SHARE_LINK_BASE_URL,
        iv: ByteArray? = null,
    ): String {
        val token = encodeToken(sleepyV1Body, iv = iv)
        return "$baseUrl$SHARE_HASH_PREFIX$token"
    }

    /** 将 sleepy-v1 原始正文压缩加密为 Base64URL token */
    fun encodeToken(
        sleepyV1Body: String,
        iv: ByteArray? = null,
    ): String {
        val trimmed = sleepyV1Body.trim()
        require(trimmed.startsWith("#sleepy-v1")) { "Only #sleepy-v1 body can be encoded into a share token." }
        val compressed = deflateRaw(trimmed.toByteArray(Charsets.UTF_8))
        require(compressed.size <= MAX_COMPRESSED_BYTES) { "Schedule payload exceeds share link limit." }

        val nonce = if (iv != null) {
            require(iv.size == IV_LENGTH) { "IV length must be $IV_LENGTH bytes." }
            iv.copyOf()
        } else {
            ByteArray(IV_LENGTH).also { SECURE_RANDOM.nextBytes(it) }
        }

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SHARE_KEY_SPEC, GCMParameterSpec(GCM_TAG_BITS, nonce))
        cipher.updateAAD(SHARE_AAD_BYTES)
        val encrypted = cipher.doFinal(compressed)

        val envelope = ByteArray(1 + IV_LENGTH + encrypted.size)
        envelope[0] = SHARE_FORMAT_VERSION
        System.arraycopy(nonce, 0, envelope, 1, IV_LENGTH)
        System.arraycopy(encrypted, 0, envelope, 1 + IV_LENGTH, encrypted.size)

        return Base64.getUrlEncoder().withoutPadding().encodeToString(envelope)
    }

    /** 解密并解压 Base64URL token 为原始 sleepy-v1 正文 */
    fun decodeToken(token: String): String {
        val cleaned = token.trim()
        require(cleaned.isNotEmpty()) { "Share token is empty." }
        val envelope = Base64.getUrlDecoder().decode(cleaned)
        require(envelope.size >= MIN_ENVELOPE_BYTES) { "Share token is truncated." }
        require(envelope[0] == SHARE_FORMAT_VERSION) { "Unsupported share token version: ${envelope[0]}" }

        val nonce = envelope.copyOfRange(1, 1 + IV_LENGTH)
        val ciphertext = envelope.copyOfRange(1 + IV_LENGTH, envelope.size)
        require(ciphertext.size - GCM_TAG_BYTES <= MAX_COMPRESSED_BYTES) { "Share token exceeds size limit." }

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SHARE_KEY_SPEC, GCMParameterSpec(GCM_TAG_BITS, nonce))
        cipher.updateAAD(SHARE_AAD_BYTES)
        val compressed = cipher.doFinal(ciphertext)

        val decompressed = inflateRaw(compressed)
        val body = String(decompressed, Charsets.UTF_8)
        require(body.trimStart().startsWith("#sleepy-v1")) { "Decoded payload is not valid #sleepy-v1." }
        return body
    }

    /** 从完整链接或 hash 提取 share token */
    fun extractToken(input: String): String? {
        val trimmed = input.trim()
        val hashIdx = trimmed.indexOf('#')
        if (hashIdx < 0) return null
        val hash = trimmed.substring(hashIdx)
        return HASH_TOKEN_REGEX.matchEntire(hash)?.groupValues?.get(1)
    }

    private fun deflateRaw(input: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION, true)
        try {
            deflater.setInput(input)
            deflater.finish()
            val out = ByteArrayOutputStream(input.size)
            val buf = ByteArray(4096)
            while (!deflater.finished()) {
                val count = deflater.deflate(buf)
                if (count > 0) out.write(buf, 0, count)
            }
            return out.toByteArray()
        } finally {
            deflater.end()
        }
    }

    private fun inflateRaw(input: ByteArray): ByteArray {
        val inflater = Inflater(true)
        try {
            inflater.setInput(input)
            val out = ByteArrayOutputStream(input.size * 2)
            val buf = ByteArray(4096)
            while (!inflater.finished()) {
                val count = inflater.inflate(buf)
                if (count == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) break
                } else {
                    if (out.size() + count > MAX_DECOMPRESSED_BYTES) {
                        throw IllegalArgumentException("Decompressed payload exceeds safety limit.")
                    }
                    out.write(buf, 0, count)
                }
            }
            return out.toByteArray()
        } finally {
            inflater.end()
        }
    }
}
