package com.xnvalabs.smarteyex.ui.screens.emergency

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnvalabs.smarteyex.data.xnai.CrisisGuard

/**
 * Tombol bantuan krisis (rencana v2, 1.9). Membuka dialer dengan nomor terisi (ACTION_DIAL, tanpa izin
 * CALL_PHONE): pengguna sendiri yang menekan panggil. Ekstensi tidak ikut di nomor karena tanda jeda
 * di URI tel: berbeda antar dialer, jadi pengguna diberi tahu untuk memilih ekstensi 8 setelah tersambung.
 * Nomor harus diverifikasi operator sebelum rilis (docs/CRISIS_PROTOCOL.md).
 */
@Composable
fun CrisisHelpActions(
    modifier: Modifier = Modifier,
    textColor: Color = Color.White,
    noteColor: Color = textColor.copy(alpha = 0.75f),
) {
    val context = LocalContext.current
    fun dial() {
        try {
            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${CrisisGuard.DIAL_NUMBER}")))
        } catch (_: ActivityNotFoundException) {
            // Perangkat tanpa aplikasi telepon: teks di bawah tetap memuat nomornya.
        }
    }
    Column(modifier = modifier) {
        Text(
            "Telepon ${CrisisGuard.DIAL_NUMBER}, pilih ekstensi ${CrisisGuard.DIAL_EXTENSION}",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = textColor,
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFFE24A3B), RoundedCornerShape(12.dp))
                .clickable { dial() }
                .padding(horizontal = 14.dp, vertical = 12.dp),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            "Konseling krisis, Kemenkes. Kamu yang menekan panggil. Darurat medis: ${CrisisGuard.DIAL_NUMBER}.",
            fontSize = 10.sp,
            color = noteColor,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}
