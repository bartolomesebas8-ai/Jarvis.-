package com.jarvis.assistant

/**
 * Clasificador local y determinista de intenciones.
 * No envía mensajes a servicios externos ni ejecuta acciones del dispositivo.
 */
enum class JarvisIntent {
    GREETING, IDENTITY, HELP, TIME, GRATITUDE, CALCULATION,
    MEMORY_QUERY, FOLLOW_UP, WEB_RESEARCH, GENERAL
}

object JarvisLocalIntentEngine {
    fun classify(message: String): JarvisIntent {
        if (JarvisLocalReasoningEngine.looksLikeCalculation(message)) return JarvisIntent.CALCULATION\n        val text = JarvisLocalLanguageEngine.normalize(message)
        if (text.isBlank()) return JarvisIntent.GENERAL
        if (Regex("^(hola|holaa+|buenos dias|buenas tardes|buenas noches|hey|que tal)( jarvis)?$").matches(text)) return JarvisIntent.GREETING
        if (text.contains("como te llamas") || text == "quien eres") return JarvisIntent.IDENTITY
        if (text.contains("que puedes hacer") || text.contains("tus funciones") || text == "ayuda") return JarvisIntent.HELP
        if (text.contains("que hora es") || text.contains("fecha de hoy") || text.contains("que dia es")) return JarvisIntent.TIME
        if (text in setOf("gracias", "muchas gracias", "ok gracias", "vale gracias")) return JarvisIntent.GRATITUDE
        if (JarvisLocalReasoningEngine.looksLikeCalculation(text)) return JarvisIntent.CALCULATION
        if (listOf("recuerdas", "recuerdame", "que sabes de mi", "que te dije", "en mi memoria", "lo que guarde").any { text.contains(it) }) return JarvisIntent.MEMORY_QUERY
        if (listOf("busca en internet", "busca en la web", "investiga en internet", "noticias de", "informacion actual").any { text.contains(it) }) return JarvisIntent.WEB_RESEARCH
        if (listOf("y eso", "explica eso", "explicame eso", "dime mas", "cuentame mas", "continua", "sigue").any { text == it || text.startsWith("$it ") }) return JarvisIntent.FOLLOW_UP
        return JarvisIntent.GENERAL
    }
}
