package com.burton.mqtt.ui.plugs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.burton.mqtt.data.api.ApiException
import com.burton.mqtt.data.api.MqttApi
import com.burton.mqtt.di.SignedOutBus
import com.burton.mqtt.domain.Plug
import com.burton.mqtt.ui.components.EmptyStateCard
import com.burton.mqtt.ui.theme.BurtonCharcoal
import com.burton.mqtt.ui.theme.BurtonIvory
import com.burton.mqtt.ui.theme.BurtonLine
import com.burton.mqtt.ui.theme.BurtonMute
import com.burton.mqtt.ui.theme.BurtonSand
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

data class PlugsUi(
    val plugs: List<Plug> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
    val switching: Set<String> = emptySet(),
)

@HiltViewModel
class PlugsViewModel @Inject constructor(
    private val api: MqttApi,
    private val signedOut: SignedOutBus,
) : ViewModel() {
    private val _ui = MutableStateFlow(PlugsUi())
    val ui = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            while (isActive) {
                refresh()
                delay(4_000)
            }
        }
    }

    fun toggle(plug: Plug, on: Boolean) {
        if (!plug.online || plug.id in _ui.value.switching) return
        _ui.update { it.copy(switching = it.switching + plug.id, error = null) }
        viewModelScope.launch {
            try {
                api.switch(plug.id, on)
                _ui.update { state ->
                    state.copy(
                        switching = state.switching - plug.id,
                        plugs = state.plugs.map { item ->
                            if (item.id == plug.id) item.copy(output = on) else item
                        },
                    )
                }
            } catch (error: Exception) {
                note(error)
                _ui.update { it.copy(switching = it.switching - plug.id) }
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            api.logout()
            signedOut.emit()
        }
    }

    private suspend fun refresh() {
        try {
            val plugs = api.listPlugs()
            _ui.update { it.copy(plugs = plugs, loading = false, error = null) }
        } catch (error: Exception) {
            note(error)
            _ui.update { it.copy(loading = false) }
        }
    }

    private fun note(error: Exception) {
        if (error is ApiException && error.code == 401) {
            signedOut.emit()
            return
        }
        _ui.update { it.copy(error = error.message ?: "Could not load plugs.") }
    }
}

@Composable
fun PlugsScreen(
    onFind: () -> Unit,
    viewModel: PlugsViewModel = hiltViewModel(),
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 20.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                "Plugs",
                style = MaterialTheme.typography.headlineLarge,
                color = BurtonIvory,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = viewModel::signOut) {
                Text("Sign out", color = BurtonMute)
            }
        }
        when {
            ui.loading && ui.plugs.isEmpty() -> Text("Loading plugs", color = BurtonMute)
            ui.plugs.isEmpty() -> EmptyStateCard(
                title = "No plugs yet",
                action = "Find a plug",
                onClick = onFind,
            )
            else -> {
                TextButton(onClick = onFind, modifier = Modifier.align(Alignment.Start)) {
                    Text("Find a plug", color = BurtonSand, style = MaterialTheme.typography.bodyLarge)
                }
                ui.plugs.forEach { plug ->
                    PlugRow(
                        plug = plug,
                        enabled = plug.online && plug.id !in ui.switching,
                        onToggle = { viewModel.toggle(plug, it) },
                    )
                }
            }
        }
        ui.error?.let { Text(it, color = BurtonMute, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun PlugRow(plug: Plug, enabled: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(BurtonCharcoal, RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(plug.name, style = MaterialTheme.typography.titleMedium, color = BurtonIvory)
            Text(statusLine(plug), style = MaterialTheme.typography.bodyMedium, color = BurtonMute)
        }
        Switch(
            checked = plug.output == true,
            onCheckedChange = onToggle,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = BurtonIvory,
                checkedTrackColor = BurtonSand,
                uncheckedThumbColor = BurtonMute,
                uncheckedTrackColor = BurtonLine,
                disabledCheckedTrackColor = BurtonLine,
                disabledUncheckedTrackColor = BurtonLine,
            ),
        )
    }
}

internal fun statusLine(plug: Plug): String {
    if (!plug.online) return "Offline"
    val watts = plug.apower?.let { power ->
        val tenths = (power * 10).roundToInt() / 10.0
        if (tenths == tenths.toInt().toDouble()) "${tenths.toInt()} W" else "$tenths W"
    }
    return if (watts == null) "Online" else "Online · $watts"
}
