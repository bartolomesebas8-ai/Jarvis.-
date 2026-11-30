package com.jarvis.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JarvisLocalCoreTest {
    @Test
    fun understandsQuestionTypesAndExtractsSearchConcepts() {
        val definition = JarvisQuestionUnderstandingEngine.analyze("¿Qué es la fotosíntesis?")
        assertEquals(JarvisQuestionType.DEFINITION, definition.type)
        assertEquals("la fotosintesis", definition.searchQuery)
        assertTrue(definition.concepts.contains("fotosintesis"))

        val comparison = JarvisQuestionUnderstandingEngine.analyze("Compara la mitosis y la meiosis")
        assertEquals(JarvisQuestionType.COMPARISON, comparison.type)
        assertTrue(comparison.searchQuery.contains("mitosis"))
        assertTrue(comparison.searchQuery.contains("meiosis"))

        val cause = JarvisQuestionUnderstandingEngine.analyze("¿Por qué llueve?")
        assertEquals(JarvisQuestionType.CAUSE, cause.type)
        assertEquals("llueve", cause.searchQuery)
    }

    @Test
    fun keepsGeneralQueriesAndHandlesEmptyQuestions() {
        val general = JarvisQuestionUnderstandingEngine.analyze("fotosintesis plantas")
        assertEquals(JarvisQuestionType.GENERAL, general.type)
        assertEquals("fotosintesis plantas", general.searchQuery)
        val empty = JarvisQuestionUnderstandingEngine.analyze("   ")
        assertEquals(JarvisQuestionType.GENERAL, empty.type)
        assertTrue(empty.searchQuery.isEmpty())
    }

    @Test
    fun presentsEvidenceAccordingToQuestionType() {
        val evidence = "• Fotosíntesis: proceso de las plantas"
        assertTrue(JarvisAnswerPresentationEngine.present(JarvisQuestionType.DEFINITION, evidence).startsWith("Definición encontrada:"))
        assertTrue(JarvisAnswerPresentationEngine.present(JarvisQuestionType.COMPARISON, evidence).startsWith("Información encontrada para comparar:"))
        assertTrue(JarvisAnswerPresentationEngine.present(JarvisQuestionType.LIST, evidence).startsWith("Elementos encontrados:"))
        assertEquals(evidence, JarvisAnswerPresentationEngine.present(JarvisQuestionType.GENERAL, evidence))
        assertTrue(JarvisAnswerPresentationEngine.present(JarvisQuestionType.PURPOSE, evidence).startsWith("Información sobre su utilidad:"))
    }

    @Test
    fun presentationKeepsContradictoryEvidenceVisible() {
        val conflict = "Encontré datos contradictorios sobre el mismo tema."
        assertEquals(conflict, JarvisAnswerPresentationEngine.present(JarvisQuestionType.DEFINITION, conflict))
    }

    @Test
    fun normalizesAccentsAndCommonTypingErrors() {
        assertEquals("hola como estas", JarvisLocalLanguageEngine.normalize("¡Ola, kmo estás?"))
    }

    @Test
    fun correctsMoreCommonSpanishTyposWithoutChangingUnknownNames() {
        assertEquals("quiero que me explicame la inteligencia", JarvisLocalLanguageEngine.normalize("kiero que me esplicame la inteligensia"))
        assertEquals("x æon", JarvisLocalLanguageEngine.normalize("x Æon"))
    }

    @Test
    fun recognizesGreetingAndIdentity() {
        assertEquals(JarvisIntent.GREETING, JarvisLocalIntentEngine.classify("Holaaa, JARVIS"))
        assertEquals(JarvisIntent.IDENTITY, JarvisLocalIntentEngine.classify("¿Quién eres?"))
    }

    @Test
    fun recognizesMemoryAndFollowUpRequests() {
        assertEquals(JarvisIntent.MEMORY_QUERY, JarvisLocalIntentEngine.classify("¿Qué recuerdas de mí?"))
        assertEquals(JarvisIntent.FOLLOW_UP, JarvisLocalIntentEngine.classify("Dime más"))
    }

    @Test
    fun recognizesAndSolvesNaturalLanguageArithmetic() {
        assertEquals(JarvisIntent.CALCULATION, JarvisLocalIntentEngine.classify("¿Cuánto es 12 más 5?"))
        assertEquals("El resultado es 17.", JarvisLocalReasoningEngine.calculate("¿Cuánto es 12 más 5?"))
        assertEquals("El resultado es 14.", JarvisLocalReasoningEngine.calculate("(8 - 1) por 2"))
        assertEquals("El resultado es 30.", JarvisLocalReasoningEngine.calculate("¿Cuánto es 20% de 150?"))
        assertEquals("El resultado es 12.5.", JarvisLocalReasoningEngine.calculate("Calcula 12,5% de 100"))
        assertTrue(JarvisLocalReasoningEngine.looksLikeCalculation("20% de 150"))
    }

    @Test
    fun rejectsDivisionByZeroAndMalformedExpressions() {
        assertNull(JarvisLocalReasoningEngine.calculate("10 entre 0"))
        assertNull(JarvisLocalReasoningEngine.calculate("5 + ("))
    }

    @Test
    fun searchRanksTitleMatchesAboveContentOnlyMatches() {
        val titleMatch = JarvisLocalSearchEngine.score("fotosintesis", "Fotosíntesis", "Proceso de las plantas")
        val contentMatch = JarvisLocalSearchEngine.score("fotosintesis", "Biología", "La fotosíntesis ocurre en las plantas")
        assertTrue(titleMatch > contentMatch)
    }

    @Test
    fun rejectsSearchResultsWithOnlyOneUnrelatedMatchingWord() {
        val score = JarvisLocalSearchEngine.score(
            "sistema solar planetas distancia", "Astronomía básica", "Los planetas giran alrededor del sol"
        )
        assertEquals(0, score)
    }

    @Test
    fun acceptsSearchResultsWhenEnoughQueryTermsMatch() {
        val score = JarvisLocalSearchEngine.score(
            "sistema solar planetas", "Sistema solar", "Los planetas giran alrededor del sol"
        )
        assertTrue(score > 0)
    }

    @Test
    fun expandsShortFollowUpUsingPreviousUserMessage() {
        val history = "TÚ: ¿Qué es la fotosíntesis?\nJARVIS: Es un proceso de las plantas."
        assertEquals(
            "¿Qué es la fotosíntesis. Seguimiento: Dime más",
            JarvisConversationContext.expandFollowUp("Dime más", history)
        )
    }

    @Test
    fun recognizesRequestsForSimplerExplanationsAndExamples() {
        assertTrue(JarvisConversationContext.isFollowUp("No entendí, explícalo más sencillo"))
        assertTrue(JarvisConversationContext.isFollowUp("Dame un ejemplo"))
        assertTrue(JarvisConversationContext.isFollowUp("¿Puedes repetir eso?"))
        assertFalse(JarvisConversationContext.isFollowUp("¿Qué es la fotosíntesis?"))
        assertEquals(JarvisIntent.FOLLOW_UP, JarvisLocalIntentEngine.classify("Dame un ejemplo"))
    }

    @Test
    fun leavesFollowUpUnchangedWhenThereIsNoConversationHistory() {
        assertEquals("Dame un ejemplo", JarvisConversationContext.expandFollowUp("Dame un ejemplo", ""))
    }
    @Test
    fun documentSearchRejectsLongQueriesWithInsufficientMatches() {
        val score = KnowledgeLibrary.scoreDocument(
            "sistema solar planetas distancia",
            "Apuntes de ciencias",
            "Los planetas giran alrededor del sol."
        )
        assertEquals(0, score)
    }

    @Test
    fun documentSearchPrioritizesMatchingDocumentTitles() {
        val titleScore = KnowledgeLibrary.scoreDocument(
            "fotosintesis plantas",
            "Fotosíntesis de las plantas",
            "Proceso biológico que transforma energía."
        )
        val bodyScore = KnowledgeLibrary.scoreDocument(
            "fotosintesis plantas",
            "Biología general",
            "La fotosíntesis ocurre en las plantas."
        )
        assertTrue(titleScore > bodyScore)
    }

    @Test
    fun evidenceSynthesisCombinesRelevantSourcesWithoutRepeatingFacts() {
        val result = JarvisEvidenceSynthesizer.compose(
            listOf(
                JarvisEvidenceSynthesizer.Evidence("La capital es Lima.", "documento: geografia.txt", 90),
                JarvisEvidenceSynthesizer.Evidence("La capital es Lima.", "memoria local", 85),
                JarvisEvidenceSynthesizer.Evidence("Perú está en Sudamérica.", "documento: pais.txt", 82),
                JarvisEvidenceSynthesizer.Evidence("Dato irrelevante.", "historial", 10)
            )
        )
        assertTrue(result!!.contains("La capital es Lima."))
        assertTrue(result.contains("Perú está en Sudamérica."))
        assertTrue(result.contains("documento: geografia.txt"))
        assertFalse(result.contains("Dato irrelevante."))
        assertEquals(1, Regex("La capital es Lima").findAll(result).count())
    }

    @Test
    fun evidenceSynthesisReportsConflictingStructuredFacts() {
        val result = JarvisEvidenceSynthesizer.compose(
            listOf(
                JarvisEvidenceSynthesizer.Evidence("Edad: 14 (documento: perfil_a.txt)", "documento: perfil_a.txt", 90, "Edad", "14"),
                JarvisEvidenceSynthesizer.Evidence("Edad: 15 (documento: perfil_b.txt)", "documento: perfil_b.txt", 88, "Edad", "15")
            )
        )
        assertTrue(result!!.contains("datos contradictorios"))
        assertTrue(result.contains("Edad: 14"))
        assertTrue(result.contains("Edad: 15"))
        assertTrue(result.contains("perfil_a.txt"))
        assertTrue(result.contains("perfil_b.txt"))
        assertTrue(result.contains("\n\n• Edad: 14"))
        assertTrue(result.contains("\nFuente: documento: perfil_a.txt"))
    }

    @Test
    fun conceptRelationsRequireTheSameTermInDifferentSources() {
        val evidence = listOf(
            JarvisEvidenceSynthesizer.Evidence("La fotosintesis transforma energia solar.", "documento: ciencias.txt", 90),
            JarvisEvidenceSynthesizer.Evidence("La fotosintesis ocurre en las plantas.", "memoria local", 85),
            JarvisEvidenceSynthesizer.Evidence("Los volcanes expulsan lava.", "documento: geografia.txt", 80)
        )
        val shared = JarvisConceptRelationEngine.findSharedConcepts(evidence)
        assertTrue(shared.any { it.term == "fotosintesis" && it.sources.size == 2 })
        assertFalse(shared.any { it.term == "volcanes" })
    }

    @Test
    fun conceptRelationsDoNotTreatOneSourceAsIndependentConfirmation() {
        val evidence = listOf(
            JarvisEvidenceSynthesizer.Evidence("La fotosintesis transforma energia solar.", "documento: ciencias.txt", 90),
            JarvisEvidenceSynthesizer.Evidence("La fotosintesis ocurre en las plantas.", "documento: ciencias.txt", 85)
        )
        assertTrue(JarvisConceptRelationEngine.findSharedConcepts(evidence).isEmpty())
    }

    @Test
    fun evidenceSynthesisLabelsSharedWordsWithoutClaimingProof() {
        val result = JarvisEvidenceSynthesizer.compose(
            listOf(
                JarvisEvidenceSynthesizer.Evidence("La fotosintesis transforma energia solar.", "documento: ciencias.txt", 90),
                JarvisEvidenceSynthesizer.Evidence("La fotosintesis ocurre en las plantas.", "memoria local", 85)
            )
        )
        assertTrue(result!!.contains("Coincidencias textuales entre fuentes"))
        assertTrue(result.contains("no demuestran por sí solas"))
        assertTrue(result.contains("fotosintesis"))
    }

    @Test
    fun evidenceSynthesisRejectsEmptyEvidence() {
        assertNull(JarvisEvidenceSynthesizer.compose(emptyList()))
    }

    @Test
    fun documentFactsKeepTheirOriginalFileAsSource() {
        assertEquals(
            "Nombre: Ana (documento: datos_personales.txt)",
            KnowledgeLibrary.formatDocumentFact("datos_personales.txt", "Nombre", "Ana")
        )
    }

}
