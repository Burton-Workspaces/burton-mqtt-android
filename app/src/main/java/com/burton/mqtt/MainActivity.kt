package com.burton.mqtt

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.burton.mqtt.data.api.MqttApi
import com.burton.mqtt.data.api.SessionStore
import com.burton.mqtt.di.SignedOutBus
import com.burton.mqtt.report.ShakeToReport
import com.burton.mqtt.ui.enroll.EnrollScreen
import com.burton.mqtt.ui.login.LoginScreen
import com.burton.mqtt.ui.plugs.PlugsScreen
import com.burton.mqtt.ui.theme.BurtonBlack
import com.burton.mqtt.ui.theme.BurtonMqttTheme
import com.burton.mqtt.ui.theme.BurtonSand
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val shakeToReport by lazy { ShakeToReport(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BurtonMqttTheme {
                BurtonApp()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        shakeToReport.start()
    }

    override fun onPause() {
        shakeToReport.stop()
        super.onPause()
    }
}

@HiltViewModel
class GateViewModel @Inject constructor(
    private val api: MqttApi,
    private val session: SessionStore,
    signedOut: SignedOutBus,
) : ViewModel() {
    private val _checking = MutableStateFlow(true)
    private val _loggedIn = MutableStateFlow(false)
    val checking = _checking.asStateFlow()
    val loggedIn = _loggedIn.asStateFlow()

    init {
        viewModelScope.launch {
            val token = session.sessionToken
            _loggedIn.value = token != null && runCatching { api.sessionState().authenticated }.getOrDefault(false)
            _checking.value = false
        }
        viewModelScope.launch {
            signedOut.signedOut.collect { _loggedIn.value = false }
        }
    }

    fun signedIn() {
        _loggedIn.value = true
    }
}

@Composable
private fun BurtonApp(gate: GateViewModel = hiltViewModel()) {
    val checking by gate.checking.collectAsStateWithLifecycle()
    val loggedIn by gate.loggedIn.collectAsStateWithLifecycle()
    when {
        checking -> Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BurtonBlack),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(color = BurtonSand)
        }
        !loggedIn -> LoginScreen(onSignedIn = gate::signedIn)
        else -> Home()
    }
}

@Composable
private fun Home() {
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = "plugs") {
        composable("plugs") {
            PlugsScreen(onFind = { nav.navigate("enroll") })
        }
        composable("enroll") {
            EnrollScreen(
                onBack = { nav.popBackStack() },
                onDone = {
                    nav.popBackStack()
                },
            )
        }
    }
}
