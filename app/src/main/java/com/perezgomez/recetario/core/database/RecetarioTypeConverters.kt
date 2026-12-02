package com.perezgomez.recetario.core.database

import androidx.room.TypeConverter
import com.perezgomez.recetario.features.recetas.data.datasources.local.IngredienteLocal
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Conversores de tipo para persistir listas estructuradas de ingredientes
 * (nombre, cantidad y unidad) y pasos de preparación en SQLite con Room.
 */
class RecetarioTypeConverters {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @TypeConverter
    fun fromIngredientesList(valor: List<IngredienteLocal>): String =
        json.encodeToString(valor)

    @TypeConverter
    fun toIngredientesList(texto: String): List<IngredienteLocal> =
        if (texto.isBlank()) {
            emptyList()
        } else {
            runCatching { json.decodeFromString<List<IngredienteLocal>>(texto) }
                .getOrDefault(emptyList())
        }

    @TypeConverter
    fun fromPasosList(valor: List<String>): String =
        json.encodeToString(valor)

    @TypeConverter
    fun toPasosList(texto: String): List<String> =
        if (texto.isBlank()) {
            emptyList()
        } else {
            runCatching { json.decodeFromString<List<String>>(texto) }
                .getOrDefault(emptyList())
        }
}
