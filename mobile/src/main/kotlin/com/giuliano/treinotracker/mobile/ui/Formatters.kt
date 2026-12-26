package com.giuliano.treinotracker.mobile.ui

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Formatação em PT-BR, independente do idioma do aparelho. */
object Formatters {
    private val locale: Locale = Locale.forLanguageTag("pt-BR")

    /** Ex.: `32,5` ou `1.250`. */
    fun number(value: Double): String =
        DecimalFormat("#,##0.##", DecimalFormatSymbols(locale)).format(value)

    fun date(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        DateTimeFormatter.ofPattern("EEE, d 'de' MMM", locale)
            .format(Instant.ofEpochMilli(epochMs).atZone(zone))

    /** Data curta para eixos, ex.: `05/03`. */
    fun shortDate(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        DateTimeFormatter.ofPattern("dd/MM", locale)
            .format(Instant.ofEpochMilli(epochMs).atZone(zone))

    /** Ex.: `05/03/2026 às 18:30`. */
    fun dateTime(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm", locale)
            .format(Instant.ofEpochMilli(epochMs).atZone(zone))

    fun duration(durationMs: Long): String {
        val minutes = durationMs.coerceAtLeast(0) / 60_000
        return if (minutes < 60) {
            "$minutes min"
        } else {
            "%d h %02d min".format(locale, minutes / 60, minutes % 60)
        }
    }

    /** Contagem regressiva, ex.: `1:30`. */
    fun countdown(seconds: Int): String = "%d:%02d".format(locale, seconds / 60, seconds % 60)

    /** Variação com sinal, ex.: `+4,2%`. */
    fun percent(value: Double): String =
        DecimalFormat("+#,##0.#;-#,##0.#", DecimalFormatSymbols(locale)).format(value) + "%"
}
