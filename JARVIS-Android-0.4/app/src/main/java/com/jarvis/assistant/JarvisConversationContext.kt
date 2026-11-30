package com.jarvis.assistant

/**
 * Resuelve referencias breves del usuario usando el historial reciente local.
 * Amplía peticiones de explicación, repetición y ejemplos sin alterar el mensaje visible.
 */
object JarvisConversationContext {
    private val followUpPatterns = listOf(
        "y eso", "y ese", "y esa", "y el", "y la",
        "explica eso", "explicame eso", "explicalo", "explicala",
        "explicamelo", "explicamela", "explicalo mejor", "explicame mejor",
        "dime mas", "cuentame mas", "amplia", "amplia eso",
        "mas informacion", "como asi", "por que eso", "y como funciona",
        "que significa eso", "a que te refieres", "continua", "sigue",
        "no entendi", "no lo entendi", "no entiendo", "puedes repetir",
        "repite eso", "otra vez", "hazlo mas sencillo", "mas sencillo",
        "en palabras simples", "pon un ejemplo", "dame un ejemplo",
        "otro ejemplo", "profundiza", "desarrolla mas"
    )

    fun isFollowUp(message: String): Boolean {
        val current = JarvisLocalLanguageEngine.normalize(message)
        if (current.isBlank()) return false
        return followUpPatterns.any { current == it || current.startsWith("$it ") } ||
            (current.split(" ").size <= 4 &&
                listOf("y", "eso", "ese", "esa", "mas", "continua", "sigue").any {
                    current.startsWith("$it ") || current == it
                })
    }

    fun expandFollowUp(message: String, recentConversation: String): String {
        if (!isFollowUp(message) || recentConversation.isBlank()) return message

        val lines = recentConversation.lineSequence().map { it.trim() }.filter { it.isNotBlank() }.toList()
        val previousUserMessage = lines.lastOrNull {
            it.startsWith("TÚ:", ignoreCase = true) || it.startsWith("TU:", ignoreCase = true)
        }?.substringAfter(":")?.trim().orEmpty()
        val previousAssistantMessage = lines.lastOrNull {
            it.startsWith("JARVIS:", ignoreCase = true)
        }?.substringAfter(":")?.trim().orEmpty()

        val anchor = previousUserMessage.ifBlank { previousAssistantMessage.take(180) }
            .trim().trimEnd('.', '?', '!', ' ', ':')
        return if (anchor.isBlank()) message else "$anchor. Seguimiento: $message"
    }
}
