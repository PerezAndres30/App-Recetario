package com.perezgomez.recetario

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.perezgomez.recetario.core.database.RecetarioDatabase
import com.perezgomez.recetario.core.database.RecetarioTypeConverters
import com.perezgomez.recetario.features.follow.data.datasources.local.SeguimientoEntity
import com.perezgomez.recetario.features.recetas.data.datasources.local.IngredienteLocal
import com.perezgomez.recetario.features.recetas.data.datasources.local.RecetaDao
import com.perezgomez.recetario.features.recetas.data.datasources.local.toDomain
import com.perezgomez.recetario.features.recetas.data.datasources.local.toDomainList
import com.perezgomez.recetario.features.recetas.data.datasources.local.toEntity
import com.perezgomez.recetario.features.recetas.data.datasources.local.toEstadoUsuarioEntity
import com.perezgomez.recetario.features.recetas.domain.entities.Ingrediente
import com.perezgomez.recetario.features.recetas.domain.entities.Receta
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Pruebas instrumentadas reales contra SQLite (Room en memoria en el emulador Android):
 * validan persistencia completa de ingredientes/cantidades/pasos, aislamiento privado
 * por actor, actualizaciones confirmadas y eliminación en cascada.
 */
@RunWith(AndroidJUnit4::class)
class RecetarioDatabaseRoomTest {

    private lateinit var database: RecetarioDatabase
    private lateinit var dao: RecetaDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            RecetarioDatabase::class.java,
        )
            .allowMainThreadQueries()
            .build()
        dao = database.recetaDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun recetaEjemplo(
        id: String,
        titulo: String,
        esPropia: Boolean = false,
        esFavorito: Boolean = false,
        leDiLike: Boolean = false,
        likesCount: Int = 3,
        actualizadaEn: String = "2026-12-01T12:00:00Z",
    ) = Receta(
        id = id,
        titulo = titulo,
        descripcion = "Descripción editorial de $titulo",
        categoria = "comida",
        tiempoMinutos = 45,
        porciones = 4,
        ingredientes = listOf(
            Ingrediente("Masa de maíz", "500", "g"),
            Ingrediente("Quesillo deshebrado", "200", "g"),
            Ingrediente("Epazote fresco", "1", "rama"),
        ),
        pasos = listOf(
            "Amasar la masa con agua tibia y una pizca de sal.",
            "Formar las quesadillas y rellenar con quesillo y epazote.",
            "Cocinar en comal caliente hasta dorar ligeramente.",
        ),
        creadaEn = "2026-11-30T09:00:00Z",
        actualizadaEn = actualizadaEn,
        esPropia = esPropia,
        esFavorito = esFavorito,
        leDiLike = leDiLike,
        likesCount = likesCount,
        imagenUrl = "https://res.cloudinary.com/demo/image/upload/v1/$id.jpg",
        autorId = "chef-autor-$id",
        autorNombre = "Chef Autor $id",
    )

    @Test
    fun test01_persistenciaCompletaDeIngredientesCantidadesYPasos() = runBlocking {
        val original = recetaEjemplo("r-1", "Quesadillas de Comal", esPropia = true, esFavorito = true)
        dao.reemplazarCatalogo(
            actorKey = "USER#ana",
            recetas = listOf(original.toEntity(enCatalogoPublico = true)),
            estados = listOf(original.toEstadoUsuarioEntity(actorKey = "USER#ana")),
        )

        val detalle = dao.observarPorId("r-1", "USER#ana").first()?.toDomain()
        assertNotNull(detalle)
        assertEquals("Quesadillas de Comal", detalle!!.titulo)
        assertEquals(3, detalle.ingredientes.size)
        assertEquals(Ingrediente("Masa de maíz", "500", "g"), detalle.ingredientes[0])
        assertEquals(Ingrediente("Quesillo deshebrado", "200", "g"), detalle.ingredientes[1])
        assertEquals(Ingrediente("Epazote fresco", "1", "rama"), detalle.ingredientes[2])
        assertEquals(3, detalle.pasos.size)
        assertEquals("Cocinar en comal caliente hasta dorar ligeramente.", detalle.pasos[2])
        assertEquals("chef-autor-r-1", detalle.autorId)
        assertEquals("Chef Autor r-1", detalle.autorNombre)
    }

    @Test
    fun test02_separacionPrivadaPorUsuario_sinFugaEntreCuentasYVisitante() = runBlocking {
        val recetaAna = recetaEjemplo(
            id = "r-ana",
            titulo = "Pozole Rojo de Ana",
            esPropia = true,
            esFavorito = true,
            leDiLike = true,
            likesCount = 11,
        )
        dao.reemplazarCatalogo(
            actorKey = "USER#ana",
            recetas = listOf(recetaAna.toEntity(enCatalogoPublico = true)),
            estados = listOf(recetaAna.toEstadoUsuarioEntity(actorKey = "USER#ana")),
        )

        // Ana ve su receta en Explorar, Mis recetas y Favoritos
        assertEquals(listOf("r-ana"), dao.observarMisRecetas("USER#ana").first().toDomainList().map { it.id })
        assertEquals(listOf("r-ana"), dao.observarFavoritos("USER#ana").first().toDomainList().map { it.id })

        // Luis ve el catálogo público pero NO ve propiedad, favorito ni like de Ana
        val catalogoLuis = dao.observarCatalogo("USER#luis").first().toDomainList()
        assertEquals(1, catalogoLuis.size)
        assertEquals(11, catalogoLuis[0].likesCount)
        assertFalse(catalogoLuis[0].esPropia)
        assertFalse(catalogoLuis[0].esFavorito)
        assertFalse(catalogoLuis[0].leDiLike)
        assertTrue(dao.observarMisRecetas("USER#luis").first().isEmpty())
        assertTrue(dao.observarFavoritos("USER#luis").first().isEmpty())

        // Visitante (ANON) tampoco hereda ningún estado privado
        val catalogoVisitante = dao.observarCatalogo("ANON").first().toDomainList()
        assertEquals(1, catalogoVisitante.size)
        assertFalse(catalogoVisitante[0].esPropia)
        assertFalse(catalogoVisitante[0].esFavorito)
        assertFalse(catalogoVisitante[0].leDiLike)
        assertTrue(dao.observarFavoritos("ANON").first().isEmpty())
    }

    @Test
    fun test03_actualizacionConfirmadaDeLikeFavoritoYEliminacionEnCascada() = runBlocking {
        val r = recetaEjemplo("r-social", "Tamales Oaxaqueños", esPropia = true, esFavorito = false, leDiLike = false, likesCount = 4)
        dao.guardarRecetaIndividual(
            receta = r.toEntity(enCatalogoPublico = true),
            estado = r.toEstadoUsuarioEntity(actorKey = "USER#ana"),
        )

        dao.actualizarLike("r-social", "USER#ana", likesCount = 5, leDiLike = true)
        dao.actualizarFavorito("r-social", "USER#ana", esFavorito = true)

        val actualizada = dao.observarPorId("r-social", "USER#ana").first()!!.toDomain()
        assertEquals(5, actualizada.likesCount)
        assertTrue(actualizada.leDiLike)
        assertTrue(actualizada.esFavorito)
        assertEquals(listOf("r-social"), dao.observarFavoritos("USER#ana").first().toDomainList().map { it.id })

        // Al eliminar la receta, ON DELETE CASCADE elimina también su estado privado
        dao.eliminarReceta("r-social")
        assertNull(dao.observarPorId("r-social", "USER#ana").first())
        assertNull(dao.obtenerEstadoUsuario("USER#ana", "r-social"))
        assertTrue(dao.observarFavoritos("USER#ana").first().isEmpty())
    }

    @Test
    fun test04_reemplazoDeCatalogoEliminaRecetasRemovidasDelServidor() = runBlocking {
        val r1 = recetaEjemplo("r-1", "Receta Uno", actualizadaEn = "2026-12-01T10:00:00Z")
        val r2 = recetaEjemplo("r-2", "Receta Dos", actualizadaEn = "2026-12-01T12:00:00Z")
        dao.reemplazarCatalogo(
            actorKey = "ANON",
            recetas = listOf(r1.toEntity(true), r2.toEntity(true)),
            estados = listOf(r1.toEstadoUsuarioEntity("ANON"), r2.toEstadoUsuarioEntity("ANON")),
        )
        assertEquals(listOf("r-2", "r-1"), dao.observarCatalogo("ANON").first().toDomainList().map { it.id })

        // El servidor ya solo devuelve r-2
        dao.reemplazarCatalogo(
            actorKey = "ANON",
            recetas = listOf(r2.toEntity(true)),
            estados = listOf(r2.toEstadoUsuarioEntity("ANON")),
        )
        assertEquals(listOf("r-2"), dao.observarCatalogo("ANON").first().toDomainList().map { it.id })
        assertNull(dao.obtenerPorId("r-1", "ANON"))
    }

    @Test
    fun test05_migracionV1AV2_preservaDatosExistentesYValidaEsquemaRoom() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "recetario_migration_v1_v2_test.db"
        context.deleteDatabase(dbName)

        val converters = RecetarioTypeConverters()
        val ingredientesV1Json = converters.fromIngredientesList(
            listOf(
                IngredienteLocal("Chile poblano", "4", "piezas"),
                IngredienteLocal("Queso panela", "200", "g"),
            ),
        )
        val pasosV1Json = converters.fromPasosList(
            listOf(
                "Asar, pelar y desvenar los chiles poblanos.",
                "Rellenar con queso panela y servir con caldillo.",
            ),
        )

        // 1) Crear físicamente la base de datos SQLite en versión 1 (esquema exacto pre-Follow)
        val v1Helper = object : SQLiteOpenHelper(context, dbName, null, 1) {
            override fun onCreate(db: SQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `recetas` (`id` TEXT NOT NULL, `titulo` TEXT NOT NULL, `descripcion` TEXT NOT NULL, `categoria` TEXT NOT NULL, `tiempoMinutos` INTEGER NOT NULL, `porciones` INTEGER NOT NULL, `ingredientes` TEXT NOT NULL, `pasos` TEXT NOT NULL, `creadaEn` TEXT NOT NULL, `actualizadaEn` TEXT NOT NULL, `imagenUrl` TEXT, `imagenPublicId` TEXT, `likesCount` INTEGER NOT NULL, `enCatalogoPublico` INTEGER NOT NULL, `actualizadoLocalEn` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `receta_estado_usuario` (`actorKey` TEXT NOT NULL, `recetaId` TEXT NOT NULL, `esPropia` INTEGER NOT NULL, `esFavorito` INTEGER NOT NULL, `leDiLike` INTEGER NOT NULL, `favorita` INTEGER NOT NULL, `enMisRecetas` INTEGER NOT NULL, `enFavoritos` INTEGER NOT NULL, PRIMARY KEY(`actorKey`, `recetaId`), FOREIGN KEY(`recetaId`) REFERENCES `recetas`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_receta_estado_usuario_recetaId` ON `receta_estado_usuario` (`recetaId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_receta_estado_usuario_actorKey_esPropia_enMisRecetas` ON `receta_estado_usuario` (`actorKey`, `esPropia`, `enMisRecetas`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_receta_estado_usuario_actorKey_esFavorito_enFavoritos` ON `receta_estado_usuario` (`actorKey`, `esFavorito`, `enFavoritos`)")
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }

        v1Helper.writableDatabase.use { dbV1 ->
            dbV1.execSQL(
                """
                INSERT INTO recetas (
                    id, titulo, descripcion, categoria, tiempoMinutos, porciones,
                    ingredientes, pasos, creadaEn, actualizadaEn, imagenUrl, imagenPublicId,
                    likesCount, enCatalogoPublico, actualizadoLocalEn
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                arrayOf(
                    "r-v1-legacy",
                    "Chiles Rellenos de la Abuela",
                    "Receta cacheada antes de actualizar a Room v2.",
                    "comida",
                    50,
                    4,
                    ingredientesV1Json,
                    pasosV1Json,
                    "2026-11-28T10:00:00Z",
                    "2026-12-01T15:00:00Z",
                    "https://res.cloudinary.com/demo/image/upload/v1/chiles.jpg",
                    "recetario/chiles",
                    14,
                    1,
                    1_700_000_000_000L,
                ),
            )
            dbV1.execSQL(
                """
                INSERT INTO receta_estado_usuario (
                    actorKey, recetaId, esPropia, esFavorito, leDiLike, favorita, enMisRecetas, enFavoritos
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                arrayOf("USER#ana", "r-v1-legacy", 1, 1, 1, 1, 1, 1),
            )
        }
        v1Helper.close()

        // 2) Abrir con Room v3 usando exclusivamente MIGRATION_1_2 y MIGRATION_2_3 (sin fallback destructivo)
        val dbMigrada = Room.databaseBuilder(context, RecetarioDatabase::class.java, dbName)
            .addMigrations(RecetarioDatabase.MIGRATION_1_2, RecetarioDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()

        try {
            val daoMigrado = dbMigrada.recetaDao()

            // Room validó automáticamente el esquema completo v3 al abrir la BD.
            // Verificar que la receta v1, sus ingredientes, pasos y estado privado se conservaron intactos:
            val recetaMigrada = daoMigrado.observarPorId("r-v1-legacy", "USER#ana").first()?.toDomain()
            assertNotNull(recetaMigrada)
            assertEquals("Chiles Rellenos de la Abuela", recetaMigrada!!.titulo)
            assertEquals(50, recetaMigrada.tiempoMinutos)
            assertEquals(14, recetaMigrada.likesCount)
            assertTrue(recetaMigrada.esPropia)
            assertTrue(recetaMigrada.esFavorito)
            assertTrue(recetaMigrada.leDiLike)
            assertFalse(recetaMigrada.siguiendoAutor)
            assertEquals(2, recetaMigrada.ingredientes.size)
            assertEquals(Ingrediente("Chile poblano", "4", "piezas"), recetaMigrada.ingredientes[0])
            assertEquals(Ingrediente("Queso panela", "200", "g"), recetaMigrada.ingredientes[1])
            assertEquals(2, recetaMigrada.pasos.size)
            assertEquals("Rellenar con queso panela y servir con caldillo.", recetaMigrada.pasos[1])

            // Las nuevas columnas opcionales de autor llegan como null para registros previos a v2
            assertNull(recetaMigrada.autorId)
            assertNull(recetaMigrada.autorNombre)

            // El aislamiento por usuario se mantiene tras la migración
            val vistaVisitante = daoMigrado.observarPorId("r-v1-legacy", "ANON").first()?.toDomain()
            assertNotNull(vistaVisitante)
            assertFalse(vistaVisitante!!.esPropia)
            assertFalse(vistaVisitante.esFavorito)
            assertFalse(vistaVisitante.leDiLike)
            assertFalse(vistaVisitante.siguiendoAutor)

            // También es posible guardar nuevas recetas con autorId y autorNombre en la BD migrada
            val nuevaConAutor = recetaEjemplo("r-v2-nueva", "Enfrijoladas de Autor")
            daoMigrado.guardarRecetaIndividual(
                receta = nuevaConAutor.toEntity(enCatalogoPublico = true),
                estado = nuevaConAutor.toEstadoUsuarioEntity("USER#ana"),
            )
            val recuperadaV2 = daoMigrado.observarPorId("r-v2-nueva", "USER#ana").first()?.toDomain()
            assertEquals("chef-autor-r-v2-nueva", recuperadaV2?.autorId)
            assertEquals("Chef Autor r-v2-nueva", recuperadaV2?.autorNombre)
        } finally {
            dbMigrada.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun test06_migracionV2AV3_preservaDatos_consistenciaEntreRecetasYPersistenciaTrasReinicio() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "recetario_migration_v2_v3_test.db"
        context.deleteDatabase(dbName)

        val converters = RecetarioTypeConverters()
        val ingredientesJson = converters.fromIngredientesList(
            listOf(IngredienteLocal("Masa", "500", "g")),
        )
        val pasosJson = converters.fromPasosList(
            listOf("Preparar la mezcla y cocinar a fuego medio."),
        )

        // 1) Crear físicamente la base de datos SQLite en versión 2 (esquema exacto pre-Follow remoto)
        val v2Helper = object : SQLiteOpenHelper(context, dbName, null, 2) {
            override fun onCreate(db: SQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `recetas` (`id` TEXT NOT NULL, `titulo` TEXT NOT NULL, `descripcion` TEXT NOT NULL, `categoria` TEXT NOT NULL, `tiempoMinutos` INTEGER NOT NULL, `porciones` INTEGER NOT NULL, `ingredientes` TEXT NOT NULL, `pasos` TEXT NOT NULL, `creadaEn` TEXT NOT NULL, `actualizadaEn` TEXT NOT NULL, `imagenUrl` TEXT, `imagenPublicId` TEXT, `likesCount` INTEGER NOT NULL, `enCatalogoPublico` INTEGER NOT NULL, `actualizadoLocalEn` INTEGER NOT NULL, `autorId` TEXT, `autorNombre` TEXT, PRIMARY KEY(`id`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `receta_estado_usuario` (`actorKey` TEXT NOT NULL, `recetaId` TEXT NOT NULL, `esPropia` INTEGER NOT NULL, `esFavorito` INTEGER NOT NULL, `leDiLike` INTEGER NOT NULL, `favorita` INTEGER NOT NULL, `enMisRecetas` INTEGER NOT NULL, `enFavoritos` INTEGER NOT NULL, PRIMARY KEY(`actorKey`, `recetaId`), FOREIGN KEY(`recetaId`) REFERENCES `recetas`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_receta_estado_usuario_recetaId` ON `receta_estado_usuario` (`recetaId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_receta_estado_usuario_actorKey_esPropia_enMisRecetas` ON `receta_estado_usuario` (`actorKey`, `esPropia`, `enMisRecetas`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_receta_estado_usuario_actorKey_esFavorito_enFavoritos` ON `receta_estado_usuario` (`actorKey`, `esFavorito`, `enFavoritos`)")
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }

        v2Helper.writableDatabase.use { dbV2 ->
            fun insertarRecetaV2(id: String, titulo: String, autorId: String, autorNombre: String) {
                dbV2.execSQL(
                    """
                    INSERT INTO recetas (
                        id, titulo, descripcion, categoria, tiempoMinutos, porciones,
                        ingredientes, pasos, creadaEn, actualizadaEn, imagenUrl, imagenPublicId,
                        likesCount, enCatalogoPublico, actualizadoLocalEn, autorId, autorNombre
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """.trimIndent(),
                    arrayOf(
                        id, titulo, "Desc $titulo", "comida", 30, 4,
                        ingredientesJson, pasosJson,
                        "2026-12-01T10:00:00Z", "2026-12-02T10:00:00Z",
                        null, null, 8, 1, 1_700_000_000_000L, autorId, autorNombre,
                    ),
                )
                dbV2.execSQL(
                    """
                    INSERT INTO receta_estado_usuario (
                        actorKey, recetaId, esPropia, esFavorito, leDiLike, favorita, enMisRecetas, enFavoritos
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """.trimIndent(),
                    arrayOf("USER#ana", id, 0, 1, 0, 0, 0, 1),
                )
            }

            // Dos recetas del mismo autor y una de otro autor
            insertarRecetaV2("r-sofia-1", "Mole de Sofía", "chef-sofia", "Chef Sofía")
            insertarRecetaV2("r-sofia-2", "Enchiladas de Sofía", "chef-sofia", "Chef Sofía")
            insertarRecetaV2("r-luis-1", "Pozole de Luis", "chef-luis", "Chef Luis")
        }
        v2Helper.close()

        // 2) Abrir con Room v3 usando exclusivamente MIGRATION_2_3 (sin fallback destructivo)
        val dbV3 = Room.databaseBuilder(context, RecetarioDatabase::class.java, dbName)
            .addMigrations(RecetarioDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()

        try {
            val recetaDaoV3 = dbV3.recetaDao()
            val seguimientoDaoV3 = dbV3.seguimientoDao()

            // Datos v2 intactos y siguiendoAutor = false por defecto
            val sofia1Inicial = recetaDaoV3.observarPorId("r-sofia-1", "USER#ana").first()?.toDomain()
            assertNotNull(sofia1Inicial)
            assertEquals("chef-sofia", sofia1Inicial!!.autorId)
            assertEquals("Chef Sofía", sofia1Inicial.autorNombre)
            assertTrue(sofia1Inicial.esFavorito)
            assertFalse(sofia1Inicial.siguiendoAutor)

            // Confirmar seguimiento a chef-sofia -> consistencia en ambas recetas del mismo autor
            seguimientoDaoV3.upsert(
                SeguimientoEntity(
                    actorKey = "USER#ana",
                    autorId = "chef-sofia",
                    autorNombre = "Chef Sofía",
                    siguiendoDesde = "2026-12-03T12:00:00Z",
                    actualizadoLocalEn = 1_700_000_001_000L,
                ),
            )
            recetaDaoV3.actualizarSiguiendoPorAutor("USER#ana", "chef-sofia", siguiendo = true)

            assertTrue(recetaDaoV3.observarPorId("r-sofia-1", "USER#ana").first()!!.toDomain().siguiendoAutor)
            assertTrue(recetaDaoV3.observarPorId("r-sofia-2", "USER#ana").first()!!.toDomain().siguiendoAutor)
            assertFalse(recetaDaoV3.observarPorId("r-luis-1", "USER#ana").first()!!.toDomain().siguiendoAutor)

            // Aislamiento de usuario: USER#otro y ANON no heredan el seguimiento de USER#ana
            assertNull(seguimientoDaoV3.observarSeguimiento("USER#otro", "chef-sofia").first())
            assertFalse(recetaDaoV3.observarPorId("r-sofia-1", "USER#otro").first()!!.toDomain().siguiendoAutor)
            assertFalse(recetaDaoV3.observarPorId("r-sofia-1", "ANON").first()!!.toDomain().siguiendoAutor)
        } finally {
            dbV3.close()
        }

        // 3) Simular reinicio completo de la app reabriendo la BD desde disco
        val dbTrasReinicio = Room.databaseBuilder(context, RecetarioDatabase::class.java, dbName)
            .addMigrations(RecetarioDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()

        try {
            val segPersistido = dbTrasReinicio.seguimientoDao().observarSeguimiento("USER#ana", "chef-sofia").first()
            assertNotNull(segPersistido)
            assertEquals("Chef Sofía", segPersistido?.autorNombre)
            assertTrue(dbTrasReinicio.recetaDao().observarPorId("r-sofia-1", "USER#ana").first()!!.toDomain().siguiendoAutor)
            assertTrue(dbTrasReinicio.recetaDao().observarPorId("r-sofia-2", "USER#ana").first()!!.toDomain().siguiendoAutor)
            assertFalse(dbTrasReinicio.recetaDao().observarPorId("r-luis-1", "USER#ana").first()!!.toDomain().siguiendoAutor)
        } finally {
            dbTrasReinicio.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun reemplazarSiguiendoPorAutores_limpiaEstadosObsoletosSinAfectarOtrosActores() = runBlocking {
        val rSofia = recetaEjemplo("r-sofia", "Mole").copy(autorId = "chef-sofia", autorNombre = "Chef Sofía")
        val rDiego = recetaEjemplo("r-diego", "Ceviche").copy(autorId = "chef-diego", autorNombre = "Chef Diego")
        dao.guardarRecetaIndividual(rSofia.toEntity(true), rSofia.toEstadoUsuarioEntity("USER#ana").copy(siguiendoAutor = true))
        dao.guardarRecetaIndividual(rDiego.toEntity(true), rDiego.toEstadoUsuarioEntity("USER#ana").copy(siguiendoAutor = true))
        dao.guardarRecetaIndividual(rSofia.toEntity(true), rSofia.toEstadoUsuarioEntity("USER#luis").copy(siguiendoAutor = true))

        // Ana deja de seguir a chef-sofia y conserva solo chef-diego
        dao.reemplazarSiguiendoPorAutores("USER#ana", listOf("chef-diego"))

        assertFalse(dao.observarPorId("r-sofia", "USER#ana").first()!!.toDomain().siguiendoAutor)
        assertTrue(dao.observarPorId("r-diego", "USER#ana").first()!!.toDomain().siguiendoAutor)
        // Aislamiento: USER#luis conserva su estado intacto
        assertTrue(dao.observarPorId("r-sofia", "USER#luis").first()!!.toDomain().siguiendoAutor)
    }

    @Test
    fun migracionV1aV2_preservaDatosExistentesYAgregaColumnasDeAutorSinFallbackDestructivo() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "recetario_migracion_v1_v2_test.db"
        context.deleteDatabase(dbName)

        val helperV1 = object : SQLiteOpenHelper(context, dbName, null, 1) {
            override fun onCreate(db: SQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `recetas` (`id` TEXT NOT NULL, `titulo` TEXT NOT NULL, `descripcion` TEXT NOT NULL, `categoria` TEXT NOT NULL, `tiempoMinutos` INTEGER NOT NULL, `porciones` INTEGER NOT NULL, `ingredientes` TEXT NOT NULL, `pasos` TEXT NOT NULL, `creadaEn` TEXT NOT NULL, `actualizadaEn` TEXT NOT NULL, `imagenUrl` TEXT, `imagenPublicId` TEXT, `likesCount` INTEGER NOT NULL, `enCatalogoPublico` INTEGER NOT NULL, `actualizadoLocalEn` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `receta_estado_usuario` (`actorKey` TEXT NOT NULL, `recetaId` TEXT NOT NULL, `esPropia` INTEGER NOT NULL, `esFavorito` INTEGER NOT NULL, `leDiLike` INTEGER NOT NULL, `favorita` INTEGER NOT NULL, `enMisRecetas` INTEGER NOT NULL, `enFavoritos` INTEGER NOT NULL, PRIMARY KEY(`actorKey`, `recetaId`), FOREIGN KEY(`recetaId`) REFERENCES `recetas`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
            }
            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }

        try {
            helperV1.writableDatabase.use { db ->
                db.execSQL(
                    "INSERT INTO recetas VALUES ('r-v1-a-v2','Enchiladas Verdes','Clásicas','comida',35,4,'[]','[]','2026-11-20T10:00:00Z','2026-11-20T10:00:00Z',NULL,NULL,7,1,1700000000000)",
                )
            }
            helperV1.close()

            // Ejecutamos MIGRATION_1_2 sobre SupportSQLiteDatabase real mediante FrameworkSQLiteOpenHelperFactory
            val configV2 = androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(2) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(
                        db: androidx.sqlite.db.SupportSQLiteDatabase,
                        oldVersion: Int,
                        newVersion: Int,
                    ) {
                        assertEquals(1, oldVersion)
                        assertEquals(2, newVersion)
                        RecetarioDatabase.MIGRATION_1_2.migrate(db)
                    }
                })
                .build()
            val openHelperV2 = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory().create(configV2)
            openHelperV2.use { helper ->
                val dbV2 = helper.writableDatabase
                dbV2.query("SELECT titulo, autorId, autorNombre FROM recetas WHERE id = 'r-v1-a-v2'").use { c ->
                    assertTrue(c.moveToFirst())
                    assertEquals("Enchiladas Verdes", c.getString(0))
                    assertTrue(c.isNull(1))
                    assertTrue(c.isNull(2))
                }
            }
        } finally {
            helperV1.close()
            context.deleteDatabase(dbName)
        }
    }
}
