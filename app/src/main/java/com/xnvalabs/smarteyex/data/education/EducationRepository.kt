package com.xnvalabs.smarteyex.data.education

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf
import com.xnvalabs.smarteyex.data.net.ApiClient
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Personal study item retained locally; this is distinct from teacher-managed server classes. */
data class StudyItem(
    val id: String,
    val title: String,
    val subject: String,
    val done: Boolean,
    val completedAt: Long?,
)

data class EducationClass(val id: String, val name: String, val subject: String, val studentCount: Int)
data class EducationStudent(val id: String, val name: String, val email: String)
data class EducationPolicy(
    val lockdown: Boolean = true,
    val translation: Boolean = false,
    val privateTutor: Boolean = true,
    val quiz: Boolean = true,
    val durationMinutes: Int = 45,
) {
    fun toJson() = JSONObject()
        .put("lockdown", lockdown).put("translation", translation)
        .put("private_tutor", privateTutor).put("quiz", quiz)
        .put("duration_minutes", durationMinutes)

    companion object {
        fun fromJson(o: JSONObject): EducationPolicy = EducationPolicy(
            lockdown = o.optBoolean("lockdown", true),
            translation = o.optBoolean("translation", false),
            privateTutor = o.optBoolean("private_tutor", true),
            quiz = o.optBoolean("quiz", true),
            durationMinutes = o.optInt("duration_minutes", 45).coerceIn(1, 360),
        )
    }
}

data class EducationSession(
    val id: String,
    val classId: String,
    val title: String,
    val material: String,
    val policy: EducationPolicy,
    val startedAt: Long,
    val endedAt: Long?,
    val expiresAt: Long,
)
data class EducationProgress(
    val studentId: String,
    val name: String,
    val email: String,
    val materialCompleted: Boolean,
    val quizScore: Double?,
    val updatedAt: Long?,
)
data class QuizQuestion(val prompt: String, val choices: List<String>)
data class EducationQuiz(val id: String, val sessionId: String, val title: String, val questions: List<QuizQuestion>)
data class QuizResult(val attemptId: String, val correct: Int, val total: Int, val score: Double)

/**
 * Education Mode: preserves the original offline personal library while also providing real
 * server-backed teacher/student classroom flows. Server authorization and policy are authoritative.
 */
object EducationRepository {
    private var serverClockOffsetMs: Long = 0L
    fun estimatedServerNow(): Long = System.currentTimeMillis() + serverClockOffsetMs

    private const val PREFS_NAME = "smarteyex_education"
    private const val KEY_ITEMS = "items"

    private lateinit var prefs: SharedPreferences
    private var initialized = false

    var items = mutableStateOf(emptyList<StudyItem>())
        private set

    fun init(context: Context) {
        if (initialized) return
        prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        items.value = load()
        initialized = true
    }

    fun add(title: String, subject: String) {
        check(initialized) { "EducationRepository.init(context) must be called before writing" }
        val item = StudyItem(UUID.randomUUID().toString(), title, subject.ifBlank { "Umum" }, false, null)
        persist(items.value + item)
    }

    fun toggleDone(id: String) {
        persist(items.value.map {
            if (it.id == id) {
                val nowDone = !it.done
                it.copy(done = nowDone, completedAt = if (nowDone) System.currentTimeMillis() else null)
            } else it
        })
    }

    fun remove(id: String) = persist(items.value.filterNot { it.id == id })

    suspend fun classes(): List<EducationClass> =
        ApiClient.call("GET", "/v1/education/classes").getJSONArray("classes").objects().map {
            EducationClass(it.getString("id"), it.getString("name"), it.optString("subject"), it.optInt("student_count"))
        }

    suspend fun createClass(name: String, subject: String): EducationClass {
        val o = ApiClient.call("POST", "/v1/education/classes", JSONObject().put("name", name.trim()).put("subject", subject.trim()))
        return EducationClass(o.getString("id"), o.getString("name"), o.optString("subject"), 0)
    }

    suspend fun students(classId: String): List<EducationStudent> =
        ApiClient.call("GET", "/v1/education/classes/$classId/students").getJSONArray("students").objects().map {
            EducationStudent(it.getString("id"), it.optString("display_name"), it.getString("email"))
        }

    suspend fun addStudent(classId: String, email: String) {
        ApiClient.call("POST", "/v1/education/classes/$classId/students", JSONObject().put("email", email.trim()))
    }

    suspend fun removeStudent(classId: String, studentId: String) {
        ApiClient.call("DELETE", "/v1/education/classes/$classId/students/$studentId")
    }

    suspend fun startSession(classId: String, title: String, material: String, policy: EducationPolicy): EducationSession {
        val o = ApiClient.call("POST", "/v1/education/classes/$classId/sessions",
            JSONObject().put("title", title.trim()).put("material", material).put("policy", policy.toJson()))
        return sessionFrom(o)
    }

    suspend fun updatePolicy(sessionId: String, policy: EducationPolicy): EducationPolicy {
        val o = ApiClient.call("PUT", "/v1/education/sessions/$sessionId/policy", policy.toJson())
        return EducationPolicy.fromJson(o.getJSONObject("policy"))
    }

    suspend fun endSession(sessionId: String) {
        ApiClient.call("POST", "/v1/education/sessions/$sessionId/end", JSONObject())
    }

    suspend fun classSessions(classId: String): List<EducationSession> =
        ApiClient.call("GET", "/v1/education/classes/$classId/sessions").getJSONArray("sessions").objects().map(::sessionFrom)

    suspend fun activeStudentSessions(): List<EducationSession> {
        val response = ApiClient.call("GET", "/v1/education/student/active")
        serverClockOffsetMs = response.optLong("server_time", System.currentTimeMillis()) - System.currentTimeMillis()
        return response.getJSONArray("sessions").objects().map(::sessionFrom)
    }

    suspend fun setMaterialCompleted(sessionId: String, completed: Boolean) {
        ApiClient.call("POST", "/v1/education/sessions/$sessionId/progress", JSONObject().put("material_completed", completed))
    }

    suspend fun progress(sessionId: String): List<EducationProgress> =
        ApiClient.call("GET", "/v1/education/sessions/$sessionId/progress").getJSONArray("students").objects().map {
            EducationProgress(
                studentId = it.getString("student_id"), name = it.optString("name"), email = it.optString("email"),
                materialCompleted = it.optBoolean("material_completed"),
                quizScore = if (it.isNull("quiz_score")) null else it.optDouble("quiz_score"),
                updatedAt = if (it.isNull("updated_at")) null else it.optLong("updated_at"),
            )
        }

    suspend fun createQuiz(sessionId: String, title: String, questions: List<QuizQuestionDraft>): EducationQuiz {
        val q = JSONArray().apply {
            questions.forEach { item ->
                put(JSONObject().put("prompt", item.prompt).put("choices", JSONArray(item.choices)).put("correct_index", item.correctIndex))
            }
        }
        return quizFrom(ApiClient.call("POST", "/v1/education/sessions/$sessionId/quizzes",
            JSONObject().put("title", title.trim()).put("questions", q)))
    }

    suspend fun quizzes(sessionId: String): List<EducationQuiz> =
        ApiClient.call("GET", "/v1/education/sessions/$sessionId/quizzes").getJSONArray("quizzes").objects().map(::quizFrom)

    suspend fun submitQuiz(quizId: String, answers: List<Int>): QuizResult {
        val o = ApiClient.call("POST", "/v1/education/quizzes/$quizId/submit", JSONObject().put("answers", JSONArray(answers)))
        return QuizResult(o.getString("attempt_id"), o.optInt("correct"), o.optInt("total"), o.optDouble("score"))
    }

    suspend fun tutor(sessionId: String, question: String): String =
        ApiClient.call("POST", "/v1/education/sessions/$sessionId/tutor", JSONObject().put("question", question.trim())).getString("answer")

    suspend fun translate(sessionId: String, text: String, targetLanguage: String): String =
        ApiClient.call("POST", "/v1/education/sessions/$sessionId/translate",
            JSONObject().put("text", text).put("targetLanguage", targetLanguage)).getString("translated")

    suspend fun acknowledgePolicy(sessionId: String, deviceId: String, deviceOwner: Boolean): JSONObject =
        ApiClient.call("POST", "/v1/education/sessions/$sessionId/policy-ack",
            JSONObject().put("device_id", deviceId).put("device_owner", deviceOwner))

    private fun sessionFrom(o: JSONObject) = EducationSession(
        o.getString("id"), o.getString("class_id"), o.optString("title"), o.optString("material"),
        EducationPolicy.fromJson(o.optJSONObject("policy") ?: JSONObject()),
        o.optLong("started_at"), if (o.isNull("ended_at")) null else o.optLong("ended_at"),
        o.optLong("expires_at", o.optLong("started_at") + 45 * 60_000),
    )

    private fun quizFrom(o: JSONObject): EducationQuiz {
        val questions = o.getJSONArray("questions").objects().map { question ->
            val choices = question.getJSONArray("choices")
            QuizQuestion(question.getString("prompt"), (0 until choices.length()).map { choices.getString(it) })
        }
        return EducationQuiz(o.getString("id"), o.getString("session_id"), o.optString("title"), questions)
    }

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }

    private fun persist(next: List<StudyItem>) {
        items.value = next
        val array = JSONArray()
        next.forEach { item ->
            array.put(JSONObject().apply {
                put("id", item.id); put("title", item.title); put("subject", item.subject)
                put("done", item.done); put("completedAt", item.completedAt ?: JSONObject.NULL)
            })
        }
        prefs.edit().putString(KEY_ITEMS, array.toString()).apply()
    }

    private fun load(): List<StudyItem> {
        val raw = prefs.getString(KEY_ITEMS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                StudyItem(o.getString("id"), o.getString("title"), o.getString("subject"), o.getBoolean("done"),
                    if (o.isNull("completedAt")) null else o.getLong("completedAt"))
            }
        }.getOrDefault(emptyList())
    }
}
