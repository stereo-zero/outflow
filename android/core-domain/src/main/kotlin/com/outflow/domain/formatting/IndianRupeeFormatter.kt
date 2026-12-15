package com.outflow.domain.formatting

object IndianRupeeFormatter {
    const val MASKED_DISPLAY = "₹ ••••••"

    fun formatPaise(
        paise: Long,
        showPaiseIfNonZero: Boolean = true,
        masked: Boolean = false
    ): String {
        if (masked) return MASKED_DISPLAY

        val negative = paise < 0L
        val absPaise = if (paise == Long.MIN_VALUE) Long.MAX_VALUE else if (negative) -paise else paise
        val rupees = absPaise / 100L
        val remPaise = (absPaise % 100L).toInt()

        val groupedRupees = formatIndianGrouping(rupees)
        val prefix = if (negative) "-₹" else "₹"
        val paiseSuffix = if (showPaiseIfNonZero && remPaise != 0) {
            ".${remPaise.toString().padStart(2, '0')}"
        } else {
            ""
        }
        return "$prefix$groupedRupees$paiseSuffix"
    }

    private fun formatIndianGrouping(value: Long): String {
        val digits = value.toString()
        if (digits.length <= 3) return digits

        val lastThree = digits.substring(digits.length - 3)
        val remaining = digits.substring(0, digits.length - 3)
        val sb = StringBuilder(digits.length + digits.length / 2)

        val firstGroupLen = if (remaining.length % 2 == 0) 2 else 1
        sb.append(remaining, 0, firstGroupLen)
        var i = firstGroupLen
        while (i < remaining.length) {
            sb.append(',')
            sb.append(remaining, i, i + 2)
            i += 2
        }
        sb.append(',')
        sb.append(lastThree)
        return sb.toString()
    }
}
