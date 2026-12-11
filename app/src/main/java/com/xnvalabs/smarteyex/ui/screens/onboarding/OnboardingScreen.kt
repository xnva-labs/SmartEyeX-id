package com.xnvalabs.smarteyex.ui.screens.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnvalabs.smarteyex.data.auth.AuthRepository
import com.xnvalabs.smarteyex.data.auth.BiometricAuth
import com.xnvalabs.smarteyex.data.onboarding.OnboardingRepository
import com.xnvalabs.smarteyex.ui.theme.AccentOrange
import com.xnvalabs.smarteyex.ui.theme.LightBgWarm
import com.xnvalabs.smarteyex.ui.theme.LightSurface
import com.xnvalabs.smarteyex.ui.theme.TextMutedLight
import com.xnvalabs.smarteyex.ui.theme.TextPrimaryLight

private enum class Step { BIOMETRIC, VOICE }

/**
 * Onboarding awal (rencana v2, Fase 2): 1) kunci sidik jari, 2) kalibrasi suara. Keduanya boleh dilewati dan
 * bisa diatur lagi nanti di Privacy Control. Pengenalan wajah opsional belum ada di versi ini.
 */
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    var step by remember { mutableStateOf(Step.BIOMETRIC) }
    var message by remember { mutableStateOf<String?>(null) }

    fun finish() {
        OnboardingRepository.markDone()
        onDone()
    }

    when (step) {
        Step.BIOMETRIC -> Column(modifier = Modifier.fillMaxSize().background(LightBgWarm).padding(horizontal = 20.dp, vertical = 28.dp)) {
            Text("Kunci dengan sidik jari", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextPrimaryLight)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                "SmartEyeX menyimpan memori, pengingat, dan profilmu. Aktifkan kunci supaya hanya kamu yang bisa membukanya. " +
                    "Pengenalan sidik jari dilakukan sistem Android; SmartEyeX tidak pernah melihat atau menyimpan data sidik jarimu. " +
                    "Kalau sidik jari tidak cocok, kunci layar perangkat bisa dipakai.",
                fontSize = 12.sp,
                color = TextMutedLight,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                "Aktifkan kunci sidik jari",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = AccentOrange,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(LightSurface, RoundedCornerShape(14.dp))
                    .clickable {
                        if (!BiometricAuth.isAvailable(context)) {
                            message = "Perangkat belum punya sidik jari atau kunci layar. Atur dulu di pengaturan Android."
                        } else {
                            BiometricAuth.prompt(
                                context = context,
                                title = "Aktifkan kunci SmartEyeX",
                                subtitle = "Konfirmasi dengan sidik jari atau kunci layar",
                                onSuccess = {
                                    AuthRepository.setBiometricEnabled(true)
                                    step = Step.VOICE
                                },
                                onError = { message = it },
                            )
                        }
                    }
                    .padding(16.dp),
            )
            message?.let {
                Spacer(modifier = Modifier.height(10.dp))
                Text(it, fontSize = 12.sp, color = TextMutedLight)
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text("Lewati dulu", fontSize = 13.sp, color = AccentOrange, modifier = Modifier.clickable { message = null; step = Step.VOICE })
        }

        Step.VOICE -> VoiceCalibrationScreen(onDone = { finish() }, onSkip = { finish() })
    }
}
