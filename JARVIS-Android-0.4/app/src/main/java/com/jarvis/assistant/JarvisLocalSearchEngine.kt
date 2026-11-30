package com.jarvis.assistant

/**
 * Buscador local por relevancia. Da más peso a títulos y temas que al texto,
 * reconoce palabras normalizadas y tolera un error de una letra en términos largos.
 * No consulta Internet ni envía datos fuera del dispositivo.
 */
object JarvisLocalSearchEngine {
    private val ignored = setOf(
        "que", "como", "para", "por", "con", "sin", "una", "uno", "unos", "unas",
        "los", "las", "del", "de", "el", "la", "un", "y", "o", "en", "es", "son",
        "me", "mi", "mis", "tu", "tus", "su", "sus", "sobre", "desde", "hasta",
        "quiero", "necesito", "dime", "sabes", "hay", "puede", "puedo", "esto",
        "esa", "ese", "aquel", "aqui", "ahi"
    )

    fun terms(value: String): List<String> =
        JarvisLocalLanguageEngine.normalize(value)
            .split(" ").filter { it.length >= 2 && it !in ignored }.distinct()

    fun score(query: String, titleAndTopic: String, content: String): Int {
        val queryTerms = terms(query)
        if (queryTerms.isEmpty()) return 0
        val titleTokens = JarvisLocalLanguageEngine.normalize(titleAndTopic).split(" ").toSet()
        val contentTokens = JarvisLocalLanguageEngine.normalize(content).split(" ").toSet()
        val allTokens = titleTokens + contentTokens
        var score = 0
        var matched = 0
        for (term in queryTerms) {
            val exactTitle = titleTokens.any { it == term || closeToken(it, term) }
            val exactContent = contentTokens.any { it == term || closeToken(it, term) }
            if (exactTitle || exactContent) {
                matched++
                if (exactTitle) score += 12
                if (exactContent) score += 3
            }
        }
        if (matched == 0) return 0
        // Evita resultados engañosos: las consultas largas deben coincidir
        // en una parte suficiente de sus términos, no solo en una palabra suelta.
        val minimumMatches = if (queryTerms.size <= 2) 1 else (queryTerms.size + 1) / 2
        if (matched < minimumMatches) return 0
        val coverage = (matched * 20) / queryTerms.size
        val phrase = JarvisLocalLanguageEngine.normalize(titleAndTopic + " " + content)
            .contains(JarvisLocalLanguageEngine.normalize(query))
        return score + coverage + if (phrase) 18 else 0
    }

    private fun closeToken(first: String, second: String): Boolean {
        if (first == second) return true
        if (first.length < 5 || second.length < 5 || kotlin.math.abs(first.length - second.length) > 1) return false
        var previous = 0
        var edits = 0
        var i = 0
        var j = 0
        while (i < first.length && j < second.length) {
            if (first[i] == second[j]) { i++; j++; continue }
            edits++
            if (edits > 1) return false
            if (first.length > second.length) i++
            else if (second.length > first.length) j++
            else { i++; j++ }
        }
        if (i < first.length || j < second.length) edits++
        return edits <= 1
    }
}
