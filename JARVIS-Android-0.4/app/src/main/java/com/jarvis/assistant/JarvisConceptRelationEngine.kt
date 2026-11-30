package com.jarvis.assistant

/**
 * Detecta coincidencias literales entre evidencias de fuentes distintas.
 * No infiere sinonimia, causalidad ni relaciones semánticas no demostradas.
 */
object JarvisConceptRelationEngine {
    data class SharedConcept(val term: String, val sources: List<String>)

    private val ignored = setOf(
        "esta", "este", "estos", "estas", "como", "cuando", "donde", "porque",
        "desde", "hasta", "entre", "sobre", "tambien", "tiene", "tienen",
        "puede", "pueden", "hacer", "ser", "estar", "haber", "fue", "son",
        "era", "eran", "unos", "unas", "todo", "toda", "todos", "todas",
        "dato", "datos", "fuente", "documento", "local", "informacion"
    )

    fun findSharedConcepts(
        evidence: List<JarvisEvidenceSynthesizer.Evidence>,
        maxConcepts: Int = 5
    ): List<SharedConcept> {
        val occurrences = linkedMapOf<String, MutableSet<String>>()
        evidence.filter { it.text.isNotBlank() && it.source.isNotBlank() }.forEach { item ->
            val terms = JarvisLocalSearchEngine.terms(item.text)
                .filter { it.length >= 4 && it !in ignored }
                .toSet()
            terms.forEach { term -> occurrences.getOrPut(term) { linkedSetOf() }.add(item.source) }
        }
        return occurrences.entries
            .filter { it.value.size >= 2 }
            .map { SharedConcept(it.key, it.value.toList().sorted()) }
            .sortedWith(compareByDescending<SharedConcept> { it.sources.size }.thenBy { it.term })
            .take(maxConcepts.coerceIn(1, 10))
    }
}
