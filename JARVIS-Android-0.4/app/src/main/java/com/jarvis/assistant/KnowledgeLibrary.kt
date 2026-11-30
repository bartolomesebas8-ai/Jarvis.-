package com.jarvis.assistant

import android.content.Context
import java.io.File
import java.io.InputStream
import java.util.Locale

data class KnowledgeDocument(
    val id: String,
    val name: String,
    val size: Long,
    val modified: Long
)

data class KnowledgeMatch(
    val document: KnowledgeDocument,
    val excerpt: String
)

object KnowledgeLibrary {
    private const val MAX_FILE_BYTES = 2 * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 20L * 1024 * 1024
    private val allowedExtensions = setOf("txt", "md", "json", "xml", "csv")

    private fun directory(context: Context): File {
        val legacy = File(context.filesDir, "jarvis_knowledge")
        if (JarvisSharedStorage.hasAccess()) {
            val shared = File(JarvisSharedStorage.ensureStructure(), "Documentos/Biblioteca").apply { mkdirs() }
            // Migra los documentos existentes sin borrar el original.
            legacy.listFiles()?.filter { it.isFile }?.forEach { source ->
                val target = File(shared, source.name)
                if (!target.exists()) runCatching { source.copyTo(target, overwrite = false) }
            }
            return shared
        }
        return legacy.apply { mkdirs() }
    }

    fun import(context: Context, displayName: String, input: InputStream): KnowledgeDocument {
        val safeName = displayName.substringAfterLast('/').substringAfterLast('\\').take(100)
        val extension = safeName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        require(extension in allowedExtensions) { "Tipo de archivo no admitido en Biblioteca. Usa TXT, MD, JSON, XML o CSV. Para código, utiliza Code Guard." }

        val bytes = input.use { stream ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                total += count
                require(total <= MAX_FILE_BYTES) { "Cada archivo debe pesar como máximo 2 MB." }
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
        val text = String(bytes, Charsets.UTF_8)
        require(text.isNotBlank()) { "El archivo está vacío." }
        require(!text.contains('\u0000')) { "El archivo no parece ser texto UTF-8 válido." }
        val folder = directory(context)
        val used = folder.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
        require(used + bytes.size <= MAX_TOTAL_BYTES) { "La biblioteca alcanzó el límite local de 20 MB." }

        val id = java.util.UUID.randomUUID().toString()
        val stored = File(folder, "$id.txt")
        stored.writeBytes(bytes)
        File(folder, "$id.name").writeText(safeName, Charsets.UTF_8)
        return KnowledgeDocument(id, safeName, bytes.size.toLong(), stored.lastModified())
    }

    fun list(context: Context): List<KnowledgeDocument> {
        val folder = directory(context)
        return folder.listFiles { file -> file.extension == "txt" }?.mapNotNull { file ->
            try {
                val id = file.nameWithoutExtension
                val nameFile = File(folder, "$id.name")
                KnowledgeDocument(id, if (nameFile.exists()) nameFile.readText(Charsets.UTF_8) else file.name, file.length(), file.lastModified())
            } catch (_: Exception) { null }
        }?.sortedBy { it.name.lowercase(Locale.ROOT) } ?: emptyList()
    }

    fun read(context: Context, id: String): String {
        require(id.matches(Regex("[a-f0-9-]{36}"))) { "Identificador de documento no válido." }
        val file = File(directory(context), "$id.txt")
        require(file.exists() && file.isFile) { "El documento ya no está disponible." }
        return file.readText(Charsets.UTF_8)
    }

    internal fun scoreDocument(query: String, documentName: String, body: String): Int =
        JarvisLocalSearchEngine.score(query, documentName, body)

    internal fun formatDocumentFact(documentName: String, key: String, value: String): String =
        "$key: $value (documento: $documentName)"

    fun search(context: Context, query: String, limit: Int = 20): List<KnowledgeMatch> {
        val terms = JarvisLocalSearchEngine.terms(query)
        if (terms.isEmpty()) return emptyList()
        return list(context).mapNotNull { doc ->
            val body = try { read(context, doc.id) } catch (_: Exception) { return@mapNotNull null }
            val score = scoreDocument(query, doc.name, body)
            if (score <= 0) null else {
                val normalizedBody = JarvisLocalLanguageEngine.normalize(body)
                val first = terms.firstOrNull { normalizedBody.contains(it) }
                val at = if (first == null) 0 else normalizedBody.indexOf(first).coerceAtLeast(0)
                val start = (at - 100).coerceAtLeast(0)
                val end = (at + 260).coerceAtMost(body.length)
                KnowledgeMatch(doc, body.substring(start, end).replace(Regex("\\s+"), " ").trim()) to score
            }
        }.sortedByDescending { it.second }
            .take(limit.coerceIn(1, 50))
            .map { it.first }
    }

    /**
     * Retrieves relevant information from the user's saved documents, saved memories,
     * and previous chat turns. This is local keyword retrieval, not an AI model.
     */
    fun answerQuestion(context: Context, question: String): String? {
        fun normalize(value: String): String = java.text.Normalizer.normalize(
            value.lowercase(Locale.ROOT), java.text.Normalizer.Form.NFD
        ).replace(Regex("\\p{M}+"), "")
            .replace(Regex("[^\\p{L}\\p{N} ]+"), " ")
            .replace(Regex("\\s+"), " ").trim()

        val stopWords = setOf(
            "cual", "cuales", "que", "quien", "como", "cuando", "donde", "por", "para",
            "es", "son", "soy", "eres", "mi", "mis", "me", "yo", "tu", "tus", "el", "la",
            "los", "las", "de", "del", "un", "una", "en", "con", "sobre", "favor",
            "dime", "sabes", "recuerdas", "dijiste", "contaste", "puedes", "podrias",
            "tengo", "tienes", "exactamente", "actualmente", "acaso"
        )
        // Relaciona preguntas naturales con etiquetas comunes de perfiles personales.
        val synonyms = mapOf(
            "gusta" to setOf("gustan", "favorito", "favorita", "prefiero", "prefieres"),
            "gustan" to setOf("gusta", "favorito", "favorita", "prefiero"),
            "prefiero" to setOf("gusta", "gustan", "favorito", "favorita"),
            "llamo" to setOf("nombre", "nombres"),
            "llamas" to setOf("nombre", "nombres"),
            "llama" to setOf("nombre"),
            "nombre" to setOf("llamo", "llamas"),
            "vivo" to setOf("vives", "resido", "resides", "vivienda", "casa", "ciudad", "residencia", "direccion", "domicilio", "ubicacion", "distrito", "provincia", "region", "pais"),
            "vives" to setOf("vivo", "resido", "resides", "vivienda", "casa", "ciudad", "residencia", "direccion", "domicilio", "ubicacion", "distrito", "provincia", "region", "pais"),
            "resido" to setOf("vivo", "vives", "ciudad", "direccion", "domicilio", "ubicacion", "residencia"),
            "resides" to setOf("vivo", "vives", "ciudad", "direccion", "domicilio", "ubicacion", "residencia"),
            "direccion" to setOf("vivo", "vives", "domicilio", "ubicacion", "casa"),
            "edad" to setOf("anos", "cumpleanos")
        )
        val normalizedQuestion = normalize(question)
        val rawQuestionWords = normalizedQuestion.split(" ").filter { it.length > 1 }.distinct()
        val questionWords = rawQuestionWords
            .filter { it !in stopWords }
            .toMutableSet().apply { toList().forEach { word -> addAll(synonyms[word].orEmpty()) } }
        if (questionWords.isEmpty()) return null

        fun scoreAgainst(text: String): Int {
            val normalizedText = normalize(text)
            val words = normalizedText.split(" ").filter { it.isNotBlank() }.toSet()
            val hits = questionWords.count { queryWord ->
                queryWord in words ||
                    words.any { it.startsWith(queryWord) || queryWord.startsWith(it) } ||
                    synonyms[queryWord].orEmpty().any { it in words }
            }
            val phraseBonus = if (normalizedText.contains(normalizedQuestion)) 30 else 0
            return hits * 20 + phraseBonus
        }

        data class Candidate(val score: Int, val priority: Int, val answer: String, val source: String, val factKey: String? = null, val factValue: String? = null)
        val candidates = mutableListOf<Candidate>()

        // Structured facts and imported documents.
        list(context).forEach documentLoop@ { document ->
            val body = runCatching { read(context, document.id) }.getOrNull() ?: return@documentLoop
            body.lineSequence().forEach lineLoop@ { line ->
                val split = line.split(":", limit = 2)
                if (split.size != 2) return@lineLoop
                val key = split[0].trim()
                val value = split[1].trim()
                if (key.isBlank() || value.isBlank() || key.length > 100) return@lineLoop
                val score = scoreAgainst(key)
                if (score > 0) candidates.add(Candidate(score + 15, 3, formatDocumentFact(document.name, key, value), "documento: ${document.name}", key, value))
            }
            val docScore = scoreAgainst(document.name)
            if (docScore > 0) {
                val excerpt = body.replace(Regex("\\s+"), " ").trim().take(500)
                if (excerpt.isNotBlank()) candidates.add(Candidate(docScore, 1, excerpt, "documento: ${document.name}"))
            }
        }

        // Manually saved memories.
        val prefs = context.getSharedPreferences("jarvis_local_memory", Context.MODE_PRIVATE)
        val memoriesRaw = prefs.getString("saved_memories", null)
        if (!memoriesRaw.isNullOrBlank()) {
            runCatching {
                val array = org.json.JSONArray(memoriesRaw)
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i)
                    if (item != null) {
                        val savedText = item.optString("text", "").trim()
                        if (savedText.isNotBlank()) {
                            val score = scoreAgainst(savedText)
                            if (score > 0) candidates.add(Candidate(score + 10, 2, savedText, "memoria local"))
                        }
                    }
                }
            }
        }

        // Previous user/assistant exchanges are already persisted locally as chat history.
        val historyRaw = prefs.getString("chat_history", null)
        if (!historyRaw.isNullOrBlank()) {
            runCatching {
                val array = org.json.JSONArray(historyRaw)
                var previousUser: String? = null
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i)
                    if (item != null) {
                        val who = item.optString("who", "")
                        val text = item.optString("text", "").trim()
                        if (who == "TÚ") {
                            previousUser = text
                        } else if (who == "JARVIS" && !previousUser.isNullOrBlank() && text.isNotBlank()) {
                            val score = scoreAgainst(previousUser.orEmpty())
                            if (score > 0) candidates.add(Candidate(score, 1, text, "historial de conversación"))
                            previousUser = null
                        }
                    }
                }
            }
        }

        val minimumScore = if (rawQuestionWords.size <= 1) 20 else 25
        val evidence = candidates
            .filter { it.score >= minimumScore && it.answer.isNotBlank() }
            .map { JarvisEvidenceSynthesizer.Evidence(it.answer, it.source, it.score + it.priority * 2, it.factKey, it.factValue) }
        return JarvisEvidenceSynthesizer.compose(evidence)
    }

    fun remove(context: Context, id: String): Boolean {
        require(id.matches(Regex("[a-f0-9-]{36}"))) { "Identificador de documento no válido." }
        val folder = directory(context)
        File(folder, "$id.name").delete()
        return File(folder, "$id.txt").delete()
    }
}
