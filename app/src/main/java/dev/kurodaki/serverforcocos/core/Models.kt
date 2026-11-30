package dev.kurodaki.serverforcocos.core

import org.json.JSONArray
import org.json.JSONObject

enum class JobState { QUEUED, UPLOADING, WAITING, BUILDING, DOWNLOADING, SUCCESS, FAILED, CANCELLED;
    val finished get() = this == SUCCESS || this == FAILED || this == CANCELLED
}

data class Problem(val file: String, val line: Int, val column: Int, val severity: String, val message: String) {
    fun toJson() = JSONObject().put("file", file).put("line", line).put("column", column)
        .put("severity", severity).put("message", message)

    companion object {
        fun fromJson(o: JSONObject) = Problem(o.optString("file"), o.optInt("line"), o.optInt("column"),
            o.optString("severity"), o.optString("message"))
    }
}

data class BuildJob(
    val id: String,
    val appName: String,
    val packageName: String,
    val buildType: String,
    val createdAt: Long = System.currentTimeMillis(),
    var state: JobState = JobState.QUEUED,
    var progress: Float = 0f,
    var stage: String = "Queued",
    var runId: Long = 0,
    var runUrl: String = "",
    var commitSha: String = "",
    var apkPath: String = "",
    var apkSize: Long = 0,
    var finishedAt: Long = 0,
    var error: String = "",
    val log: MutableList<String> = mutableListOf(),
    val problems: MutableList<Problem> = mutableListOf(),
) {
    val durationMs: Long get() = (if (finishedAt > 0) finishedAt else System.currentTimeMillis()) - createdAt

    fun toJson(includeLog: Boolean = false, since: Int = 0): JSONObject = synchronized(this) {
        JSONObject()
            .put("id", id).put("appName", appName).put("package", packageName).put("buildType", buildType)
            .put("createdAt", createdAt).put("state", state.name.lowercase()).put("finished", state.finished)
            .put("progress", progress.toDouble()).put("stage", stage).put("runId", runId).put("runUrl", runUrl)
            .put("commit", commitSha).put("apkReady", apkPath.isNotEmpty()).put("apkSize", apkSize)
            .put("durationMs", durationMs).put("error", error).put("logSize", log.size)
            .put("problems", JSONArray(problems.map { it.toJson() }))
            .also { if (includeLog) it.put("log", JSONArray(log.drop(since.coerceIn(0, log.size)))) }
    }

    companion object {
        fun fromJson(o: JSONObject): BuildJob {
            val j = BuildJob(o.getString("id"), o.optString("appName"), o.optString("package"),
                o.optString("buildType", "release"), o.optLong("createdAt"))
            j.state = runCatching { JobState.valueOf(o.optString("state").uppercase()) }.getOrDefault(JobState.FAILED)
            if (!j.state.finished) { j.state = JobState.FAILED; j.error = "Interrupted (app was closed)" }
            j.progress = o.optDouble("progress", 0.0).toFloat()
            j.stage = o.optString("stage"); j.runId = o.optLong("runId"); j.runUrl = o.optString("runUrl")
            j.commitSha = o.optString("commit"); j.apkPath = o.optString("apkPath"); j.apkSize = o.optLong("apkSize")
            j.finishedAt = o.optLong("finishedAt"); if (j.error.isEmpty()) j.error = o.optString("error")
            o.optJSONArray("log")?.let { a -> for (i in 0 until a.length()) j.log.add(a.getString(i)) }
            o.optJSONArray("problems")?.let { a -> for (i in 0 until a.length()) j.problems.add(Problem.fromJson(a.getJSONObject(i))) }
            return j
        }
    }
}
