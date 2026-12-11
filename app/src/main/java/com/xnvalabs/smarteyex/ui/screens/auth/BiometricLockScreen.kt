package com.xnvalabs.smarteyex.ui.screens.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnvalabs.smarteyex.data.auth.AuthRepository
import com.xnvalabs.smarteyex.data.auth.BiometricAuth
import com.xnvalabs.smarteyex.ui.theme.AccentOrange
import com.xnvalabs.smarteyex.ui.theme.LightBgWarm
import com.xnvalabs.smarteyex.ui.theme.LightSurface
import com.xnvalabs.smarteyex.ui.theme.TextMutedLight
import com.xnvalabs.smarteyex.ui.theme.TextPrimaryLight

/**
 * Layar kunci biometrik. Dialog sistem muncul otomatis saat layar dibuka; bila dibatalkan, pengguna bisa
 * mencoba lagi atau (bila PIN diset) pindah ke PIN lewat [onUsePin].
 */
@Composable
fun BiometricLockScreen(onDone: () -> Unit, onUsePin: (() -> Unit)? = null) {
    val context = LocalContext.current
    var message by remember { mutableStateOf<String?>(null) }

    fun ask() {
        BiometricAuth.prompt(
            context = context,
            title = "Buka SmartEyeX",
            subtitle = "Pakai sidik jari atau kunci layar",
            onSuccess = {
                AuthRepository.markUnlockedByBiometric()
                onDone()
            },
            onError = { message = it },
        )
    }

    LaunchedEffect(Unit) { ask() }

    Column(
        modifier = Modifier.fillMaxSize().background(LightBgWarm).padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("SmartEyeX terkunci", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TextPrimaryLight)
        Spacer(modifier = Modifier.height(8.dp))
        message?.let { Text(it, fontSize = 12.sp, color = TextMutedLight) }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            "Buka dengan sidik jari",
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = AccentOrange,
            modifier = Modifier
                .fillMaxWidth()
                .background(LightSurface, RoundedCornerShape(14.dp))
                .clickable { message = null; ask() }
                .padding(16.dp),
        )
        if (onUsePin != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                "Pakai PIN",
                fontSize = 13.sp,
                color = AccentOrange,
                modifier = Modifier.clickable { onUsePin() }.padding(8.dp),
            )
        }
    }
}
