package com.perezgomez.recetario.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Implementación Android (API 24+) de [ObservadorConectividad] basada en [ConnectivityManager].
 * Notifica de forma reactiva el estado de red y emite un evento en [reconexion] cuando
 * el dispositivo recupera conectividad tras haber estado offline.
 */
@Singleton
class AndroidObservadorConectividad @Inject constructor(
    @ApplicationContext context: Context,
) : ObservadorConectividad {

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val lock = Any()
    private val redesConInternet = mutableSetOf<Network>()

    private val _estaConectado = MutableStateFlow(consultarRedActiva())
    override val estaConectado: StateFlow<Boolean> = _estaConectado.asStateFlow()

    private val _reconexion = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    override val reconexion: Flow<Unit> = _reconexion.asSharedFlow()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            actualizarRed(network, disponible = true)
        }

        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            val tieneInternet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            actualizarRed(network, disponible = tieneInternet)
        }

        override fun onLost(network: Network) {
            actualizarRed(network, disponible = false)
        }

        override fun onUnavailable() {
            synchronized(lock) {
                redesConInternet.clear()
                actualizarEstado(conectadoAhora = false)
            }
        }
    }

    init {
        runCatching {
            connectivityManager?.registerDefaultNetworkCallback(callback)
        }
    }

    private fun actualizarRed(network: Network, disponible: Boolean) {
        synchronized(lock) {
            if (disponible) {
                redesConInternet.add(network)
            } else {
                redesConInternet.remove(network)
            }
            actualizarEstado(conectadoAhora = redesConInternet.isNotEmpty() || consultarRedActiva())
        }
    }

    private fun actualizarEstado(conectadoAhora: Boolean) {
        val estabaConectado = _estaConectado.value
        _estaConectado.value = conectadoAhora
        if (!estabaConectado && conectadoAhora) {
            _reconexion.tryEmit(Unit)
        }
    }

    private fun consultarRedActiva(): Boolean {
        val cm = connectivityManager ?: return true
        val redActiva = cm.activeNetwork ?: return false
        val capacidades = cm.getNetworkCapabilities(redActiva) ?: return false
        return capacidades.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
