package com.xnvalabs.smarteyex.ui.screens.education

import android.app.Activity
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnvalabs.smarteyex.data.education.EducationClass
import com.xnvalabs.smarteyex.data.education.EducationLockdownController
import com.xnvalabs.smarteyex.data.education.EducationPolicy
import com.xnvalabs.smarteyex.data.education.EducationProgress
import com.xnvalabs.smarteyex.data.education.EducationQuiz
import com.xnvalabs.smarteyex.data.education.EducationRepository
import com.xnvalabs.smarteyex.data.education.EducationSession
import com.xnvalabs.smarteyex.data.education.EducationStudent
import com.xnvalabs.smarteyex.data.education.QuizDraftNormalizer
import com.xnvalabs.smarteyex.data.education.QuizQuestionDraft
import com.xnvalabs.smarteyex.data.net.ApiClient
import com.xnvalabs.smarteyex.data.session.SessionRepository
import com.xnvalabs.smarteyex.ui.components.ErrorNote
import com.xnvalabs.smarteyex.ui.components.FormCard
import com.xnvalabs.smarteyex.ui.components.FormField
import com.xnvalabs.smarteyex.ui.components.FormHeader
import com.xnvalabs.smarteyex.ui.components.Pill
import com.xnvalabs.smarteyex.ui.components.PrimaryButton
import com.xnvalabs.smarteyex.ui.components.SectionLabel
import com.xnvalabs.smarteyex.ui.theme.AccentOrange
import com.xnvalabs.smarteyex.ui.theme.LightBgWarm
import com.xnvalabs.smarteyex.ui.theme.LightSurface
import com.xnvalabs.smarteyex.ui.theme.TextMutedLight
import com.xnvalabs.smarteyex.ui.theme.TextPrimaryLight
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun EducationScreen(onBack: () -> Unit) {
    val info = SessionRepository.info
    var role by remember { mutableStateOf("Guru") }
    var refresh by remember { mutableStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().background(LightBgWarm).padding(horizontal = 20.dp, vertical = 28.dp)) {
        FormHeader("Educational Mode", onBack)
        Text("Kelas, sesi belajar, kebijakan perangkat, kuis, tutor, dan progres siswa.", fontSize = 12.sp, color = TextMutedLight)
        Spacer(Modifier.height(12.dp))
        if (info == null || info.realm != SessionRepository.Realm.PERSONAL) {
            FormCard { Text("Educational Mode memerlukan akun Personal yang masuk ke server SmartEyeX.", fontSize = 13.sp, color = TextPrimaryLight) }
            return@Column
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Guru", role == "Guru") { role = "Guru" }
            Pill("Siswa", role == "Siswa") { role = "Siswa" }
        }
        ErrorNote(error)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (role == "Guru") TeacherPanel(refresh, { refresh++ }, { error = ApiClient.describe(it) })
            else StudentPanel(refresh, { refresh++ }, { error = ApiClient.describe(it) })
        }
    }
}

@Composable
private fun TeacherPanel(refresh: Int, reload: () -> Unit, onError: (Throwable) -> Unit) {
    val scope = rememberCoroutineScope()
    var classes by remember { mutableStateOf<List<EducationClass>>(emptyList()) }
    var selected by remember { mutableStateOf<EducationClass?>(null) }
    var students by remember { mutableStateOf<List<EducationStudent>>(emptyList()) }
    var active by remember { mutableStateOf<EducationSession?>(null) }
    var progress by remember { mutableStateOf<List<EducationProgress>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var className by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    var studentEmail by remember { mutableStateOf("") }
    var sessionTitle by remember { mutableStateOf("") }
    var material by remember { mutableStateOf("") }
    var draftPolicy by remember { mutableStateOf(EducationPolicy()) }
    var quizTitle by remember { mutableStateOf("") }
    var question by remember { mutableStateOf("") }
    var choices by remember { mutableStateOf(listOf("", "", "", "")) }
    var correct by remember { mutableStateOf(0) }
    val quizDrafts = remember { mutableStateListOf<QuizQuestionDraft>() }
    var message by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(refresh) {
        loading = true
        try {
            classes = EducationRepository.classes()
            selected = selected?.let { old -> classes.firstOrNull { it.id == old.id } }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { onError(e) }
        loading = false
    }
    LaunchedEffect(selected?.id, refresh) {
        val id = selected?.id ?: return@LaunchedEffect
        try {
            students = EducationRepository.students(id)
            active = EducationRepository.classSessions(id).firstOrNull { it.endedAt == null }
            active?.let { draftPolicy = it.policy; progress = EducationRepository.progress(it.id) }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { onError(e) }
    }

    FormCard {
        SectionLabel("BUAT KELAS")
        FormField("Nama kelas", className, { className = it })
        FormField("Mata pelajaran", subject, { subject = it })
        PrimaryButton("Buat kelas", enabled = className.isNotBlank()) {
            scope.launch {
                try { selected = EducationRepository.createClass(className, subject); className = ""; subject = ""; message = "Kelas dibuat di server."; reload() }
                catch (e: Exception) { onError(e) }
            }
        }
    }
    FormCard {
        SectionLabel("KELAS SAYA")
        if (loading) Text("Memuat kelas…", fontSize = 12.sp, color = TextMutedLight)
        if (classes.isEmpty() && !loading) Text("Belum ada kelas di server.", fontSize = 12.sp, color = TextMutedLight)
        classes.forEach { cl ->
            Row(Modifier.fillMaxWidth().background(if (selected?.id == cl.id) LightBgWarm else LightSurface, RoundedCornerShape(10.dp)).clickable { selected = cl }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(cl.name, fontWeight = FontWeight.Bold, color = TextPrimaryLight)
                    Text("${cl.subject} · ${cl.studentCount} siswa", fontSize = 11.sp, color = TextMutedLight)
                }
                Pill(if (selected?.id == cl.id) "Dipilih" else "Buka", selected?.id == cl.id) { selected = cl }
            }
        }
    }

    selected?.let { cl ->
        FormCard {
            SectionLabel("ROSTER · ${cl.name.uppercase()}")
            FormField("Email akun siswa yang sudah terdaftar", studentEmail, { studentEmail = it })
            PrimaryButton("Tambahkan siswa", enabled = studentEmail.contains("@")) {
                scope.launch { try { EducationRepository.addStudent(cl.id, studentEmail); studentEmail = ""; students = EducationRepository.students(cl.id); reload() } catch (e: Exception) { onError(e) } }
            }
            if (students.isEmpty()) Text("Belum ada siswa pada roster ini.", fontSize = 12.sp, color = TextMutedLight)
            students.forEach { student ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(student.name.ifBlank { student.email }, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimaryLight)
                        if (student.name.isNotBlank()) Text(student.email, fontSize = 11.sp, color = TextMutedLight)
                    }
                    Text("Keluarkan", fontSize = 11.sp, color = AccentOrange, modifier = Modifier.clickable {
                        scope.launch { try { EducationRepository.removeStudent(cl.id, student.id); students = EducationRepository.students(cl.id); reload() } catch (e: Exception) { onError(e) } }
                    }.padding(8.dp))
                }
            }
        }
        FormCard {
            SectionLabel("SESI PEMBELAJARAN")
            val current = active
            if (current == null) {
                FormField("Judul sesi", sessionTitle, { sessionTitle = it })
                FormField("Materi pembelajaran", material, { material = it }, minLines = 4)
                SectionLabel("KEBIJAKAN KELAS")
                PolicyRow("Lockdown perangkat", draftPolicy.lockdown) { draftPolicy = draftPolicy.copy(lockdown = it, translation = if (!it) false else draftPolicy.translation) }
                PolicyRow("Penerjemahan", draftPolicy.translation, draftPolicy.lockdown) { draftPolicy = draftPolicy.copy(translation = it) }
                PolicyRow("Tutor privat adaptif", draftPolicy.privateTutor) { draftPolicy = draftPolicy.copy(privateTutor = it) }
                PolicyRow("Kuis", draftPolicy.quiz) { draftPolicy = draftPolicy.copy(quiz = it) }
                FormField("Durasi sesi (menit, 1–360)", draftPolicy.durationMinutes.toString(), { raw -> raw.toIntOrNull()?.takeIf { it in 1..360 }?.let { draftPolicy = draftPolicy.copy(durationMinutes = it) } })
                PrimaryButton("Mulai sesi", enabled = sessionTitle.isNotBlank() && students.isNotEmpty()) {
                    scope.launch { try { active = EducationRepository.startSession(cl.id, sessionTitle, material, draftPolicy); sessionTitle = ""; material = ""; reload() } catch (e: Exception) { onError(e) } }
                }
                if (students.isEmpty()) Text("Tambahkan setidaknya satu siswa sebelum sesi dimulai.", fontSize = 11.sp, color = TextMutedLight)
            } else {
                Text(current.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimaryLight)
                Text("Sesi aktif · dimulai ${current.startedAt}", fontSize = 11.sp, color = TextMutedLight)
                SectionLabel("KEBIJAKAN AKTIF")
                PolicyRow("Lockdown perangkat", current.policy.lockdown) { next ->
                    val desired = current.policy.copy(lockdown = next, translation = if (!next) false else current.policy.translation)
                    scope.launch { try { val p = EducationRepository.updatePolicy(current.id, desired); active = current.copy(policy = p); draftPolicy = p } catch (e: Exception) { onError(e) } }
                }
                PolicyRow("Penerjemahan", current.policy.translation, current.policy.lockdown) { next ->
                    scope.launch { try { val p = EducationRepository.updatePolicy(current.id, current.policy.copy(translation = next)); active = current.copy(policy = p) } catch (e: Exception) { onError(e) } }
                }
                PolicyRow("Tutor privat adaptif", current.policy.privateTutor) { next ->
                    scope.launch { try { val p = EducationRepository.updatePolicy(current.id, current.policy.copy(privateTutor = next)); active = current.copy(policy = p) } catch (e: Exception) { onError(e) } }
                }
                PolicyRow("Kuis", current.policy.quiz) { next ->
                    scope.launch { try { val p = EducationRepository.updatePolicy(current.id, current.policy.copy(quiz = next)); active = current.copy(policy = p) } catch (e: Exception) { onError(e) } }
                }
                Text("Durasi sesi: ${current.policy.durationMinutes} menit", fontSize = 12.sp, color = TextMutedLight)
                PrimaryButton("Akhiri sesi", enabled = true) {
                    scope.launch { try { EducationRepository.endSession(current.id); active = null; reload() } catch (e: Exception) { onError(e) } }
                }
            }
        }
        active?.let { current ->
            if (current.policy.quiz) FormCard {
                SectionLabel("PENYUSUNAN KUIS")
                FormField("Judul kuis", quizTitle, { quizTitle = it })
                FormField("Pertanyaan", question, { question = it }, minLines = 2)
                choices.forEachIndexed { i, value -> FormField("Pilihan ${'A' + i}", value, { v -> choices = choices.toMutableList().also { it[i] = v } }) }
                SectionLabel("KUNCI JAWABAN")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { choices.indices.forEach { i -> Pill("${'A' + i}", correct == i) { correct = i } } }
                val normalizedDraft = QuizDraftNormalizer.normalize(question, choices, correct)
                PrimaryButton("Tambahkan soal (${quizDrafts.size})", enabled = normalizedDraft != null) {
                    normalizedDraft?.let { quizDrafts += it }
                    question = ""; choices = listOf("", "", "", ""); correct = 0
                }
                quizDrafts.forEachIndexed { i, q -> Text("${i + 1}. ${q.prompt} · kunci ${'A' + q.correctIndex}", fontSize = 12.sp, color = TextMutedLight) }
                PrimaryButton("Publikasikan kuis", enabled = quizTitle.isNotBlank() && quizDrafts.isNotEmpty()) {
                    scope.launch { try { EducationRepository.createQuiz(current.id, quizTitle, quizDrafts.toList()); quizTitle = ""; quizDrafts.clear(); message = "Kuis diterbitkan ke sesi." } catch (e: Exception) { onError(e) } }
                }
            }
            FormCard {
                SectionLabel("PROGRES SISWA")
                PrimaryButton("Muat progres terbaru", enabled = true) {
                    scope.launch { try { progress = EducationRepository.progress(current.id) } catch (e: Exception) { onError(e) } }
                }
                if (progress.isEmpty()) Text("Belum ada data progres yang dikirim siswa.", fontSize = 12.sp, color = TextMutedLight)
                progress.forEach { p ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(p.name.ifBlank { p.email }, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimaryLight)
                        Text("Materi: ${if (p.materialCompleted) "selesai" else "belum selesai"} · Skor: ${p.quizScore?.let { "$it%" } ?: "belum ada"}", fontSize = 11.sp, color = TextMutedLight)
                    }
                }
            }
        }
    }
    message?.let { FormCard { Text(it, fontSize = 12.sp, color = TextPrimaryLight) } }
}

@Composable
private fun PolicyRow(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 13.sp, color = if (enabled) TextPrimaryLight else TextMutedLight)
        Switch(checked = checked, enabled = enabled, onCheckedChange = onChange)
    }
}

@Composable
private fun StudentPanel(refresh: Int, reload: () -> Unit, onError: (Throwable) -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val activity = context as? Activity
    var sessions by remember { mutableStateOf<List<EducationSession>>(emptyList()) }
    var selected by remember { mutableStateOf<EducationSession?>(null) }
    var quizzes by remember { mutableStateOf<List<EducationQuiz>>(emptyList()) }
    var answersByQuiz by remember { mutableStateOf<Map<String, List<Int>>>(emptyMap()) }
    var tutorQuestion by remember { mutableStateOf("") }
    var tutorAnswer by remember { mutableStateOf<String?>(null) }
    var translateText by remember { mutableStateOf("") }
    var targetLanguage by remember { mutableStateOf("English") }
    var translatedText by remember { mutableStateOf<String?>(null) }
    var lockdownStatus by remember { mutableStateOf("Status perangkat belum diverifikasi.") }
    var message by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(refresh) {
        try {
            val latest = EducationRepository.activeStudentSessions()
            sessions = latest
            selected = selected?.let { old -> latest.firstOrNull { it.id == old.id } } ?: latest.firstOrNull()
            if (latest.isEmpty() && activity != null) {
                EducationLockdownController.apply(activity, false)
                lockdownStatus = "Tidak ada sesi aktif; Lock Task Mode dilepas."
            }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { onError(e) }
    }
    LaunchedEffect(selected?.id, selected?.policy, selected?.expiresAt) {
        val current = selected ?: return@LaunchedEffect
        try { quizzes = EducationRepository.quizzes(current.id) } catch (e: CancellationException) { throw e } catch (e: Exception) { onError(e) }
        if (activity != null && current.policy.lockdown) {
            val isOwner = EducationLockdownController.isDeviceOwner(context)
            lockdownStatus = when (EducationLockdownController.apply(activity, true)) {
                EducationLockdownController.Result.ENFORCED -> "Lockdown sistem aktif (Android Device Owner + Lock Task Mode)."
                EducationLockdownController.Result.NOT_DEVICE_OWNER -> "Belum Device Owner: hanya navigasi di dalam aplikasi dapat dibatasi. Sistem Android belum terkunci."
                EducationLockdownController.Result.DISABLED -> "Lockdown tidak aktif."
            }
            runCatching { EducationRepository.acknowledgePolicy(current.id, Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "unknown", isOwner) }
            // Poll the authoritative policy and session end state. Also enforce the server-provided expiry
            // locally so Lock Task Mode exits even if the network becomes unavailable.
            while (selected?.id == current.id && selected?.policy?.lockdown == true) {
                val remaining = current.expiresAt - EducationRepository.estimatedServerNow()
                if (remaining <= 0L) {
                    EducationLockdownController.apply(activity, false)
                    selected = null
                    sessions = emptyList()
                    lockdownStatus = "Sesi berakhir berdasarkan durasi yang ditetapkan guru."
                    break
                }
                delay(minOf(15_000L, remaining))
                try {
                    val latest = EducationRepository.activeStudentSessions()
                    sessions = latest
                    val refreshed = latest.firstOrNull { it.id == current.id }
                    if (refreshed == null) {
                        EducationLockdownController.apply(activity, false)
                        selected = null
                        lockdownStatus = "Guru telah mengakhiri sesi. Lockdown dilepas."
                        break
                    }
                    if (refreshed.policy != selected?.policy) selected = refreshed
                } catch (e: CancellationException) { throw e } catch (_: Exception) {
                    // Retain local expiry enforcement during a transient network outage.
                }
            }
        } else if (activity != null) {
            EducationLockdownController.apply(activity, false)
            lockdownStatus = "Lockdown dinonaktifkan oleh guru."
        }
    }
    val current = selected
    BackHandler(enabled = current?.policy?.lockdown == true) { }
    FormCard {
        SectionLabel("SESI AKTIF UNTUK SISWA")
        if (sessions.isEmpty()) Text("Tidak ada sesi aktif pada akun ini.", fontSize = 12.sp, color = TextMutedLight)
        sessions.forEach { session ->
            Row(Modifier.fillMaxWidth().background(if (selected?.id == session.id) LightBgWarm else LightSurface, RoundedCornerShape(10.dp)).clickable { selected = session }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(session.title, fontWeight = FontWeight.Bold, color = TextPrimaryLight)
                    Text("Lockdown ${if (session.policy.lockdown) "aktif" else "nonaktif"} · ${session.policy.durationMinutes} menit", fontSize = 11.sp, color = TextMutedLight)
                }
                Pill("Buka", selected?.id == session.id) { selected = session }
            }
        }
        PrimaryButton("Perbarui sesi", enabled = true, onClick = reload)
    }
    current?.let { session ->
        FormCard {
            SectionLabel("MATERI")
            Text(session.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TextPrimaryLight)
            Text(session.material.ifBlank { "Guru belum menambahkan materi teks." }, fontSize = 13.sp, color = TextPrimaryLight)
            Text(lockdownStatus, fontSize = 11.sp, color = TextMutedLight)
            PrimaryButton("Tandai materi selesai", enabled = true) {
                scope.launch { try { EducationRepository.setMaterialCompleted(session.id, true); message = "Progres materi tersimpan di server." } catch (e: Exception) { onError(e) } }
            }
        }
        if (session.policy.quiz) {
            quizzes.forEach { quiz ->
                FormCard {
                    SectionLabel("KUIS")
                    Text(quiz.title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimaryLight)
                    val answers = answersByQuiz[quiz.id] ?: List(quiz.questions.size) { -1 }
                    quiz.questions.forEachIndexed { i, q ->
                        Text("${i + 1}. ${q.prompt}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimaryLight)
                        q.choices.forEachIndexed { c, option ->
                            Pill("${'A' + c}. $option", answers.getOrElse(i) { -1 } == c) {
                                answersByQuiz = answersByQuiz.toMutableMap().also { m -> m[quiz.id] = answers.toMutableList().also { it[i] = c } }
                            }
                        }
                    }
                    PrimaryButton("Kirim jawaban", enabled = answers.isNotEmpty() && answers.all { it >= 0 }) {
                        scope.launch { try { val result = EducationRepository.submitQuiz(quiz.id, answers); message = "Nilai: ${result.correct}/${result.total} · ${result.score}%" } catch (e: Exception) { onError(e) } }
                    }
                }
            }
            if (quizzes.isEmpty()) FormCard { Text("Belum ada kuis yang diterbitkan guru.", fontSize = 12.sp, color = TextMutedLight) }
        }
        if (session.policy.privateTutor) FormCard {
            SectionLabel("TUTOR PRIVAT XNAI")
            FormField("Pertanyaan tentang materi", tutorQuestion, { tutorQuestion = it }, minLines = 2)
            PrimaryButton("Tanya tutor", enabled = tutorQuestion.length >= 3) {
                scope.launch { try { tutorAnswer = EducationRepository.tutor(session.id, tutorQuestion); tutorQuestion = "" } catch (e: Exception) { onError(e) } }
            }
            tutorAnswer?.let { Text(it, fontSize = 13.sp, color = TextPrimaryLight) }
        }
        if (session.policy.translation && session.policy.lockdown) FormCard {
            SectionLabel("TERJEMAHAN MATERI")
            FormField("Teks", translateText, { translateText = it }, minLines = 3)
            FormField("Bahasa tujuan", targetLanguage, { targetLanguage = it })
            PrimaryButton("Terjemahkan", enabled = translateText.isNotBlank() && targetLanguage.length >= 2) {
                scope.launch { try { translatedText = EducationRepository.translate(session.id, translateText, targetLanguage) } catch (e: Exception) { onError(e) } }
            }
            translatedText?.let { Text(it, fontSize = 13.sp, color = TextPrimaryLight) }
        }
    }
    message?.let { FormCard { Text(it, fontSize = 12.sp, color = TextPrimaryLight) } }
}
