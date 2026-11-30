package com.jarvis.assistant

import android.content.Context
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * First independent JARVIS reasoning layer.
 *
 * This is a deterministic intent + retrieval engine, not a trained language model.
 * It can answer from the app's own library and saved knowledge without downloading
 * any external model. Free-form generation is a later milestone.
 */
object JarvisCore {
    const val VERSION = "1.6"

    /**
     * Normaliza escritura informal frecuente antes de detectar intenciones y buscar
     * recuerdos. No reescribe el mensaje visible ni inventa palabras cuando hay duda.
     */
    private fun normalizeForIntent(input: String): String = JarvisLocalLanguageEngine.normalize(input)

    fun respond(
        context: Context,
        message: String,
        recentConversation: String = "",
        webPages: List<JarvisResearchPage> = emptyList(),
        memoryContext: String = ""
    ): String {
        val query = message.trim()
        if (query.isBlank()) return "Te escucho. Escribe qué necesitas y lo revisamos."

        val normalized = normalizeForIntent(query)
        val intent = JarvisLocalIntentEngine.classify(query)
        val contextualQuery = JarvisConversationContext.expandFollowUp(query, recentConversation)
        val understanding = JarvisQuestionUnderstandingEngine.analyze(contextualQuery)
        val retrievalQuery = understanding.searchQuery.ifBlank { contextualQuery }
        val normalizedContextualQuery = normalizeForIntent(retrievalQuery)

        if (Regex("^(hola|holaa+|buenos dias|buenas tardes|buenas noches|hey|que tal)( jarvis)?$").matches(normalized)) {
            return "Hola. Soy JARVIS. Mi núcleo local de reglas y búsqueda está activo. La conversación generativa todavía no está conectada. ¿Qué hacemos?"
        }
        if (normalized.contains("como te llamas") || normalized == "quien eres") {
            return "Soy JARVIS, el asistente de este dispositivo. Tengo un núcleo local de reglas y recuperación de información; todavía no cuento con un modelo generativo para conversar libremente."
        }
        if (normalized.contains("que puedes hacer") || normalized.contains("tus funciones") || normalized == "ayuda") {
            return "Puedo consultar la Biblioteca y los conocimientos guardados, buscar información en fuentes web disponibles, conservar aprendizajes y ayudarte con las herramientas integradas. No tengo todavía un modelo generativo conectado."
        }
        if (normalized.contains("que hora es") || normalized.contains("fecha de hoy") || normalized.contains("que dia es")) {
            val now = LocalDateTime.now()
            return "Según la hora de este dispositivo, son las " +
                now.format(DateTimeFormatter.ofPattern("HH:mm", Locale("es", "PE"))) +
                " del " + now.format(DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale("es", "PE"))) + "."
        }
        if (normalized in setOf("gracias", "muchas gracias", "ok gracias", "vale gracias")) {
            return "De nada. Seguiré organizando y recuperando la información que guardemos en JARVIS."
        }

        if (intent == JarvisIntent.CALCULATION) {
            return JarvisLocalReasoningEngine.calculate(query)
                ?: "Puedo resolver operaciones aritméticas básicas. Revisa que la expresión esté escrita con números y operadores claros."
        }

        val profileAnswer = runCatching {
            KnowledgeLibrary.answerQuestion(context, retrievalQuery)
                .takeIf { !it.isNullOrBlank() }
                ?: KnowledgeLibrary.answerQuestion(context, normalizedContextualQuery)
        }.getOrNull()
        if (!profileAnswer.isNullOrBlank()) {
            val presented = JarvisAnswerPresentationEngine.present(understanding.type, profileAnswer)
            return "Encontré esto en la información guardada en JARVIS:\n\n$presented"
        }

        val queryTerms = normalizedContextualQuery.split(" ").filter { it.length >= 3 }.toSet()
        if (queryTerms.isNotEmpty() && memoryContext.isNotBlank()) {
            val memoryMatches = memoryContext.lineSequence()
                .filter { it.isNotBlank() }
                .map { line ->
                    val lineTerms = line.lowercase(Locale.ROOT)
                        .replace(Regex("[^\\p{L}\\p{N} ]"), " ")
                        .split(Regex("\\s+"))
                        .filter { it.length >= 3 }
                        .toSet()
                    line to queryTerms.intersect(lineTerms).size
                }
                .filter { it.second >= 2 }
                .sortedByDescending { it.second }
                .take(3)
            if (memoryMatches.any()) {
                val answer = "Encontré recuerdos relacionados en la memoria local:\n\n" +
                    memoryMatches.joinToString("\n") { "• " + it.first.trim() }
                return JarvisAnswerPresentationEngine.present(understanding.type, answer)
            }
        }

        if (webPages.isNotEmpty()) {
            val sources = webPages.take(4).joinToString("\n\n") { page ->
                "• ${page.title}\n${page.extractedText.take(1100)}\nFuente: ${page.url}"
            }
            return "Encontré información en las fuentes web disponibles. Este es un resumen de los resultados; todavía no equivale a una respuesta generada por un modelo de lenguaje:\n\n$sources"
        }

        val learned = runCatching { JarvisLearningEngine.search(context, retrievalQuery, 4) }.getOrDefault(emptyList())
        if (learned.isNotEmpty()) {
            val answer = "Consulté los conocimientos guardados y encontré información relacionada:\n\n" +
                learned.joinToString("\n\n") { match ->
                    "• ${match.record.title}\n${match.excerpt}" +
                        if (match.record.sourceUrl.isNotBlank()) "\nFuente: ${match.record.sourceUrl}" else ""
                }
            return JarvisAnswerPresentationEngine.present(understanding.type, answer)
        }

        val docs = runCatching { KnowledgeLibrary.search(context, retrievalQuery, 4) }.getOrDefault(emptyList())
        if (docs.isNotEmpty()) {
            val answer = "Encontré fragmentos relacionados en tu Biblioteca:\n\n" +
                docs.joinToString("\n\n") { "• ${it.document.name}\n${it.excerpt}" }
            return JarvisAnswerPresentationEngine.present(understanding.type, answer)
        }

        val continuity = recentConversation.lineSequence().filter { it.isNotBlank() }.toList().takeLast(2).joinToString(" ")
        val fallbackVariants = listOf(
            "No encontré todavía información suficiente para responder con seguridad. Puedo revisar lo que hay en tu memoria y Biblioteca, pero mi núcleo aún no es un modelo generativo libre.",
            "Por ahora no tengo una respuesta fiable. Prefiero decírtelo antes que inventar: mi sistema recupera datos guardados, aunque todavía no conversa con la flexibilidad de un modelo generativo.",
            "Revisé la información local disponible y no apareció una respuesta clara. Todavía estoy limitado a reglas y recuperación de datos, no a generar cualquier conversación."
        )
        return buildString {
            append(fallbackVariants[(normalized.hashCode().ushr(1)) % fallbackVariants.size])
            if (continuity.isNotBlank()) append("\n\nComo contexto, veníamos hablando de: ").append(continuity.take(240))
            append("\n\nSi quieres, puedo buscar ese tema en Internet o guardar información para consultarla después.")
        }
    }
}
