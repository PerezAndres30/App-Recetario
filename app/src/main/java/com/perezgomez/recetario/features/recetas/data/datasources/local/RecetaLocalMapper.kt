package com.perezgomez.recetario.features.recetas.data.datasources.local

import com.perezgomez.recetario.features.recetas.domain.entities.Ingrediente
import com.perezgomez.recetario.features.recetas.domain.entities.Receta

// Mapeo exclusivo entre el esquema Room y el modelo de dominio Receta.

fun Ingrediente.toLocal(): IngredienteLocal = IngredienteLocal(
    nombre = nombre,
    cantidad = cantidad,
    unidad = unidad,
)

fun IngredienteLocal.toDomain(): Ingrediente = Ingrediente(
    nombre = nombre,
    cantidad = cantidad,
    unidad = unidad,
)

fun Receta.toEntity(
    enCatalogoPublico: Boolean,
    actualizadoLocalEn: Long = System.currentTimeMillis(),
): RecetaEntity = RecetaEntity(
    id = id,
    titulo = titulo,
    descripcion = descripcion,
    categoria = categoria,
    tiempoMinutos = tiempoMinutos,
    porciones = porciones,
    ingredientes = ingredientes.map { it.toLocal() },
    pasos = pasos,
    creadaEn = creadaEn,
    actualizadaEn = actualizadaEn,
    imagenUrl = imagenUrl,
    imagenPublicId = imagenPublicId,
    likesCount = likesCount.coerceAtLeast(0),
    enCatalogoPublico = enCatalogoPublico,
    actualizadoLocalEn = actualizadoLocalEn,
    autorId = autorId,
    autorNombre = autorNombre,
)

fun Receta.toEstadoUsuarioEntity(
    actorKey: String,
    enMisRecetas: Boolean = esPropia,
    enFavoritos: Boolean = esFavorito,
): RecetaEstadoUsuarioEntity = RecetaEstadoUsuarioEntity(
    actorKey = actorKey,
    recetaId = id,
    esPropia = esPropia,
    esFavorito = esFavorito,
    leDiLike = leDiLike,
    favorita = favorita,
    enMisRecetas = enMisRecetas,
    enFavoritos = enFavoritos,
    siguiendoAutor = siguiendoAutor,
)

fun RecetaConEstadoRow.toDomain(): Receta = Receta(
    id = receta.id,
    titulo = receta.titulo,
    descripcion = receta.descripcion,
    categoria = receta.categoria,
    tiempoMinutos = receta.tiempoMinutos,
    porciones = receta.porciones,
    ingredientes = receta.ingredientes.map { it.toDomain() },
    pasos = receta.pasos,
    favorita = favorita ?: false,
    creadaEn = receta.creadaEn,
    actualizadaEn = receta.actualizadaEn,
    esPropia = esPropia ?: false,
    imagenUrl = receta.imagenUrl,
    imagenPublicId = receta.imagenPublicId,
    likesCount = receta.likesCount.coerceAtLeast(0),
    leDiLike = leDiLike ?: false,
    esFavorito = esFavorito ?: false,
    autorId = receta.autorId,
    autorNombre = receta.autorNombre,
    siguiendoAutor = siguiendoAutor ?: false,
)

fun List<RecetaConEstadoRow>.toDomainList(): List<Receta> = map { it.toDomain() }
