package com.giuliano.treinotracker.shared

/**
 * Treino sugerido: o do dia informado ou, sem treino nele, o próximo da semana. Fichas inativas não
 * entram.
 */
fun List<WorkoutDay>.suggestedFor(dayOfWeek: Int): WorkoutDay? =
    filter { it.isActive }.minByOrNull { (it.dayOfWeek - dayOfWeek + 7) % 7 }
