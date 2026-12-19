package com.fm.runnermanager.adapters

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Minimal GitHub App device-flow + read-only REST client foundation.
 *
 * Security boundaries:
 * - Caller must obtain the Client ID from the user's registered GitHub App.
 * - Never pass a client secret or PAT; GitHub App device flow uses a public Client ID.
 * - Call every method off the Android main thread.
 * - Access tokens are accepted only as method arguments and are never persisted or logged here.
 * - Keep token storage/session handling outside this class and use a reviewed encrypted vault.
 * - This class intentionally exposes no write/dispatch/runner registration endpoints.
 */
internal object GitHubInputValidation {
    fun requireClientId(value: String) {
        require(value.isNotBlank()) { "GitHub App Client ID is required" }
        require(!value.contains("\n") && !value.contains("\r")) { "Invalid Client ID" }
    }

    fun requireRepositoryPathPart(value: String) {
        require(value.matches(Regex("[A-Za-z0-9_.-]+")) && value != "." && value != "..") {
            "Invalid repository path"
        }
    }
}

class GitHubDeviceFlowClient(
    private val clientId: String,
    private val connectTimeoutMs: Int = 12_000,
    private val readTimeoutMs: Int = 15_000
) {
    data class DeviceCode(
        val deviceCode: String,
        val userCode: String,
        val verificationUri: String,
        val expiresInSeconds: Long,
        val intervalSeconds: Long
    )

    data class TokenPoll(
        val accessToken: String? = null,
        val refreshToken: String? = null,
        val expiresInSeconds: Long? = null,
        val error: String? = null,
        val intervalSeconds: Long? = null
    )

    data class Identity(val login: String, val name: String?)
    private data class Installation(val id: Long, val account: String, val appSlug: String)
    data class Repository(
        val owner: String,
        val name: String,
        val isPrivate: Boolean,
        val htmlUrl: String
    )
    data class WorkflowRun(
        val id: Long,
        val name: String,
        val status: String,
        val conclusion: String?,
        val htmlUrl: String,
        val updatedAt: String
    )
    data class Runner(
        val id: Long,
        val name: String,
        val status: String,
        val busy: Boolean,
        val labels: List<String>
    )

    init {
        require(clientId.isNotBlank()) { "GitHub App Client ID is required" }
        require(!clientId.contains("\n") && !clientId.contains("\r")) { "Invalid Client ID" }
    }

    /** Start GitHub App device authorization. Do not call on the UI thread. */
    fun requestDeviceCode(): DeviceCode {
        val json = postForm(
            "https://github.com/login/device/code",
            mapOf("client_id" to clientId),
            acceptJson = true
        )
        return DeviceCode(
            deviceCode = json.getString("device_code"),
            userCode = json.getString("user_code"),
            verificationUri = json.optString("verification_uri", "https://github.com/login/device"),
            expiresInSeconds = json.optLong("expires_in", 0L),
            intervalSeconds = json.optLong("interval", 5L).coerceAtLeast(1L)
        )
    }

    /**
     * Poll once only; caller controls delay/retries using intervalSeconds and must stop
     * after expiry. Typical errors include authorization_pending, slow_down, expired_token,
     * access_denied and incorrect_client_credentials.
     */
    fun pollDeviceToken(deviceCode: String): TokenPoll {
        val json = postForm(
            "https://github.com/login/oauth/access_token",
            mapOf(
                "client_id" to clientId,
                "device_code" to deviceCode,
                "grant_type" to "urn:ietf:params:oauth:grant-type:device_code"
            ),
            acceptJson = true
        )
        val token = json.optString("access_token").takeIf { it.isNotBlank() }
        return TokenPoll(
            accessToken = token,
            refreshToken = json.optString("refresh_token").takeIf { it.isNotBlank() && it != "null" },
            expiresInSeconds = json.optLong("expires_in", 0L).takeIf { it > 0L },
            error = json.optString("error").takeIf { it.isNotBlank() },
            intervalSeconds = json.optLong("interval", 0L).takeIf { it > 0L }
        )
    }

    /** Refresh a GitHub App user token. GitHub rotates refresh tokens on renewal. */
    fun refreshToken(refreshToken: String): TokenPoll {
        val json = postForm(
            "https://github.com/login/oauth/access_token",
            mapOf(
                "client_id" to clientId,
                "grant_type" to "refresh_token",
                "refresh_token" to refreshToken
            ),
            acceptJson = true
        )
        val token = json.optString("access_token").takeIf { it.isNotBlank() }
        val error = json.optString("error").takeIf { it.isNotBlank() }
        if (token == null) {
            throw IllegalStateException("GitHub token refresh failed: " + (error ?: "no access token returned"))
        }
        return TokenPoll(
            accessToken = token,
            refreshToken = json.optString("refresh_token").takeIf { it.isNotBlank() && it != "null" },
            expiresInSeconds = json.optLong("expires_in", 0L).takeIf { it > 0L },
            error = error
        )
    }

    fun identity(accessToken: String): Identity {
        val json = getJson("https://api.github.com/user", accessToken)
        return Identity(
            login = json.getString("login"),
            name = json.optString("name").takeIf { it.isNotBlank() }
        )
    }

    /**
     * Lists repositories granted to this GitHub App through its installations.
     *
     * Match DroidRunner's discovery model: enumerate the installations visible to
     * this user token, then enumerate repositories for each installation. This is
     * intentionally not /user/repos, which describes the user's repository view
     * rather than the exact repository grants made to this GitHub App.
     *
     * Pagination is bounded per endpoint; results are deduplicated by full name.
     */
    fun repositories(accessToken: String, maxPages: Int = 10): List<Repository> {
        require(maxPages in 1..10) { "maxPages must be between 1 and 10" }
        val installations = listInstallations(accessToken, maxPages)
        val result = linkedMapOf<String, Repository>()
        for (installation in installations) {
            for (page in 1..maxPages) {
                val payload = getJson(
                    "https://api.github.com/user/installations/${installation.id}/repositories?per_page=100&page=$page",
                    accessToken
                )
                val array = payload.optJSONArray("repositories") ?: JSONArray()
                for (i in 0 until array.length()) {
                    val item = array.getJSONObject(i)
                    val fullName = item.optString("full_name")
                    val owner = item.optJSONObject("owner")?.optString("login")
                        ?.takeIf { it.isNotBlank() }
                        ?: fullName.substringBefore('/').takeIf { fullName.contains('/') }.orEmpty()
                    val name = item.optString("name").ifBlank {
                        fullName.substringAfter('/', "")
                    }
                    if (owner.isNotBlank() && name.isNotBlank()) {
                        result["$owner/$name"] = Repository(
                            owner = owner,
                            name = name,
                            isPrivate = item.optBoolean("private", false),
                            htmlUrl = item.optString("html_url")
                        )
                    }
                }
                if (array.length() < 100) break
            }
        }
        return result.values.toList()
    }

    private fun listInstallations(accessToken: String, maxPages: Int): List<Installation> {
        val result = mutableListOf<Installation>()
        for (page in 1..maxPages) {
            val payload = getJson(
                "https://api.github.com/user/installations?per_page=100&page=$page",
                accessToken
            )
            val array = payload.optJSONArray("installations") ?: JSONArray()
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                val id = item.optLong("id")
                val account = item.optJSONObject("account")?.optString("login").orEmpty()
                if (id > 0L && account.isNotBlank()) {
                    result += Installation(
                        id = id,
                        account = account,
                        appSlug = item.optString("app_slug")
                    )
                }
            }
            if (array.length() < 100) break
        }
        return result
    }

    fun workflowRuns(accessToken: String, owner: String, repo: String): List<WorkflowRun> {
        requireSafePathPart(owner)
        requireSafePathPart(repo)
        val array = getJson(
            "https://api.github.com/repos/$owner/$repo/actions/runs?per_page=30",
            accessToken
        ).optJSONArray("workflow_runs") ?: JSONArray()
        return (0 until array.length()).map { i ->
            val item = array.getJSONObject(i)
            WorkflowRun(
                id = item.optLong("id"),
                name = item.optString("name", item.optString("display_title")),
                status = item.optString("status", "unknown"),
                conclusion = item.optString("conclusion").takeIf { it.isNotBlank() && it != "null" },
                htmlUrl = item.optString("html_url"),
                updatedAt = item.optString("updated_at")
            )
        }
    }

    fun runners(accessToken: String, owner: String, repo: String): List<Runner> {
        requireSafePathPart(owner)
        requireSafePathPart(repo)
        val array = getJson(
            "https://api.github.com/repos/$owner/$repo/actions/runners?per_page=100",
            accessToken
        ).optJSONArray("runners") ?: JSONArray()
        return (0 until array.length()).map { i ->
            val item = array.getJSONObject(i)
            val labelsArray = item.optJSONArray("labels") ?: JSONArray()
            Runner(
                id = item.optLong("id"),
                name = item.optString("name"),
                status = item.optString("status", "unknown"),
                busy = item.optBoolean("busy", false),
                labels = (0 until labelsArray.length()).mapNotNull { j ->
                    labelsArray.optJSONObject(j)?.optString("name")?.takeIf { it.isNotBlank() }
                }
            )
        }
    }

    private fun requireSafePathPart(value: String) {
        GitHubInputValidation.requireRepositoryPathPart(value)
    }

    private fun getJson(url: String, token: String): JSONObject {
        require(token.isNotBlank()) { "Authorization required" }
        return request(url, "GET", null, token, acceptJson = true).let(::JSONObject)
    }

    private fun getArray(url: String, token: String): JSONArray {
        require(token.isNotBlank()) { "Authorization required" }
        return request(url, "GET", null, token, acceptJson = true).let(::JSONArray)
    }

    private fun postForm(url: String, values: Map<String, String>, acceptJson: Boolean): JSONObject {
        val body = values.entries.joinToString("&") { (key, value) ->
            URLEncoder.encode(key, StandardCharsets.UTF_8.name()) + "=" +
                URLEncoder.encode(value, StandardCharsets.UTF_8.name())
        }
        return request(url, "POST", body, null, acceptJson).let(::JSONObject)
    }

    private fun request(
        url: String,
        method: String,
        body: String?,
        token: String?,
        acceptJson: Boolean
    ): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            setRequestProperty("Accept", if (acceptJson) "application/json" else "application/vnd.github+json")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            setRequestProperty("User-Agent", "FM-Runner-Manager-Android")
            if (token != null) setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=utf-8")
            }
        }
        try {
            if (body != null) {
                connection.outputStream.use { output ->
                    output.write(body.toByteArray(StandardCharsets.UTF_8))
                }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.use { input ->
                BufferedReader(InputStreamReader(input, StandardCharsets.UTF_8)).readText()
            }.orEmpty()
            if (code !in 200..299) {
                // Deliberately omit response body and headers to avoid leaking sensitive data.
                throw IllegalStateException("GitHub request failed (HTTP $code)")
            }
            return response
        } finally {
            connection.disconnect()
        }
    }
}
