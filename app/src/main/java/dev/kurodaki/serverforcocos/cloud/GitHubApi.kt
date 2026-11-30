package dev.kurodaki.serverforcocos.cloud

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class GitHubException(val code: Int, message: String) : IOException(message)

/** Minimal GitHub REST client (no external JSON libs). */
class GitHubApi(private val token: String) {
    private val json = "application/json; charset=utf-8".toMediaType()

    private fun req(path: String) = Request.Builder()
        .url(if (path.startsWith("http")) path else "https://api.github.com$path")
        .header("Authorization", "Bearer $token")
        .header("Accept", "application/vnd.github+json")
        .header("X-GitHub-Api-Version", "2022-11-28")
        .header("User-Agent", "ServerForCocos")

    private fun call(r: Request): String {
        client.newCall(r).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                val msg = runCatching { JSONObject(body).optString("message") }.getOrNull().orEmpty()
                throw GitHubException(res.code, "GitHub ${res.code}: ${msg.ifBlank { res.message }}")
            }
            return body
        }
    }

    fun get(path: String): JSONObject = JSONObject(call(req(path).get().build()).ifBlank { "{}" })
    fun getArray(path: String): JSONArray = JSONArray(call(req(path).get().build()))
    fun post(path: String, body: JSONObject): JSONObject =
        JSONObject(call(req(path).post(body.toString().toRequestBody(json)).build()).ifBlank { "{}" })
    fun patch(path: String, body: JSONObject): JSONObject =
        JSONObject(call(req(path).patch(body.toString().toRequestBody(json)).build()).ifBlank { "{}" })

    fun exists(path: String): Boolean = try { get(path); true } catch (e: GitHubException) {
        if (e.code == 404) false else throw e
    }

    /** Downloads a (redirecting) binary resource such as an artifact zip. OkHttp drops the
     *  Authorization header automatically when redirected to another host. */
    fun download(url: String, dest: File) {
        client.newCall(req(url).header("Accept", "application/vnd.github+json").get().build()).execute().use { res ->
            if (!res.isSuccessful) throw GitHubException(res.code, "Download failed (${res.code})")
            dest.parentFile?.mkdirs()
            res.body!!.byteStream().use { input -> dest.outputStream().use { input.copyTo(it) } }
        }
    }

    companion object {
        val client: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }
}
