package com.example.scamcallmonitor.media

/** Interpolate only the half-samples that the 8 kHz file reader duplicates.
 * The original sample clock and the fallback's training input stay intact. */
internal object NarrowBand {
    // Odd taps of a symmetric 41-tap half-band sinc with Kaiser beta 10.
    // Each side sums to 16384 in Q15, for unity gain at DC.
    private val taps = intArrayOf(20613, -6246, 3088, -1637, 843, -400, 168, -58, 15, -2)

    fun interpolate(input: ShortArray, start: Int, count: Int): ShortArray {
        require(start >= 0 && count >= 2 && start <= input.size - count && (start or count) % 2 == 0)
        val last = start + count - 2
        val result = ShortArray(count)
        for (i in start..last step 2) {
            var sum = 0L
            for (k in taps.indices) {
                // Extend the end samples at each chunk boundary. Do not mix across a cut.
                val pair = input[maxOf(start, i - 2 * k)] + input[minOf(last, i + 2 * k + 2)]
                sum += pair.toLong() * taps[k]
            }
            result[i - start] = input[i]
            result[i - start + 1] = ((sum + 16384) shr 15).coerceIn(-32768L, 32767L).toShort()
        }
        return result
    }
}
