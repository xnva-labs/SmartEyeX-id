package com.xnvalabs.smarteyex.data.autoreply

import com.xnvalabs.smarteyex.data.net.ApiClient
import com.xnvalabs.smarteyex.data.net.CloudGate
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

/**
 * Panggilan POST /v1/xnai/autoreply. Hanya pesan kontak terpilih (paling banyak 6 baris) dan profil singkat pemilik yang dikirim, dan
 * hanya bila Cloud Processing diizinkan. Server tidak menyimpan isi pesan (docs/PRIVACY_POLICY.md). Bentuk data ada di [AutoReplyWire].
 */
object AutoReplyServerClient : AutoReplyEngine.Server {
    private const val PATH = "/v1/xnai/autoreply"
    private const val TIMEOUT_MS = 20_000

    override suspend fun reply(request: AutoReplyEngine.Request): kotlin.Result<AutoReplyEngine.ServerReply> {
        CloudGate.check()?.let { return kotlin.Result.failure(AutoReplyEngine.ServerError(it, retryable = false)) }
        val lines = AutoReplyWire.lines(request)
        if (lines.isEmpty()) return kotlin.Result.failure(AutoReplyEngine.ServerError("tidak ada pesan kontak untuk dibalas", retryable = false))
        val array = JSONArray()
        for (l in lines) array.put(JSONObject().put("who", l.who).put("text", l.text))
        val body = JSONObject()
            .put("contact", request.contact.take(80))
            .put("owner", request.owner.take(60))
            .put("style", request.style.take(120))
            .put("note", request.note.take(200))
            .put("lines", array)
        return try {
            val res = ApiClient.call("POST", PATH, body, timeoutMs = TIMEOUT_MS)
            kotlin.Result.success(
                AutoReplyWire.reply(
                    text = res.optString("reply", ""),
                    crisis = res.optBoolean("crisis", false),
                    crisisLevel = res.optString("crisisLevel", ""),
                    skip = res.optBoolean("skip", false),
                    fallback = res.optBoolean("fallback", false),
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiClient.ApiException) {
            kotlin.Result.failure(AutoReplyEngine.ServerError(ApiClient.describe(e), AutoReplyWire.retryable(e.status, e.code)))
        } catch (e: Throwable) {
            kotlin.Result.failure(AutoReplyEngine.ServerError(ApiClient.describe(e), retryable = false))
        }
    }
}
