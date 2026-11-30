package com.jarvis.assistant

import java.text.Normalizer
import java.util.Locale

/**
 * Procesador lingüístico local de JARVIS.
 * Normaliza acentos, errores frecuentes y variantes coloquiales sin servicios externos.
 * Esta capa determinista es el primer bloque del motor, no un modelo generativo entrenado.
 */
object JarvisLocalLanguageEngine {
    private val corrections = mapOf(
        "ola" to "hola", "holaa" to "hola", "holaaa" to "hola",
        "kmo" to "como", "komo" to "como", "q" to "que", "ke" to "que",
        "k" to "que", "xq" to "porque", "pq" to "porque",
        "yamo" to "llamo", "yama" to "llama",
        "nonbre" to "nombre", "nobre" to "nombre", "nmbre" to "nombre",
        "aser" to "hacer", "aceme" to "hazme", "dimee" to "dime",
        "grasias" to "gracias", "graciaas" to "gracias",
        "nesesito" to "necesito", "necesitoo" to "necesito",
        "porfavor" to "por favor", "aver" to "a ver",
        "kiero" to "quiero", "kiere" to "quiere", "kieren" to "quieren",
        "esplicame" to "explicame", "esplikame" to "explicame", "esplicques" to "expliques",
        "informasion" to "informacion", "informasión" to "informacion",
        "conbersacion" to "conversacion", "conversasión" to "conversacion",
        "inteligensia" to "inteligencia", "intelijencia" to "inteligencia",
        "aprendisaje" to "aprendizaje", "aprendisar" to "aprender",
        "responderme" to "responder", "esplicacion" to "explicacion",
        "nesesario" to "necesario", "nesesaria" to "necesaria",
        "busqueda" to "busqueda", "encuentrame" to "encuentra"
    )
    private val aliases = mapOf(
        "asistente" to "jarvis", "ayudante" to "jarvis",
        "recordar" to "memoria", "recuerdame" to "memoria",
        "aprender" to "conocimiento", "enseñarte" to "conocimiento",
        "buscar" to "busca", "encuentrame" to "encuentra"
    )

    fun normalize(input: String): String {
        val plain = Normalizer.normalize(input.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("[¿?¡!,.;:]"), " ")
            .replace(Regex("[^\\p{L}\\p{N} ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (plain.isBlank()) return ""
        return plain.split(" ").joinToString(" ") { token ->
            aliases[token] ?: corrections[token] ?: token
        }.replace(Regex("\\s+"), " ").trim()
    }

    fun overlapScore(first: String, second: String): Int {
        val a = normalize(first).split(" ").filter { it.length > 2 }.toSet()
        val b = normalize(second).split(" ").filter { it.length > 2 }.toSet()
        if (a.isEmpty() || b.isEmpty()) return 0
        return (a.intersect(b).size * 100) / maxOf(a.size, b.size)
    }
}
