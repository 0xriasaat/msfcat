package me.riasaat.msfcat.data

import com.fasterxml.jackson.databind.ObjectMapper
import org.msgpack.jackson.dataformat.MessagePackFactory
import okhttp3.OkHttpClient
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager
import java.security.cert.X509Certificate

/**
 * Low-level client for the Metasploit Framework RPC service (`msfrpcd`).
 *
 * Transport: HTTP POST of a MessagePack-encoded array `[method, token?, args...]` to
 * `/api/1.0/`, per the documented MSF RPC protocol. The first call is `auth.login`,
 * which returns a token that is injected into every subsequent authenticated call.
 *
 * msfrpcd commonly uses a self-signed TLS cert, so SSL verification is relaxed when
 * `useSsl` is true (this client targets a lab server the operator controls).
 *
 * All calls are blocking; invoke them from a background dispatcher (the repository does).
 */
class MsfRpcClient(
    private val host: String,
    private val port: Int,
    private val useSsl: Boolean
) {
    private val mapper = ObjectMapper(MessagePackFactory())
    private val mediaType = "binary/message-pack".toMediaType()
    private val baseUrl = "${if (useSsl) "https" else "http"}://$host:$port/api/1.0/"

    @Volatile
    var token: String? = null
        private set

    private val client: OkHttpClient = buildClient(useSsl)

    val isAuthenticated: Boolean get() = token != null

    /** Authenticate; on success stores the session token. Returns true on success. */
    fun login(username: String, password: String): Boolean {
        val resp = rawCall(listOf("auth.login", username, password))
        val map = resp as? Map<*, *> ?: return false
        if (stringOf(map["result"]) == "success") {
            token = stringOf(map["token"])
            return token != null
        }
        return false
    }

    fun logout() {
        val t = token ?: return
        try { rawCall(listOf("auth.logout", t, t)) } catch (_: Exception) {}
        token = null
    }

    /**
     * Invoke an authenticated RPC method. The session token is inserted automatically
     * as the first argument (the MSF RPC convention for everything except `auth.login`).
     */
    fun call(method: String, vararg args: Any?): Any? {
        val t = token ?: throw IllegalStateException("Not authenticated with msfrpcd")
        val payload = ArrayList<Any?>(args.size + 2)
        payload.add(method)
        payload.add(t)
        payload.addAll(args)
        return rawCall(payload)
    }

    private fun rawCall(payload: List<Any?>): Any? {
        val body = mapper.writeValueAsBytes(payload).toRequestBody(mediaType)
        val request = Request.Builder().url(baseUrl).post(body).build()
        client.newCall(request).execute().use { response ->
            val bytes = response.body?.bytes() ?: throw IOException("Empty RPC response")
            if (!response.isSuccessful && bytes.isEmpty()) {
                throw IOException("RPC HTTP ${response.code}")
            }
            val decoded = mapper.readValue(bytes, Any::class.java)
            // MSF RPC reports errors as a map containing "error":true
            if (decoded is Map<*, *> && decoded["error"] == true) {
                val msg = stringOf(decoded["error_message"]) ?: stringOf(decoded["error_string"]) ?: "RPC error"
                throw IOException(msg)
            }
            return decoded
        }
    }

    private fun buildClient(useSsl: Boolean): OkHttpClient {
        val b = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
        if (useSsl) {
            // msfrpcd ships a self-signed certificate; trust it for the lab endpoint.
            val trustAll = object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
            }
            val ssl = SSLContext.getInstance("TLS").apply {
                init(null, arrayOf(trustAll), java.security.SecureRandom())
            }
            b.sslSocketFactory(ssl.socketFactory, trustAll)
            b.hostnameVerifier { _, _ -> true }
        }
        return b.build()
    }

    companion object {
        /** Coerce an MSF RPC value (often a String or byte[]) to String. */
        fun stringOf(v: Any?): String? = when (v) {
            null -> null
            is String -> v
            is ByteArray -> String(v, Charsets.UTF_8)
            else -> v.toString()
        }

        fun intOf(v: Any?): Int? = when (v) {
            is Number -> v.toInt()
            is String -> v.toIntOrNull()
            is ByteArray -> String(v, Charsets.UTF_8).toIntOrNull()
            else -> null
        }
    }
}

