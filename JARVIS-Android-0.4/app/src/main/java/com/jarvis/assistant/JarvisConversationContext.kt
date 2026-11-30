package com.jarvis.assistant

/**
 * Resuelve referencias breves del usuario usando el historial reciente local.
 * Ejemplo: después de preguntar "¿Qué es la fotosíntesis?", "explícamelo mejor"
 * se convierte en una búsqueda combinada, sin cambiar el mensaje que se muestra.
 */
object JarvisConversationContext {
    private val followUpPatterns = listOf(
        "y eso", "y ese", "y esa", "explica eso", "explicame eso",
        "explicalo", "explicala", "dime mas", "cuentame mas", "amplia",
        "mas informacion", "como asi", "por que eso", "y como funciona",
        "que significa eso", "a que te refieres", "continua", "sigue"
    )

    fun expandFollowUp(message: String, recentConversation: String): String {
        val current = JarvisLocalLanguageEngine.normalize(message)
        if (current.isBlank()) return message
        val isFollowUp = followUpPatterns.any { current == it || current.startsWith("$it ") } ||
            current.split(" ").size <= 4 && listOf("y", "eso", "ese", "esa", "mas", "continua", "sigue").any { current.startsWith("$it ") || current == it }
        if (!isFollowUp || recentConversation.isBlank()) return message

        val previousUserMessage = recentConversation.lineSequence()
            .map { it.trim() }
            .lastOrNull { it.startsWith("TÚ:", ignoreCase = true) || it.startsWith("TU:", ignoreCase = true) }
            ?.substringAfter(":")?.trim().orEmpty()
        val previousAssistantMessage = recentConversation.lineSequence()
            .map { it.trim() }
            .lastOrNull { it.startsWith("JARVIS:", ignoreCase = true) }
            ?.substringAfter(":")?.trim().orEmpty()
        val anchor = previousUserMessage.ifBlank { previousAssistantMessage.take(180) }
        return if (anchor.isBlank()) message else "$anchor. Seguimiento: $message"
    }
}
