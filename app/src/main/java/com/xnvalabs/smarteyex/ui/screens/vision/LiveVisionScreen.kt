package com.xnvalabs.smarteyex.ui.screens.vision

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.xnvalabs.smarteyex.data.live.LiveConfig
import com.xnvalabs.smarteyex.data.live.LiveEngine
import com.xnvalabs.smarteyex.data.live.LiveVisionRepository
import com.xnvalabs.smarteyex.data.privacy.PrivacyRepository
import com.xnvalabs.smarteyex.data.vision.CaptureLedController
import com.xnvalabs.smarteyex.ui.components.ErrorNote
import com.xnvalabs.smarteyex.ui.components.FormField
import com.xnvalabs.smarteyex.ui.components.Pill
import com.xnvalabs.smarteyex.ui.components.PrimaryButton
import com.xnvalabs.smarteyex.ui.components.SecondaryButton
import com.xnvalabs.smarteyex.ui.screens.emergency.CrisisHelpActions
import com.xnvalabs.smarteyex.ui.theme.AccentOrange
import com.xnvalabs.smarteyex.ui.theme.LightBgWarm
import com.xnvalabs.smarteyex.ui.theme.LightSurface
import com.xnvalabs.smarteyex.ui.theme.TextMutedLight
import com.xnvalabs.smarteyex.ui.theme.TextPrimaryLight
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

/**
 * Kamera Live (docs/LIVE_VISION.md): kamera menyala dan dipahami AI berkelanjutan tanpa menyimpan video. Layar ini hanya
 * memasang kamera, memberi tombol mulai/berhenti, memilih profil, dan menanyakan hal yang terlihat; semua keputusan ada di
 * [LiveVisionRepository] dan [com.xnvalabs.smarteyex.data.live.LiveEngine].
 *
 * - Dua gerbang sebelum kamera menyala: Camera ON di Privacy Control (dan Cloud Processing ON) serta izin kamera Android.
 * - Kamera hanya terpasang selama sesi aktif dan selama layar ini tampil. Saat layar ditinggalkan, ditutup, atau aplikasi
 *   ke latar (ON_STOP), sesi dihentikan dan semua ingatan dibuang. Tidak ada kamera di latar belakang.
 * - Titik REC mengikuti [CaptureLedController], yang menyala tepat selama kamera benar-benar terpasang.
 * - Tidak ada tombol simpan atau rekam: frame tidak pernah ditulis ke penyimpanan.
 */
@Composable
fun LiveVisionScreen(onBack: () -> Unit, autoStartToken: Int = 0) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val cameraEnabled = PrivacyRepository.settings.value.cameraEnabled
    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
    }

    val ui = LiveVisionRepository.state.value
    val active = LiveVisionRepository.active.value
    val asking = LiveVisionRepository.asking.value
    val answer = LiveVisionRepository.answer.value

    var question by remember { mutableStateOf("") }
    var startError by remember { mutableStateOf<String?>(null) }
    var askError by remember { mutableStateOf<String?>(null) }
    var useFront by remember { mutableStateOf(false) }
    var hasFront by remember { mutableStateOf(false) }
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var profile by remember { mutableStateOf(LiveVisionRepository.profile) }
    var nowTick by remember { mutableStateOf(SystemClock.elapsedRealtime()) }

    val previewView = remember { PreviewView(context) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    // Dibuka lewat perintah suara atau ketukan notifikasi ("buka kamera live"): nyalakan langsung bila izin kamera sudah ada.
    // Tanpa izin, atau bila dibuka secara manual (token 0), layar menunggu tombol Mulai seperti biasa.
    LaunchedEffect(autoStartToken) {
        if (autoStartToken > 0 && hasPermission && cameraEnabled && !LiveVisionRepository.active.value) {
            startError = LiveVisionRepository.start()
        }
    }

    // Detak satu kali per detik selama sesi, hanya untuk teks "N dtk lalu".
    LaunchedEffect(active) {
        while (active) {
            nowTick = SystemClock.elapsedRealtime()
            delay(1_000)
        }
    }

    // Layar ditinggalkan atau aplikasi ke latar: hentikan sesi dan buang semuanya.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) LiveVisionRepository.stop()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            LiveVisionRepository.stop()
            cameraProvider?.unbindAll()
            CaptureLedController.setActive(false)
            analysisExecutor.shutdown()
        }
    }

    // Pasang atau lepas kamera mengikuti status sesi.
    DisposableEffect(active, useFront, hasPermission, cameraEnabled) {
        var disposed = false
        if (active && hasPermission && cameraEnabled) {
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                if (disposed || !LiveVisionRepository.active.value) return@addListener
                val provider = future.get()
                cameraProvider = provider
                hasFront = runCatching { provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) }.getOrDefault(false)
                val selector = if (useFront && hasFront) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .setResolutionSelector(
                        ResolutionSelector.Builder()
                            .setResolutionStrategy(
                                ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER),
                            )
                            .build(),
                    )
                    .build()
                analysis.setAnalyzer(
                    analysisExecutor,
                    LiveFrameAnalyzer(LiveVisionRepository.sampleIntervalMs()) { thumb, jpeg -> LiveVisionRepository.onSample(thumb, jpeg) },
                )
                val bound = runCatching {
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
                }.isSuccess
                if (bound) {
                    CaptureLedController.setActive(true)
                } else {
                    LiveVisionRepository.stop()
                    startError = "Kamera gagal dibuka. Tutup aplikasi lain yang memakai kamera lalu coba lagi."
                }
            }, ContextCompat.getMainExecutor(context))
        }
        onDispose {
            disposed = true
            cameraProvider?.unbindAll()
            CaptureLedController.setActive(false)
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(LightBgWarm)) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    "‹",
                    fontSize = 26.sp,
                    color = TextPrimaryLight,
                    modifier = Modifier.clickable { onBack() }.padding(end = 12.dp),
                )
                Text("Kamera Live", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextPrimaryLight)
                Spacer(modifier = Modifier.weight(1f))
                if (CaptureLedController.isActive.value) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(8.dp).background(AccentOrange, CircleShape))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("REC", fontSize = 11.sp, color = AccentOrange)
                    }
                }
            }

            if (!cameraEnabled) {
                Text(
                    "Camera sedang OFF. Nyalakan di Privacy Control untuk memakai Kamera Live.",
                    fontSize = 13.sp,
                    color = AccentOrange,
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxWidth().height(300.dp).background(LightSurface, RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (active && hasPermission) {
                        AndroidView(modifier = Modifier.fillMaxSize(), factory = { previewView })
                    } else {
                        Text(
                            if (!hasPermission) "Butuh izin kamera. Tekan Mulai untuk memintanya." else "Tekan Mulai untuk menyalakan kamera.",
                            fontSize = 13.sp,
                            color = TextMutedLight,
                            modifier = Modifier.padding(24.dp),
                        )
                    }
                }

                Text(
                    statusLabel(ui.status) + if (active && ui.maxSlices > 0) "  ·  irisan ${ui.slices}/${ui.maxSlices}" else "",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextMutedLight,
                )
                ErrorNote(ui.detail)
                ErrorNote(startError)

                ui.caption?.let { caption ->
                    val age = ((nowTick - ui.captionAtMs) / 1000).coerceAtLeast(0)
                    Column(modifier = Modifier.fillMaxWidth().background(LightSurface, RoundedCornerShape(14.dp)).padding(14.dp)) {
                        Text("Yang kulihat ($age dtk lalu)", fontSize = 11.sp, color = TextMutedLight, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(caption, fontSize = 14.sp, color = TextPrimaryLight)
                    }
                }

                if (!active) {
                    Text("Profil kecepatan", fontSize = 11.sp, color = TextMutedLight, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (c in LiveConfig.ALL) {
                            Pill(c.name.lowercase().replaceFirstChar { it.uppercase() }, profile == c.name) {
                                profile = c.name
                                LiveVisionRepository.profile = c.name
                            }
                        }
                    }
                    Text(profileHint(profile), fontSize = 11.sp, color = TextMutedLight)
                }

                PrimaryButton(if (active) "Berhenti" else "Mulai Kamera Live") {
                    startError = null
                    askError = null
                    if (active) {
                        LiveVisionRepository.stop()
                    } else if (!hasPermission) {
                        permissionLauncher.launch(Manifest.permission.CAMERA)
                    } else {
                        startError = LiveVisionRepository.start()
                    }
                }

                if (active && ui.status == LiveEngine.Status.SESSION_LIMIT) {
                    SecondaryButton("Lanjutkan sesi") { LiveVisionRepository.extendSession() }
                }
                if (active && hasFront) {
                    Text(
                        text = if (useFront) "Pakai kamera belakang" else "Pakai kamera depan",
                        fontSize = 13.sp,
                        color = AccentOrange,
                        modifier = Modifier.clickable { useFront = !useFront },
                    )
                }

                FormField("Tanya soal yang terlihat", question, { question = it })
                PrimaryButton(
                    if (asking) "Menjawab..." else "Tanya",
                    enabled = active && !asking && question.isNotBlank(),
                ) {
                    val q = question
                    question = ""
                    askError = null
                    scope.launch {
                        LiveVisionRepository.ask(q).onFailure { askError = it.message }
                    }
                }
                ErrorNote(askError)

                answer?.let { a ->
                    Column(modifier = Modifier.fillMaxWidth().background(LightSurface, RoundedCornerShape(14.dp)).padding(14.dp)) {
                        Text("Jawaban", fontSize = 11.sp, color = TextMutedLight, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(a.text, fontSize = 14.sp, color = TextPrimaryLight)
                        if (a.crisis) {
                            Spacer(modifier = Modifier.height(10.dp))
                            CrisisHelpActions(noteColor = TextMutedLight)
                        }
                    }
                }

                Text(
                    "Video tidak disimpan. Tiap beberapa detik, 1 sampai 3 gambar kecil dikirim ke server untuk dianalisis lalu dibuang, dan " +
                        "ringkasannya hanya ada di memori selama sesi. Orang di sekitar bisa ikut terlihat, jadi jangan dipakai di tempat pribadi " +
                        "tanpa izin. Kamera hanya aktif selama layar ini tampil. AI bisa salah dan tidak mengenali orang dari wajah; jangan " +
                        "dijadikan satu-satunya acuan untuk keselamatan (menyeberang, kendaraan, tangga, api, listrik).",
                    fontSize = 10.sp,
                    color = TextMutedLight,
                )
            }
        }
    }
}

private fun statusLabel(status: LiveEngine.Status): String = when (status) {
    LiveEngine.Status.OFF -> "Kamera mati"
    LiveEngine.Status.WARMING -> "Menyiapkan kamera..."
    LiveEngine.Status.WATCHING -> "Memantau"
    LiveEngine.Status.ANALYZING -> "Menganalisis..."
    LiveEngine.Status.ASKING -> "Menjawab pertanyaanmu..."
    LiveEngine.Status.DARK -> "Kamera gelap atau tertutup"
    LiveEngine.Status.BACKOFF -> "Koneksi bermasalah, mencoba lagi"
    LiveEngine.Status.SESSION_LIMIT -> "Sesi dijeda"
    LiveEngine.Status.DAILY_LIMIT -> "Batas harian tercapai"
    LiveEngine.Status.DEVICE_STOP -> "Dihentikan"
    LiveEngine.Status.ERROR -> "Berhenti karena galat"
}

private fun profileHint(name: String): String = when (name) {
    "SEIMBANG" -> "Irisan tiap 10 detik, 2 frame per irisan, sesi 20 menit. Untuk penyedia berbayar."
    "PENUH" -> "Irisan tiap 4 detik, 3 frame per irisan, sesi 60 menit. Untuk model gambar lokal; turunkan juga batas interval di server."
    else -> "Irisan tiap 20 detik, 1 frame per irisan, sesi 10 menit. Hemat kuota penyedia gratis."
}

