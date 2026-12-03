package com.perezgomez.recetario.features.auth.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.perezgomez.recetario.core.ui.components.CampoTexto
import com.perezgomez.recetario.features.auth.domain.entities.RolUsuario
import com.perezgomez.recetario.features.auth.presentation.viewmodels.RegisterViewModel
import com.perezgomez.recetario.ui.theme.BordeEditorial
import com.perezgomez.recetario.ui.theme.CremaPapel
import com.perezgomez.recetario.ui.theme.CremaVainilla
import com.perezgomez.recetario.ui.theme.RecetarioTheme
import com.perezgomez.recetario.ui.theme.RojoCereza
import com.perezgomez.recetario.ui.theme.RojoError
import com.perezgomez.recetario.ui.theme.RosaErrorFondo
import com.perezgomez.recetario.ui.theme.RosaFresa
import com.perezgomez.recetario.ui.theme.RosaFresaSuave
import com.perezgomez.recetario.ui.theme.TextoPrincipal
import com.perezgomez.recetario.ui.theme.TextoSecundario

@Composable
fun RegisterScreen(
    viewModel: RegisterViewModel,
    onRegistrado: () -> Unit,
    onVolver: () -> Unit,
    onContinuarComoVisitante: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.registrado) {
        if (state.registrado) onRegistrado()
    }

    RegisterContent(
        state = state,
        onNombreChange = viewModel::onNombreChange,
        onCorreoChange = viewModel::onCorreoChange,
        onPasswordChange = viewModel::onPasswordChange,
        onConfirmacionChange = viewModel::onConfirmacionChange,
        onRolSelected = viewModel::onRolSelected,
        onRegistrar = viewModel::onRegistrar,
        onVolver = onVolver,
        onContinuarComoVisitante = onContinuarComoVisitante,
    )
}

@Composable
fun RegisterContent(
    state: RegisterUiState,
    onNombreChange: (String) -> Unit,
    onCorreoChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onConfirmacionChange: (String) -> Unit,
    onRolSelected: (RolUsuario) -> Unit = {},
    onRegistrar: () -> Unit,
    onVolver: () -> Unit,
    onContinuarComoVisitante: () -> Unit = {},
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = CremaVainilla,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
        ) {
            // Cenefa festoneada superior (Pattern / Mantelería Rosa)
            CenefaManteleriaFestoneada(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding(),
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // TopBar con botón Volver y logo
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(
                        onClick = onVolver,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver",
                            tint = RojoCereza,
                        )
                    }

                    Text(
                        text = "recetario.",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = RojoCereza,
                    )

                    Spacer(modifier = Modifier.size(36.dp))
                }

                Spacer(modifier = Modifier.height(2.dp))

                // Encabezado editorial: "Crea tu / recetario."
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Crea tu",
                        style = MaterialTheme.typography.displayMedium.copy(
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Normal,
                        ),
                        color = RojoCereza,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "recetario.",
                        style = MaterialTheme.typography.displayMedium.copy(
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Normal,
                            fontStyle = FontStyle.Italic,
                        ),
                        color = RojoCereza,
                        textAlign = TextAlign.Center,
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = "Guarda recetas con fotografía, escucha pasos y conserva favoritos.",
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                        color = TextoSecundario,
                        textAlign = TextAlign.Center,
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Tarjeta blanca de formulario
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, BordeEditorial),
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        CampoTexto(
                            valor = state.nombre,
                            onValorChange = onNombreChange,
                            etiqueta = "Nombre",
                            error = state.nombreError,
                            habilitado = !state.cargando,
                        )

                        CampoTexto(
                            valor = state.correo,
                            onValorChange = onCorreoChange,
                            etiqueta = "Correo",
                            error = state.correoError,
                            tipoTeclado = KeyboardType.Email,
                            habilitado = !state.cargando,
                        )

                        CampoTexto(
                            valor = state.password,
                            onValorChange = onPasswordChange,
                            etiqueta = "Contraseña",
                            error = state.passwordError,
                            esPassword = true,
                            habilitado = !state.cargando,
                        )

                        CampoTexto(
                            valor = state.confirmacion,
                            onValorChange = onConfirmacionChange,
                            etiqueta = "Confirmar contraseña",
                            error = state.confirmacionError,
                            esPassword = true,
                            habilitado = !state.cargando,
                        )

                        // Selector obligatorio de tipo de cuenta (EXPLORADOR / COCINERO)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "TIPO DE CUENTA",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    letterSpacing = 1.1.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = RojoCereza,
                            )

                            OpcionRolRegistro(
                                titulo = "Explorador",
                                descripcion = "Descubre recetas, guarda favoritos y sigue cocineros.",
                                icono = Icons.Default.Explore,
                                seleccionado = state.rolSeleccionado == RolUsuario.EXPLORADOR,
                                habilitado = !state.cargando,
                                onClick = { onRolSelected(RolUsuario.EXPLORADOR) },
                            )

                            OpcionRolRegistro(
                                titulo = "Cocinero",
                                descripcion = "Además de explorar, puede publicar y gestionar sus propias recetas.",
                                icono = Icons.Default.Restaurant,
                                seleccionado = state.rolSeleccionado == RolUsuario.COCINERO,
                                habilitado = !state.cargando,
                                onClick = { onRolSelected(RolUsuario.COCINERO) },
                            )

                            if (state.rolError != null) {
                                Text(
                                    text = state.rolError,
                                    color = RojoError,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }

                        if (state.error != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = RosaErrorFondo,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = state.error,
                                    color = RojoError,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }

                        Button(
                            onClick = onRegistrar,
                            enabled = !state.cargando,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RojoCereza,
                                contentColor = Color.White,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                        ) {
                            if (state.cargando) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = CremaVainilla,
                                )
                            } else {
                                Text(
                                    text = "Crear cuenta",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                )
                            }
                        }
                    }
                }

                // Enlace "¿Ya tienes cuenta? Inicia sesión"
                TextButton(
                    onClick = onVolver,
                    enabled = !state.cargando,
                    modifier = Modifier.padding(bottom = 12.dp),
                ) {
                    Text(
                        text = "¿Ya tienes cuenta? Inicia sesión",
                        color = RojoCereza,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            textDecoration = TextDecoration.Underline,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun OpcionRolRegistro(
    titulo: String,
    descripcion: String,
    icono: ImageVector,
    seleccionado: Boolean,
    habilitado: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (seleccionado) RosaFresaSuave else CremaPapel,
        border = BorderStroke(
            width = if (seleccionado) 1.5.dp else 1.dp,
            color = if (seleccionado) RojoCereza else BordeEditorial,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 60.dp)
            .clip(RoundedCornerShape(14.dp))
            .selectable(
                selected = seleccionado,
                enabled = habilitado,
                role = Role.RadioButton,
                onClick = onClick,
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = if (seleccionado) Color.White else RosaFresaSuave,
                border = BorderStroke(1.dp, if (seleccionado) RojoCereza else RosaFresa),
                modifier = Modifier.size(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icono,
                        contentDescription = null,
                        tint = RojoCereza,
                        modifier = Modifier.size(20.dp),
                    )
                }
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
                    text = descripcion,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextoSecundario,
                )
            }
            Icon(
                imageVector = if (seleccionado) Icons.Default.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (seleccionado) RojoCereza else TextoSecundario,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun RegisterScreenPreview() {
    RecetarioTheme {
        RegisterContent(
            state = RegisterUiState(
                nombre = "Sofía",
                correo = "sofia@cocina.mx",
                rolSeleccionado = RolUsuario.COCINERO,
            ),
            onNombreChange = {},
            onCorreoChange = {},
            onPasswordChange = {},
            onConfirmacionChange = {},
            onRolSelected = {},
            onRegistrar = {},
            onVolver = {},
        )
    }
}
