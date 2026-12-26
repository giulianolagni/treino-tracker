package com.giuliano.treinotracker.wear.ui

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/** Formatação em PT-BR, independente do idioma do relógio. */
object WearFormat {
    private val locale: Locale = Locale.forLanguageTag("pt-BR")

    /** Ex.: `32,5`. */
    fun weight(value: Double): String =
        DecimalFormat("#,##0.##", DecimalFormatSymbols(locale)).format(value)

    /** Contagem regressiva, ex.: `01:30`. */
    fun countdown(seconds: Int): String = "%02d:%02d".format(locale, seconds / 60, seconds % 60)
}
