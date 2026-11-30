package com.jarvis.assistant

import java.text.Normalizer
import java.util.Locale

/**
 * Combina evidencia local relevante sin inventar conexiones entre datos.
 * Conserva la procedencia y descarta duplicados y coincidencias débiles.
 */
object JarvisEvidenceSynthesizer {
    data class Evidence(val text: String, val source: String, val score: Int)

    private fun normalize(value: String): String = Normalizer.normalize(
        value.lowercase(Locale.ROOT), Normalizer.Form.NFD
    ).replace(Regex("\\p{M}+"), "")
        .replace(Regex("[^\\p{L}\\p{N} ]+"), " ")
        .replace(Regex("\\s+"), " ").trim()

    fun compose(evidence: List<Evidence>, maxItems: Int = 3): String? {
        val ranked = evidence.asSequence()
            .filter { it.text.isNotBlank() && it.score > 0 }
            .sortedByDescending { it.score }
            .distinctBy { normalize(it.text) }
            .toList()
        val best = ranked.firstOrNull() ?: return null
        val minimum = maxOf(best.score - 20, (best.score * 0.65).toInt())
        val selected = ranked.filter { it.score >= minimum }.take(maxItems.coerceIn(1, 5))
        if (selected.size == 1) return selected.first().text.trim()

        return buildString {
            append("Encontré varias coincidencias relacionadas en la información local:")
            selected.forEach { item ->
                append("\n\n• ")
                append(item.text.trim())
                if (item.source.isNotBlank()) append("\nFuente: ").append(item.source)
            }
        }
    }
}
