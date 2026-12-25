package com.example.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class NetworkStatus {
  ONLINE_UNMETERED,
  ONLINE_METERED,
  OFFLINE,
}

/**
 * Lifecycle-safe connectivity observer backed by ConnectivityManager.NetworkCallback
 * so UI banners and player quality caps adapt live to Wi-Fi / Metered / Offline changes.
 */
class NetworkMonitor(context: Context) {
  private val cm =
    context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
  private val _status = MutableStateFlow(currentStatus())
  val status: StateFlow<NetworkStatus> = _status.asStateFlow()

  private var registered = false

  private val callback =
    object : ConnectivityManager.NetworkCallback() {
      override fun onAvailable(network: Network) {
        _status.value = currentStatus()
      }

      override fun onLost(network: Network) {
        _status.value = currentStatus()
      }

      override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
        _status.value = classifyCapabilities(networkCapabilities)
      }
    }

  fun start() {
    val manager = cm ?: return
    if (registered) return
    _status.value = currentStatus()
    runCatching {
      manager.registerDefaultNetworkCallback(callback)
      registered = true
    }
  }

  fun stop() {
    val manager = cm ?: return
    if (!registered) return
    runCatching { manager.unregisterNetworkCallback(callback) }
    registered = false
  }

  fun currentStatus(): NetworkStatus {
    val manager = cm ?: return NetworkStatus.ONLINE_UNMETERED
    val active = manager.activeNetwork ?: return NetworkStatus.OFFLINE
    val caps = manager.getNetworkCapabilities(active) ?: return NetworkStatus.OFFLINE
    return classifyCapabilities(caps)
  }

  companion object {
    internal fun classifyCapabilities(caps: NetworkCapabilities): NetworkStatus {
      val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
      if (!hasInternet) return NetworkStatus.OFFLINE
      val isUnmetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
      return if (isUnmetered) NetworkStatus.ONLINE_UNMETERED else NetworkStatus.ONLINE_METERED
    }
  }
}

@Composable
fun rememberNetworkStatus(): NetworkStatus {
  val context = LocalContext.current
  val monitor = remember(context) { NetworkMonitor(context) }
  var status by remember(monitor) { mutableStateOf(monitor.currentStatus()) }
  DisposableEffect(monitor) {
    monitor.start()
    status = monitor.currentStatus()
    onDispose { monitor.stop() }
  }
  return status
}
