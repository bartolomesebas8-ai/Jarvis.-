package com.jarvis.assistant

/**
 * Interpreta la forma de una pregunta y prepara una consulta más útil para la
 * recuperación local. No genera hechos ni sustituye un modelo de lenguaje.
 */
enum class JarvisQuestionType {
    DEFINITION, EXPLANATION, CAUSE, PROCESS, COMPARISON, LIST, SUMMARY, EXAMPLE, PURPOSE, TIME, LOCATION, QUANTITY, GENERAL
}

data class JarvisQuestionUnderstanding(
    val type: JarvisQuestionType,
    val searchQuery: String,
    val concepts: List<String>
)

object JarvisQuestionUnderstandingEngine {
    private val prefixes = listOf(
        "cual es la diferencia entre" to JarvisQuestionType.COMPARISON,
        "para que sirve" to JarvisQuestionType.PURPOSE,
        "para que se usa" to JarvisQuestionType.PURPOSE,
        "cuantos" to JarvisQuestionType.QUANTITY,
        "cuantas" to JarvisQuestionType.QUANTITY,
        "cuanto" to JarvisQuestionType.QUANTITY,
        "cuanta" to JarvisQuestionType.QUANTITY,
        "cuando" to JarvisQuestionType.TIME,
        "donde" to JarvisQuestionType.LOCATION,
        "diferencia entre" to JarvisQuestionType.COMPARISON,
        "compara entre" to JarvisQuestionType.COMPARISON,
        "compara" to JarvisQuestionType.COMPARISON,
        "por que" to JarvisQuestionType.CAUSE,
        "porque" to JarvisQuestionType.CAUSE,
        "como funciona" to JarvisQuestionType.PROCESS,
        "como se forma" to JarvisQuestionType.PROCESS,
        "como ocurre" to JarvisQuestionType.PROCESS,
        "como se produce" to JarvisQuestionType.PROCESS,
        "cuales son" to JarvisQuestionType.LIST,
        "menciona" to JarvisQuestionType.LIST,
        "enumera" to JarvisQuestionType.LIST,
        "resumen de" to JarvisQuestionType.SUMMARY,
        "resume" to JarvisQuestionType.SUMMARY,
        "dame un ejemplo de" to JarvisQuestionType.EXAMPLE,
        "pon un ejemplo de" to JarvisQuestionType.EXAMPLE,
        "ejemplo de" to JarvisQuestionType.EXAMPLE,
        "que significa" to JarvisQuestionType.DEFINITION,
        "que es" to JarvisQuestionType.DEFINITION,
        "quien es" to JarvisQuestionType.DEFINITION,
        "quien fue" to JarvisQuestionType.DEFINITION,
        "explicame" to JarvisQuestionType.EXPLANATION,
        "explica" to JarvisQuestionType.EXPLANATION
    )

    fun analyze(question: String): JarvisQuestionUnderstanding {
        val normalized = JarvisLocalLanguageEngine.normalize(question)
        if (normalized.isBlank()) {
            return JarvisQuestionUnderstanding(JarvisQuestionType.GENERAL, "", emptyList())
        }

        val matched = prefixes.firstOrNull { (prefix, _) ->
            normalized == prefix || normalized.startsWith("$prefix ")
        }
        var query = if (matched == null) normalized else normalized.removePrefix(matched.first).trim()
        query = query
            .replace(Regex("\\bpor favor\\b"), " ")
            .replace(Regex("\\bjarvis\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (query.isBlank()) query = normalized

        val type = matched?.second ?: when {
            normalized.startsWith("como ") -> JarvisQuestionType.PROCESS
            normalized.startsWith("por que ") -> JarvisQuestionType.CAUSE
            normalized.startsWith("que ") -> JarvisQuestionType.EXPLANATION
            else -> JarvisQuestionType.GENERAL
        }
        val concepts = JarvisLocalSearchEngine.terms(query)
        return JarvisQuestionUnderstanding(type, query, concepts)
    }
}
