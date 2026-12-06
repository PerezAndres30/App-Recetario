package com.perezgomez.recetario.features.contacto.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.perezgomez.recetario.core.ui.components.CampoTexto
import com.perezgomez.recetario.core.ui.components.HeroCulinarioEditorial
import com.perezgomez.recetario.core.ui.components.SelloEditorial
import com.perezgomez.recetario.core.ui.components.SeparadorOndulado
import com.perezgomez.recetario.features.auth.domain.entities.RolUsuario
import com.perezgomez.recetario.features.contacto.domain.entities.CanalContactoDirecto
import com.perezgomez.recetario.features.contacto.presentation.intents.ContactoIntentBuilder
import com.perezgomez.recetario.features.contacto.presentation.viewmodels.ContactoViewModel
import com.perezgomez.recetario.ui.theme.BordeEditorial
import com.perezgomez.recetario.ui.theme.CremaCalida
import com.perezgomez.recetario.ui.theme.CremaPapel
import com.perezgomez.recetario.ui.theme.CremaVainilla
import com.perezgomez.recetario.ui.theme.RecetarioTheme
import com.perezgomez.recetario.ui.theme.RojoCereza
import com.perezgomez.recetario.ui.theme.RojoError
import com.perezgomez.recetario.ui.theme.RosaFresa
import com.perezgomez.recetario.ui.theme.RosaFresaSuave
import com.perezgomez.recetario.ui.theme.TextoPrincipal
import com.perezgomez.recetario.ui.theme.TextoSecundario

@Composable
fun ContactoScreen(
    viewModel: ContactoViewModel,
    onVolver: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(state.mensajeSnackbar) {
        state.mensajeSnackbar?.let { mensaje ->
            snackbarHostState.showSnackbar(mensaje)
            viewModel.onMensajeSnackbarMostrado()
        }
    }

    LaunchedEffect(state.accionIntentPendiente) {
        val accion = state.accionIntentPendiente ?: return@LaunchedEffect
        viewModel.onAccionIntentConsumida()
        ContactoIntentBuilder.lanzar(context, accion)
            .onFailure { e ->
                viewModel.onErrorAlAbrirCanal(
                    e.message ?: "No se pudo abrir la aplicación de contacto.",
                )
            }
    }

    ContactoContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onVolver = onVolver,
        onNombreChange = viewModel::onNombreChange,
        onCorreoChange = viewModel::onCorreoChange,
        onAsuntoChange = viewModel::onAsuntoChange,
        onMensajeChange = viewModel::onMensajeChange,
        onEnviar = viewModel::onEnviar,
        onCanalDirectoClick = viewModel::onCanalDirectoClick,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactoContent(
    state: ContactoUiState,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onVolver: () -> Unit,
    onNombreChange: (String) -> Unit,
    onCorreoChange: (String) -> Unit,
    onAsuntoChange: (String) -> Unit,
    onMensajeChange: (String) -> Unit,
    onEnviar: () -> Unit,
    onCanalDirectoClick: (CanalContactoDirecto) -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val habilitado = !state.enviando

    Scaffold(
        containerColor = CremaVainilla,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = CremaPapel,
                    titleContentColor = RojoCereza,
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onVolver,
                        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver",
                            tint = TextoPrincipal,
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = "RECETARIO · SOPORTE",
                            style = MaterialTheme.typography.labelSmall.copy(
                                letterSpacing = 1.2.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = RojoCereza,
                        )
                        Text(
                            text = "Contáctame",
                            style = MaterialTheme.typography.headlineSmall,
                            color = TextoPrincipal,
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            val etiquetaSesion = when {
                !state.estaAutenticado -> "ACCESO VISITANTE"
                state.rolUsuario == RolUsuario.EXPLORADOR -> "SESIÓN DE EXPLORADOR"
                else -> "SESIÓN DE COCINERO"
            }

            HeroCulinarioEditorial(
                etiquetaSuperior = etiquetaSesion,
                titulo = "¿Tienes dudas o sugerencias?",
                subtitulo = "Escríbenos desde el formulario o utiliza nuestros canales directos de atención.",
                modifier = Modifier.clip(RoundedCornerShape(22.dp)),
            )

            // 01 · Formulario provisional de contacto
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CabeceraSeccionContacto(
                    numero = "01",
                    titulo = "Envíanos un mensaje",
                    subtitulo = "Todos los campos son obligatorios y se validan antes de enviarse.",
                )

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = CremaPapel,
                    border = BorderStroke(1.dp, BordeEditorial),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CampoTexto(
                            valor = state.nombre,
                            onValorChange = onNombreChange,
                            etiqueta = "Nombre",
                            error = state.errores.nombre,
                            habilitado = habilitado,
                        )

                        CampoTexto(
                            valor = state.correo,
                            onValorChange = onCorreoChange,
                            etiqueta = "Correo electrónico",
                            error = state.errores.correo,
                            tipoTeclado = KeyboardType.Email,
                            habilitado = habilitado,
                        )

                        CampoTexto(
                            valor = state.asunto,
                            onValorChange = onAsuntoChange,
                            etiqueta = "Asunto",
                            error = state.errores.asunto,
                            habilitado = habilitado,
                        )

                        CampoTexto(
                            valor = state.mensaje,
                            onValorChange = onMensajeChange,
                            etiqueta = "Mensaje",
                            error = state.errores.mensaje,
                            unaLinea = false,
                            lineasMinimas = 4,
                            habilitado = habilitado,
                        )

                        if (state.avisoFormulario != null) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (state.esErrorAviso) RosaFresaSuave else CremaCalida,
                                border = BorderStroke(
                                    1.dp,
                                    if (state.esErrorAviso) RojoCereza.copy(alpha = 0.4f) else BordeEditorial,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(12.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Info,
                                        contentDescription = null,
                                        tint = if (state.esErrorAviso) RojoError else RojoCereza,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = state.avisoFormulario,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (state.esErrorAviso) RojoError else TextoPrincipal,
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = {
                                focusManager.clearFocus()
                                onEnviar()
                            },
                            enabled = habilitado,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RojoCereza,
                                contentColor = Color.White,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 52.dp),
                        ) {
                            if (state.enviando) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Enviar mensaje",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                }
            }

            SeparadorOndulado(color = RosaFresa)

            // 02 · Canales directos mediante Android Intents
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CabeceraSeccionContacto(
                    numero = "02",
                    titulo = "Canales directos",
                    subtitulo = "Abre tu aplicación de correo, teléfono o WhatsApp en un toque.",
                )

                TarjetaCanalDirecto(
                    titulo = "Correo directo",
                    subtitulo = state.correoSoporte ?: "Pendiente de correo oficial",
                    icono = Icons.Default.Email,
                    disponible = !state.correoSoporte.isNullOrBlank(),
                    onClick = { onCanalDirectoClick(CanalContactoDirecto.CORREO) },
                )

                TarjetaCanalDirecto(
                    titulo = "Teléfono",
                    subtitulo = state.telefonoSoporte ?: "Pendiente de teléfono oficial",
                    icono = Icons.Default.Call,
                    disponible = !state.telefonoSoporte.isNullOrBlank(),
                    onClick = { onCanalDirectoClick(CanalContactoDirecto.TELEFONO) },
                )

                TarjetaCanalDirecto(
                    titulo = "WhatsApp",
                    subtitulo = state.whatsappSoporte ?: "Pendiente de WhatsApp oficial",
                    icono = Icons.AutoMirrored.Filled.Chat,
                    disponible = !state.whatsappSoporte.isNullOrBlank(),
                    onClick = { onCanalDirectoClick(CanalContactoDirecto.WHATSAPP) },
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun CabeceraSeccionContacto(
    numero: String,
    titulo: String,
    subtitulo: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = "$numero · CONTÁCTAME",
            style = MaterialTheme.typography.labelSmall.copy(
                letterSpacing = 1.2.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = RojoCereza,
        )
        Text(
            text = titulo,
            style = MaterialTheme.typography.headlineSmall,
            color = TextoPrincipal,
        )
        Text(
            text = subtitulo,
            style = MaterialTheme.typography.bodySmall,
            color = TextoSecundario,
        )
    }
}

@Composable
private fun TarjetaCanalDirecto(
    titulo: String,
    subtitulo: String,
    icono: ImageVector,
    disponible: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = CremaPapel,
        border = BorderStroke(1.dp, BordeEditorial),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = if (disponible) RosaFresaSuave else CremaCalida,
                border = BorderStroke(1.dp, if (disponible) RosaFresa else BordeEditorial),
                modifier = Modifier.size(44.dp),
            ) {
                Icon(
                    imageVector = icono,
                    contentDescription = null,
                    tint = if (disponible) RojoCereza else TextoSecundario,
                    modifier = Modifier.padding(10.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = titulo,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = TextoPrincipal,
                )
                Text(
                    text = subtitulo,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextoSecundario,
                )
            }
            SelloEditorial(
                texto = if (disponible) "Abrir" else "Pendiente",
                fondo = if (disponible) RosaFresaSuave else CremaCalida,
                textoColor = if (disponible) RojoCereza else TextoSecundario,
            )
        }
    }
}

@Preview(showBackground = true, showSystemUi = true, name = "Contáctame (Visitante)")
@Composable
private fun ContactoScreenPreview() {
    RecetarioTheme {
        ContactoContent(
            state = ContactoUiState(estaAutenticado = false),
            onVolver = {},
            onNombreChange = {},
            onCorreoChange = {},
            onAsuntoChange = {},
            onMensajeChange = {},
            onEnviar = {},
            onCanalDirectoClick = {},
        )
    }
}
