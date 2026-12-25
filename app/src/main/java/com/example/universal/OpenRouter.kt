package com.example.universal

import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

/** OpenRouter's free models, its errors in plain words, and the sign-in that gives the app its own key. */
internal object OpenRouter {
    /** OpenRouter picks any free model that can handle the request. */
    const val FREE = "openrouter/free"

    fun isFree(model: String) = model == FREE || model.endsWith(":free")

    /** A strong free model first: OpenRouter's own pick is random and can land on a very small one. */
    fun freeModels(withPicture: Boolean) =
        listOf(if (withPicture) "nvidia/nemotron-3.5-super-vl:free" else "z-ai/glm-5.3:free", FREE)

    fun client(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .callTimeout(180, TimeUnit.SECONDS)
        .build()

    fun isUsedUpForToday(httpCode: Int, body: String) = httpCode == 429 && "free-models-per-day" in body

    /** Why a request failed and what to do about it. [httpCode] is 0 when OpenRouter never answered. */
    fun explain(httpCode: Int, body: String): String = when {
        httpCode == 0 -> "Couldn't reach OpenRouter. Check the internet connection."
        httpCode in 200..299 -> "The AI model returned an empty answer. Try again or pick another model."
        httpCode == 401 -> "OpenRouter rejected the key. Tap AI connected and sign in again."
        httpCode == 402 -> "Your OpenRouter account has no credit for this model. Pick Free models."
        httpCode == 404 && "data policy" in body ->
            "Your OpenRouter privacy settings block free models. You can allow them at openrouter.ai/settings/privacy."
        httpCode == 404 -> "That AI model isn't available. Pick another one."
        isUsedUpForToday(httpCode, body) -> "Today's free AI requests are used up. Try again tomorrow."
        httpCode == 429 -> "OpenRouter is limiting requests. Try again in a minute."
        else -> "OpenRouter error $httpCode. Try again in a minute."
    }

    class SignInFailed(message: String) : Exception(message)

    /**
     * Signs in through the browser and returns a new key, so nobody has to copy one.
     * [open] shows the sign-in page, and [approved] runs once the person has said yes.
     * This is OpenRouter's documented OAuth flow with PKCE: the code that comes back is useless without [verifier].
     */
    suspend fun signIn(open: suspend (Uri) -> Unit, approved: suspend () -> Unit): String = withContext(Dispatchers.IO) {
        val verifier = randomText()
        val path = "/${randomText()}"
        val code = listen().use { server ->
            open(
                Uri.parse("https://openrouter.ai/auth").buildUpon()
                    .appendQueryParameter("callback_url", "http://localhost:${server.localPort}$path")
                    .appendQueryParameter("code_challenge", urlSafe(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray())))
                    .appendQueryParameter("code_challenge_method", "S256")
                    .build()
            )
            waitForCode(server, path)
        }
        approved()
        exchange(code, verifier)
    }

    private fun randomText() = urlSafe(ByteArray(32).also { SecureRandom().nextBytes(it) })

    private fun urlSafe(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)

    /** Reachable from this phone only. */
    private fun listen(): ServerSocket {
        val thisPhone = InetAddress.getByName("127.0.0.1")
        return try {
            ServerSocket(3000, 8, thisPhone)
        } catch (e: IOException) {
            ServerSocket(0, 8, thisPhone)
        }
    }

    private suspend fun waitForCode(server: ServerSocket, path: String): String {
        server.soTimeout = 500 // wakes up often enough to notice a cancelled sign-in
        val giveUp = System.nanoTime() + TimeUnit.MINUTES.toNanos(15)
        while (System.nanoTime() < giveUp) {
            currentCoroutineContext().ensureActive()
            val browser = try {
                server.accept()
            } catch (e: SocketTimeoutException) {
                continue
            }
            val page = browser.use {
                val asked = askedFor(it)
                val found = asked?.takeIf { page -> page.path == path }
                it.answer(
                    when {
                        found == null -> "Nothing here."
                        found.getQueryParameter("code").isNullOrEmpty() -> "Sign-in was cancelled. Go back to PhoneClaw to try again."
                        else -> "Approved. Go back to PhoneClaw to finish."
                    },
                    if (found == null) "404 Not Found" else "200 OK"
                )
                found
            } ?: continue // browsers also ask for icons, and open spare connections
            return page.getQueryParameter("code")?.ifEmpty { null } ?: throw SignInFailed("Sign-in was cancelled.")
        }
        throw SignInFailed("Sign-in took too long. Please try again.")
    }

    /** Reads the whole request, because closing a socket with unread data can throw the answer away. */
    private fun askedFor(browser: Socket): Uri? = try {
        browser.soTimeout = 2000
        val reader = browser.getInputStream().bufferedReader()
        val lines = generateSequence { reader.readLine() }.takeWhile { it.isNotEmpty() }.take(200).toList()
        lines.firstOrNull()?.split(' ')?.takeIf { it.size == 3 && it[0] == "GET" }?.let { Uri.parse("http://localhost${it[1]}") }
    } catch (e: IOException) {
        null
    }

    private fun Socket.answer(message: String, status: String) = try {
        val page = "<!doctype html><meta name=viewport content='width=device-width'><title>PhoneClaw</title>" +
            "<body style='background:#1e1e2e;color:#cdd6f4;font:20px sans-serif;text-align:center;padding:30vh 24px'>$message"
        getOutputStream().write(
            ("HTTP/1.1 $status\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${page.toByteArray().size}\r\n" +
                "Cache-Control: no-store\r\nConnection: close\r\n\r\n$page").toByteArray()
        )
    } catch (e: IOException) {
        // The browser closed the page early. The code already arrived.
    }

    private suspend fun exchange(code: String, verifier: String): String {
        val body = JSONObject().put("code", code).put("code_verifier", verifier).put("code_challenge_method", "S256")
        val request = Request.Builder().url("https://openrouter.ai/api/v1/auth/keys")
            .post(body.toString().toRequestBody("application/json".toMediaType())).build()
        repeat(5) {
            currentCoroutineContext().ensureActive()
            try {
                client().newCall(request).execute().use { response ->
                    val answer = response.body?.string().orEmpty()
                    val key = try {
                        JSONObject(answer).optString("key")
                    } catch (e: JSONException) {
                        ""
                    }
                    if (key.isEmpty()) throw SignInFailed("OpenRouter didn't accept the sign-in (${response.code}). Please try again.")
                    return key
                }
            } catch (e: IOException) {
                delay(2000) // Android can hold back the network until the app is on screen again
            }
        }
        throw SignInFailed("Couldn't reach OpenRouter to finish signing in. Check the internet connection and try again.")
    }
}
