package com.example.util

import android.graphics.Bitmap
import android.graphics.Color
import java.nio.charset.StandardCharsets

/**
 * Pure Kotlin offline QR Code Generator (ISO/IEC 18004, Byte Mode, ECC Level L, Versions 1..12).
 * Supports payloads up to 367 UTF-8 bytes so Main & Linked Device pairing barcodes never fail on
 * long business names, tokens, or sync IDs.
 */
object QrCodeGenerator {

    private data class VersionSpec(
        val version: Int,
        val size: Int,
        val totalDataCodewords: Int,
        val eccCodewordsPerBlock: Int,
        val group1Blocks: Int,
        val group1DataCodewords: Int,
        val group2Blocks: Int,
        val group2DataCodewords: Int,
        val alignmentCenters: IntArray
    ) {
        val totalBlocks: Int get() = group1Blocks + group2Blocks
    }

    // Verified ISO/IEC 18004 Table 7 & Table 9 for Error Correction Level L, Versions 1..12
    private val SPECS = listOf(
        VersionSpec(1, 21, 19, 7, 1, 19, 0, 0, intArrayOf()),
        VersionSpec(2, 25, 34, 10, 1, 34, 0, 0, intArrayOf(6, 18)),
        VersionSpec(3, 29, 55, 15, 1, 55, 0, 0, intArrayOf(6, 22)),
        VersionSpec(4, 33, 80, 20, 1, 80, 0, 0, intArrayOf(6, 26)),
        VersionSpec(5, 37, 108, 26, 1, 108, 0, 0, intArrayOf(6, 30)),
        VersionSpec(6, 41, 136, 18, 2, 68, 0, 0, intArrayOf(6, 34)),
        VersionSpec(7, 45, 156, 20, 2, 78, 0, 0, intArrayOf(6, 22, 38)),
        VersionSpec(8, 49, 194, 24, 2, 97, 0, 0, intArrayOf(6, 24, 42)),
        VersionSpec(9, 53, 232, 30, 2, 116, 0, 0, intArrayOf(6, 26, 46)),
        VersionSpec(10, 57, 274, 18, 2, 68, 2, 69, intArrayOf(6, 28, 50)),
        VersionSpec(11, 61, 324, 20, 4, 81, 0, 0, intArrayOf(6, 30, 54)),
        VersionSpec(12, 65, 370, 24, 2, 92, 2, 93, intArrayOf(6, 32, 58))
    )

    fun generateQrBitmap(content: String, sizePx: Int = 560): Bitmap? {
        if (content.isBlank()) return null
        return try {
            val payloadBytes = content.toByteArray(StandardCharsets.UTF_8)
            // Byte mode overhead: V1..V9 uses 4-bit mode + 8-bit length (2 bytes total),
            // V10..V12 uses 4-bit mode + 16-bit length (3 bytes total).
            val spec = SPECS.firstOrNull { candidate ->
                val headerBytes = if (candidate.version >= 10) 3 else 2
                payloadBytes.size + headerBytes <= candidate.totalDataCodewords
            } ?: return null

            val dataCodewords = encodeDataCodewords(payloadBytes, spec)
            val allCodewords = interleaveAndAddEcc(dataCodewords, spec)

            val n = spec.size
            val modules = Array(n) { BooleanArray(n) }
            val isFunction = Array(n) { BooleanArray(n) }

            drawFunctionPatterns(spec, modules, isFunction)
            drawCodewords(allCodewords, modules, isFunction, n)

            // Evaluate masks 0..7 and pick lowest penalty
            var bestMask = 0
            var bestPenalty = Int.MAX_VALUE
            for (mask in 0..7) {
                val candidate = applyMaskClone(modules, isFunction, n, mask)
                drawFormatBits(candidate, n, mask)
                val penalty = computePenalty(candidate, n)
                if (penalty < bestPenalty) {
                    bestPenalty = penalty
                    bestMask = mask
                }
            }

            val finalMatrix = applyMaskClone(modules, isFunction, n, bestMask)
            drawFormatBits(finalMatrix, n, bestMask)

            renderBitmap(finalMatrix, n, sizePx)
        } catch (_: Exception) {
            null
        }
    }

    private fun encodeDataCodewords(payload: ByteArray, spec: VersionSpec): IntArray {
        val capacityBytes = spec.totalDataCodewords
        val bits = ArrayList<Int>(capacityBytes * 8)
        // Mode indicator: 0100 (Byte mode)
        appendBits(bits, 0b0100, 4)
        // Character count indicator: 8 bits for Versions 1..9, 16 bits for Versions 10..26
        val countBits = if (spec.version >= 10) 16 else 8
        appendBits(bits, payload.size, countBits)
        for (b in payload) {
            appendBits(bits, b.toInt() and 0xFF, 8)
        }
        val capacityBits = capacityBytes * 8
        val terminatorLen = minOf(4, capacityBits - bits.size)
        if (terminatorLen > 0) {
            appendBits(bits, 0, terminatorLen)
        }
        while (bits.size % 8 != 0) bits.add(0)

        val result = IntArray(capacityBytes)
        var idx = 0
        var i = 0
        while (i + 7 < bits.size && idx < capacityBytes) {
            var byteVal = 0
            for (bit in 0 until 8) {
                byteVal = (byteVal shl 1) or bits[i + bit]
            }
            result[idx++] = byteVal
            i += 8
        }
        val padBytes = intArrayOf(0xEC, 0x11)
        var padIdx = 0
        while (idx < capacityBytes) {
            result[idx++] = padBytes[padIdx % 2]
            padIdx++
        }
        return result
    }

    private fun appendBits(out: MutableList<Int>, value: Int, len: Int) {
        for (shift in len - 1 downTo 0) {
            out.add((value ushr shift) and 1)
        }
    }

    private fun interleaveAndAddEcc(data: IntArray, spec: VersionSpec): IntArray {
        val blocks = ArrayList<IntArray>(spec.totalBlocks)
        var offset = 0
        repeat(spec.group1Blocks) {
            blocks.add(data.copyOfRange(offset, offset + spec.group1DataCodewords))
            offset += spec.group1DataCodewords
        }
        repeat(spec.group2Blocks) {
            blocks.add(data.copyOfRange(offset, offset + spec.group2DataCodewords))
            offset += spec.group2DataCodewords
        }

        val eccDivisor = reedSolomonComputeDivisor(spec.eccCodewordsPerBlock)
        val eccBlocks = Array(blocks.size) { b ->
            reedSolomonComputeRemainder(blocks[b], eccDivisor)
        }

        val maxDataLen = maxOf(spec.group1DataCodewords, spec.group2DataCodewords)
        val out = ArrayList<Int>(spec.totalDataCodewords + blocks.size * spec.eccCodewordsPerBlock)
        for (i in 0 until maxDataLen) {
            for (b in blocks.indices) {
                if (i < blocks[b].size) {
                    out.add(blocks[b][i])
                }
            }
        }
        for (i in 0 until spec.eccCodewordsPerBlock) {
            for (b in eccBlocks.indices) {
                out.add(eccBlocks[b][i])
            }
        }
        return out.toIntArray()
    }

    private fun reedSolomonMultiply(x: Int, y: Int): Int {
        var z = 0
        for (i in 7 downTo 0) {
            z = (z shl 1) xor ((z ushr 7) * 0x11D)
            z = z xor (((y ushr i) and 1) * x)
        }
        return z
    }

    private fun reedSolomonComputeDivisor(degree: Int): IntArray {
        val result = IntArray(degree)
        result[degree - 1] = 1
        var root = 1
        for (i in 0 until degree) {
            for (j in 0 until degree) {
                result[j] = reedSolomonMultiply(result[j], root)
                if (j + 1 < degree) result[j] = result[j] xor result[j + 1]
            }
            root = reedSolomonMultiply(root, 0x02)
        }
        return result
    }

    private fun reedSolomonComputeRemainder(data: IntArray, divisor: IntArray): IntArray {
        val result = IntArray(divisor.size)
        for (b in data) {
            val factor = b xor result[0]
            System.arraycopy(result, 1, result, 0, result.size - 1)
            result[result.size - 1] = 0
            for (i in divisor.indices) {
                result[i] = result[i] xor reedSolomonMultiply(divisor[i], factor)
            }
        }
        return result
    }

    private fun drawFunctionPatterns(spec: VersionSpec, m: Array<BooleanArray>, f: Array<BooleanArray>) {
        val n = spec.size
        // Timing patterns
        for (i in 0 until n) {
            setFn(m, f, 6, i, i % 2 == 0)
            setFn(m, f, i, 6, i % 2 == 0)
        }
        // Finder patterns
        drawFinderPattern(m, f, n, 3, 3)
        drawFinderPattern(m, f, n, n - 4, 3)
        drawFinderPattern(m, f, n, 3, n - 4)

        // Alignment patterns
        val centers = spec.alignmentCenters
        for (i in centers.indices) {
            for (j in centers.indices) {
                if ((i == 0 && j == 0) || (i == 0 && j == centers.lastIndex) || (i == centers.lastIndex && j == 0)) {
                    continue
                }
                drawAlignmentPattern(m, f, centers[i], centers[j])
            }
        }

        // Version information (Versions 7 and above)
        if (spec.version >= 7) {
            drawVersionBits(spec.version, m, f, n)
        }

        // Format info placeholders + Dark module
        for (i in 0..5) {
            setFn(m, f, 8, i, false)
            setFn(m, f, i, 8, false)
            setFn(m, f, n - 1 - i, 8, false)
            setFn(m, f, 8, n - 1 - i, false)
        }
        setFn(m, f, 8, 7, false)
        setFn(m, f, 8, 8, false)
        setFn(m, f, 7, 8, false)
        setFn(m, f, 8, n - 7, false)
        setFn(m, f, 8, n - 8, true) // Always dark module (row n - 8, col 8 => x=8, y=n-8)
        setFn(m, f, n - 7, 8, false)
    }

    private fun drawVersionBits(version: Int, m: Array<BooleanArray>, f: Array<BooleanArray>, n: Int) {
        var rem = version
        repeat(12) {
            rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25)
        }
        val bits = (version shl 12) or rem
        for (i in 0 until 18) {
            val dark = ((bits ushr i) and 1) != 0
            val a = n - 11 + (i % 3)
            val b = i / 3
            setFn(m, f, a, b, dark)
            setFn(m, f, b, a, dark)
        }
    }

    private fun drawFinderPattern(m: Array<BooleanArray>, f: Array<BooleanArray>, n: Int, cx: Int, cy: Int) {
        for (dy in -4..4) {
            for (dx in -4..4) {
                val x = cx + dx
                val y = cy + dy
                if (x in 0 until n && y in 0 until n) {
                    val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                    setFn(m, f, x, y, dist != 2 && dist != 4)
                }
            }
        }
    }

    private fun drawAlignmentPattern(m: Array<BooleanArray>, f: Array<BooleanArray>, cx: Int, cy: Int) {
        for (dy in -2..2) {
            for (dx in -2..2) {
                val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                setFn(m, f, cx + dx, cy + dy, dist != 1)
            }
        }
    }

    private fun setFn(m: Array<BooleanArray>, f: Array<BooleanArray>, x: Int, y: Int, dark: Boolean) {
        m[y][x] = dark
        f[y][x] = true
    }

    private fun drawCodewords(data: IntArray, m: Array<BooleanArray>, f: Array<BooleanArray>, n: Int) {
        var i = 0
        val totalBits = data.size * 8
        var right = n - 1
        while (right >= 1) {
            if (right == 6) right = 5
            for (vert in 0 until n) {
                for (j in 0 until 2) {
                    val x = right - j
                    val upward = ((right + 1) and 2) == 0
                    val y = if (upward) n - 1 - vert else vert
                    if (!f[y][x] && i < totalBits) {
                        val cw = data[i ushr 3]
                        val bit = (cw ushr (7 - (i and 7))) and 1
                        m[y][x] = (bit != 0)
                        i++
                    }
                }
            }
            right -= 2
        }
    }

    private fun applyMaskClone(m: Array<BooleanArray>, f: Array<BooleanArray>, n: Int, mask: Int): Array<BooleanArray> {
        return Array(n) { y ->
            BooleanArray(n) { x ->
                val invert = !f[y][x] && when (mask) {
                    0 -> (x + y) % 2 == 0
                    1 -> y % 2 == 0
                    2 -> x % 3 == 0
                    3 -> (x + y) % 3 == 0
                    4 -> (x / 3 + y / 2) % 2 == 0
                    5 -> (x * y) % 2 + (x * y) % 3 == 0
                    6 -> ((x * y) % 2 + (x * y) % 3) % 2 == 0
                    7 -> ((x + y) % 2 + (x * y) % 3) % 2 == 0
                    else -> false
                }
                m[y][x] xor invert
            }
        }
    }

    private fun drawFormatBits(m: Array<BooleanArray>, n: Int, mask: Int) {
        // ECC Level L format bits = 01
        val data = (0b01 shl 3) or mask
        var rem = data
        repeat(10) { rem = (rem shl 1) xor ((rem ushr 9) * 0x537) }
        val bits = ((data shl 10) or rem) xor 0x5412

        for (i in 0..5) m[8][i] = ((bits ushr i) and 1) != 0
        m[8][7] = ((bits ushr 6) and 1) != 0
        m[8][8] = ((bits ushr 7) and 1) != 0
        m[7][8] = ((bits ushr 8) and 1) != 0
        for (i in 9..14) m[14 - i][8] = ((bits ushr i) and 1) != 0

        for (i in 0..7) m[n - 1 - i][8] = ((bits ushr i) and 1) != 0
        for (i in 8..14) m[8][n - 15 + i] = ((bits ushr i) and 1) != 0
        m[n - 8][8] = true
    }

    private fun computePenalty(m: Array<BooleanArray>, n: Int): Int {
        var result = 0
        // Horizontal and vertical runs >= 5
        for (y in 0 until n) {
            var runColor = false
            var runLen = 0
            for (x in 0 until n) {
                if (m[y][x] == runColor) {
                    runLen++
                    if (runLen == 5) result += 3 else if (runLen > 5) result += 1
                } else {
                    runColor = m[y][x]
                    runLen = 1
                }
            }
        }
        for (x in 0 until n) {
            var runColor = false
            var runLen = 0
            for (y in 0 until n) {
                if (m[y][x] == runColor) {
                    runLen++
                    if (runLen == 5) result += 3 else if (runLen > 5) result += 1
                } else {
                    runColor = m[y][x]
                    runLen = 1
                }
            }
        }
        // 2x2 blocks
        for (y in 0 until n - 1) {
            for (x in 0 until n - 1) {
                val c = m[y][x]
                if (c == m[y][x + 1] && c == m[y + 1][x] && c == m[y + 1][x + 1]) {
                    result += 3
                }
            }
        }
        return result
    }

    private fun renderBitmap(matrix: Array<BooleanArray>, n: Int, sizePx: Int): Bitmap {
        val border = 3
        val totalModules = n + border * 2
        val scale = maxOf(1, sizePx / totalModules)
        val imgSize = totalModules * scale
        val pixels = IntArray(imgSize * imgSize)
        val navyDark = Color.rgb(15, 23, 42)
        for (y in 0 until imgSize) {
            val my = y / scale - border
            for (x in 0 until imgSize) {
                val mx = x / scale - border
                val isDark = mx in 0 until n && my in 0 until n && matrix[my][mx]
                pixels[y * imgSize + x] = if (isDark) navyDark else Color.WHITE
            }
        }
        return Bitmap.createBitmap(pixels, imgSize, imgSize, Bitmap.Config.ARGB_8888)
    }
}
