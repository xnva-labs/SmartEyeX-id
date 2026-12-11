package com.xnvalabs.smarteyex.ui.screens.system

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnvalabs.smarteyex.data.voice.MicRepository
import com.xnvalabs.smarteyex.ui.theme.SystemLabelText
import com.xnvalabs.smarteyex.ui.theme.SystemTraceActive

/**
 * Tombol mic ON/OFF di dashboard (rencana v2, Fase 3). ON: mic mendengarkan terus lewat layanan foreground sampai dimatikan
 * (tombol ini, tombol Matikan di notifikasi, atau perintah suara "matikan mic"). OFF: tidak ada yang mendengarkan.
 * Izin Android diminta di sini, saat pengguna sendiri mengetuk tombol.
 */
@Composable
fun MicPill(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val on = MicRepository.isOn.value
    val message = MicRepository.message.value
    val resume = MicRepository.resumeRequested.value
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        MicRepository.requestOn(context)
    }

    fun toggle() {
        if (on) {
            MicRepository.turnOff(context)
            return
        }
        MicRepository.settingsError()?.let {
            MicRepository.requestOn(context) // mengisi pesan penolakan
            return
        }
        val missing = MicRepository.missingPermissions(context)
        if (missing.isEmpty()) MicRepository.requestOn(context) else permissions.launch(missing.toTypedArray())
    }

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = when {
                on -> "Mic ON — ketuk untuk mematikan"
                resume -> "Mic mati setelah restart — ketuk untuk menyalakan lagi"
                else -> "Mic OFF — ketuk untuk menyalakan"
            },
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = if (on) Color.White else SystemLabelText,
            modifier = Modifier
                .background(if (on) SystemTraceActive else Color(0x663C6B6A), RoundedCornerShape(24.dp))
                .clickable { toggle() }
                .padding(horizontal = 18.dp, vertical = 10.dp),
        )
        message?.let {
            Text(it, fontSize = 11.sp, color = SystemLabelText, modifier = Modifier.padding(top = 6.dp, start = 24.dp, end = 24.dp))
        }
        if (on) {
            MicRepository.log.take(2).forEach {
                Text(it, fontSize = 11.sp, color = SystemLabelText, modifier = Modifier.padding(top = 2.dp, start = 24.dp, end = 24.dp), maxLines = 2)
            }
        }
    }
}
