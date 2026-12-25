package com.sift.gallery.utils

import java.text.DecimalFormat
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object FormatUtils {
    private val oneDecimal = ThreadLocal.withInitial { DecimalFormat("0.#") }
    private val twoDecimals = ThreadLocal.withInitial { DecimalFormat("0.##") }

    @Volatile
    private var cachedLocale: Locale? = null
    @Volatile
    private var cachedDateTimeFormatter: DateTimeFormatter? = null
    @Volatile
    private var cachedShortDateFormatter: DateTimeFormatter? = null
    @Volatile
    private var cachedMonthFormatter: DateTimeFormatter? = null

    private fun ensureFormatters(): Triple<DateTimeFormatter, DateTimeFormatter, DateTimeFormatter> {
        val locale = Locale.getDefault()
        if (locale != cachedLocale ||
            cachedDateTimeFormatter == null ||
            cachedShortDateFormatter == null ||
            cachedMonthFormatter == null
        ) {
            cachedLocale = locale
            cachedDateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", locale)
            cachedShortDateFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", locale)
            cachedMonthFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", locale)
        }
        return Triple(cachedDateTimeFormatter!!, cachedShortDateFormatter!!, cachedMonthFormatter!!)
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        val fmt = oneDecimal.get() ?: DecimalFormat("0.#")
        return when {
            bytes >= gb -> "${fmt.format(bytes / gb)} GB"
            bytes >= mb -> "${fmt.format(bytes / mb)} MB"
            bytes >= kb -> "${fmt.format(bytes / kb)} KB"
            else -> "$bytes B"
        }
    }

    /**
     * Exact-feeling file size formatter for the swipe preview header/info line:
     * e.g., `48 B`, `845 KB`, `3.42 MB`, `128.6 MB`, `1.24 GB`.
     * Returns "Size unavailable" when metadata is missing (`< 0L`).
     */
    fun formatFileSizeDisplay(bytes: Long): String {
        if (bytes < 0L) return "Size unavailable"
        if (bytes == 0L) return "0 B"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        val one = oneDecimal.get() ?: DecimalFormat("0.#")
        val two = twoDecimals.get() ?: DecimalFormat("0.##")
        return when {
            bytes >= gb -> "${two.format(bytes / gb)} GB"
            bytes >= 100.0 * mb -> "${one.format(bytes / mb)} MB"
            bytes >= mb -> "${two.format(bytes / mb)} MB"
            bytes >= 100.0 * kb -> "${Math.round(bytes / kb)} KB"
            bytes >= kb -> "${one.format(bytes / kb)} KB"
            else -> "$bytes B"
        }
    }

    fun formatDuration(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.getDefault(), "%d:%02d", minutes, seconds)
        }
    }

    fun formatDateTime(epochMs: Long): String {
        if (epochMs <= 0L) return "Unknown date"
        val zdt = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault())
        return ensureFormatters().first.format(zdt)
    }

    fun formatShortDate(epochMs: Long): String {
        if (epochMs <= 0L) return "Unknown"
        val zdt = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault())
        return ensureFormatters().second.format(zdt)
    }

    fun formatYearMonth(yearMonth: String): String {
        return runCatching {
            val ym = YearMonth.parse(yearMonth)
            ensureFormatters().third.format(ym.atDay(1))
        }.getOrDefault(yearMonth)
    }

    fun formatMegapixels(width: Int, height: Int): String? {
        if (width <= 0 || height <= 0) return null
        val mp = (width.toLong() * height.toLong()) / 1_000_000.0
        if (mp < 0.1) return null
        val fmt = oneDecimal.get() ?: DecimalFormat("0.#")
        return "${fmt.format(mp)} MP"
    }

    fun formatCount(count: Int, singular: String, plural: String = "${singular}s"): String {
        val word = if (count == 1) singular else plural
        return "$count $word"
    }

    fun dayEpochNow(): Long = LocalDate.now().toEpochDay()

    fun yearMonthFromMillis(epochMs: Long): String {
        val date = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate()
        return YearMonth.from(date).toString()
    }
}
