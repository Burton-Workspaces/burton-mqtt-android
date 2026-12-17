package com.burton.mqtt.ui.login

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.burton.mqtt.data.api.ApiException
import com.burton.mqtt.data.api.MqttApi
import com.burton.mqtt.data.api.SessionStore
import com.burton.mqtt.ui.theme.BurtonBlack
import com.burton.mqtt.ui.theme.BurtonDanger
import com.burton.mqtt.ui.theme.BurtonIvory
import com.burton.mqtt.ui.theme.BurtonLine
import com.burton.mqtt.ui.theme.BurtonMute
import com.burton.mqtt.ui.theme.BurtonSand
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LoginUi(
    val origin: String,
    val passphrase: String = "",
    val busy: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val api: MqttApi,
    session: SessionStore,
) : ViewModel() {
    private val _ui = MutableStateFlow(LoginUi(origin = session.origin))
    val ui = _ui.asStateFlow()

    fun origin(value: String) = _ui.update { it.copy(origin = value, error = null) }
    fun passphrase(value: String) = _ui.update { it.copy(passphrase = value, error = null) }

    fun signIn(onSignedIn: () -> Unit) {
        val state = _ui.value
        if (state.busy) return
        _ui.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                api.login(state.origin, state.passphrase)
                _ui.update { it.copy(busy = false, passphrase = "") }
                onSignedIn()
            } catch (error: Exception) {
                _ui.update {
                    it.copy(busy = false, error = (error as? ApiException)?.message ?: "Could not sign in.")
                }
            }
        }
    }
}

@Composable
fun LoginScreen(
    onSignedIn: () -> Unit,
    viewModel: LoginViewModel = hiltViewModel(),
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Burton MQTT", style = MaterialTheme.typography.headlineLarge, color = BurtonIvory)
        Text(
            "Sign in to enroll a Shelly Plug Gen4.",
            style = MaterialTheme.typography.bodyLarge,
            color = BurtonMute,
        )
        Spacer(Modifier.height(8.dp))
        BurtonField(
            value = ui.origin,
            onValueChange = viewModel::origin,
            label = "Server",
            keyboard = KeyboardType.Uri,
        )
        BurtonField(
            value = ui.passphrase,
            onValueChange = viewModel::passphrase,
            label = "Passphrase",
            keyboard = KeyboardType.Password,
            password = true,
        )
        ui.error?.let { message ->
            Text(message, color = BurtonDanger, style = MaterialTheme.typography.bodyMedium)
        }
        Button(
            onClick = { viewModel.signIn(onSignedIn) },
            enabled = !ui.busy && ui.passphrase.length >= 8 && ui.origin.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = BurtonSand,
                contentColor = BurtonBlack,
                disabledContainerColor = BurtonLine,
                disabledContentColor = BurtonMute,
            ),
        ) {
            if (ui.busy) {
                CircularProgressIndicator(color = BurtonBlack, strokeWidth = 2.dp, modifier = Modifier.height(18.dp))
            } else {
                Text("Sign in")
            }
        }
    }
}

@Composable
private fun BurtonField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    keyboard: KeyboardType,
    password: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = Modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = BurtonIvory,
            unfocusedTextColor = BurtonIvory,
            focusedBorderColor = BurtonSand,
            unfocusedBorderColor = BurtonLine,
            focusedLabelColor = BurtonSand,
            unfocusedLabelColor = BurtonMute,
            cursorColor = BurtonSand,
        ),
    )
}
