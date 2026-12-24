package com.lingion.sleepy.data.parser

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset

/**
 * 外部课表文件的字节读取与解码。文件选择器与「用本应用打开」两个入口共用。
 *
 * 解码顺序: BOM 指明的编码 -> 严格 UTF-8 -> GB18030(国内 Excel 另存的 CSV 常为 GBK)。
 * 返回值不含 BOM, 解析器按行首识别格式时不会被它挡住。
 */
object ImportText {
    const val MAX_MEGABYTES = 5
    const val MAX_BYTES = MAX_MEGABYTES * 1024 * 1024

    class TooLargeException : IOException("file larger than $MAX_MEGABYTES MB")

    /** 读到上限即停, 超限抛 [TooLargeException]; 不关闭 [input]。 */
    fun read(input: InputStream): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            if (out.size() + n > MAX_BYTES) throw TooLargeException()
            out.write(buffer, 0, n)
        }
        return decode(out.toByteArray())
    }

    fun decode(bytes: ByteArray): String {
        fun startsWith(vararg bom: Int) =
            bytes.size >= bom.size && bom.indices.all { bytes[it] == bom[it].toByte() }
        fun after(offset: Int, charset: Charset) = String(bytes, offset, bytes.size - offset, charset)
        return when {
            startsWith(0xEF, 0xBB, 0xBF) -> after(3, Charsets.UTF_8)
            startsWith(0xFF, 0xFE) -> after(2, Charsets.UTF_16LE)
            startsWith(0xFE, 0xFF) -> after(2, Charsets.UTF_16BE)
            else -> strict(bytes, Charsets.UTF_8)
                ?: strict(bytes, Charset.forName("GB18030"))
                ?: after(0, Charsets.UTF_8)
        }
    }

    private fun strict(bytes: ByteArray, charset: Charset): String? = try {
        // newDecoder 默认对非法字节报错而不是替换
        charset.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
    } catch (_: CharacterCodingException) {
        null
    }
}
