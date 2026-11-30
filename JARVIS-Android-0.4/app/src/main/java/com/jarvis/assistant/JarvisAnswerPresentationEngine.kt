package com.jarvis.assistant

/**
 * Presenta evidencia recuperada según la intención de la pregunta.
 * Solo organiza información existente; no añade hechos.
 */
object JarvisAnswerPresentationEngine {
    fun present(type: JarvisQuestionType, content: String): String {
        val answer = content.trim()
        if (answer.isBlank()) return answer
        if (answer.contains("datos contradictorios", ignoreCase = true)) return answer
        val heading = when (type) {
            JarvisQuestionType.DEFINITION -> "Definición encontrada:"
            JarvisQuestionType.EXPLANATION -> "Información para explicar el tema:"
            JarvisQuestionType.CAUSE -> "Información relacionada con la causa:"
            JarvisQuestionType.PROCESS -> "Información sobre cómo ocurre:"
            JarvisQuestionType.COMPARISON -> "Información encontrada para comparar:"
            JarvisQuestionType.LIST -> "Elementos encontrados:"
            JarvisQuestionType.SUMMARY -> "Información para el resumen:"
            JarvisQuestionType.EXAMPLE -> "Ejemplo o información relacionada:"
            JarvisQuestionType.PURPOSE -> "Información sobre su utilidad:"
            JarvisQuestionType.TIME -> "Información sobre cuándo ocurre:"
            JarvisQuestionType.LOCATION -> "Información sobre dónde se encuentra:"
            JarvisQuestionType.QUANTITY -> "Información sobre cantidad:"
            JarvisQuestionType.GENERAL -> return answer
        }
        return "$heading\n\n$answer"
    }
}
