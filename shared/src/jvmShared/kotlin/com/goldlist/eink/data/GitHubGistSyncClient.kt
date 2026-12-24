package com.goldlist.eink.data

import com.goldlist.eink.logic.StateMerger
import com.goldlist.eink.model.GoldlistState
import com.goldlist.eink.model.SyncErrorCode
import com.goldlist.eink.model.SyncOutcome
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Synchronizes [GoldlistState] via a single private GitHub Gist named [SYNC_FILENAME].
 *
 * - Automatically discovers an existing Gist with [SYNC_FILENAME] on the user's account
 *   so setting up a second device requires ONLY pasting the same GitHub token.
 * - Never uploads device-local secrets ([geminiApiKey], [githubToken]).
 * - Performs a conflict-safe two-way [StateMerger.merge] before pushing updates.
 */
object GitHubGistSyncClient {

    const val SYNC_FILENAME = "goldlist_eink_sync.json"
    private const val API_BASE = "https://api.github.com"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    fun sync(localState: GoldlistState): SyncOutcome {
        val token = localState.settings.githubToken.trim()
        if (token.isEmpty()) {
            return SyncOutcome.Error(SyncErrorCode.MISSING_TOKEN)
        }

        return try {
            val knownGistId = localState.settings.githubGistId.trim()
            val existingGistId: String? = when {
                knownGistId.isNotEmpty() -> {
                    when (val check = fetchGistContent(token, knownGistId)) {
                        is GistFetchResult.Found -> {
                            return mergeAndPush(token, knownGistId, localState, check.content)
                        }
                        is GistFetchResult.NotFound -> findSyncGistId(token)
                        is GistFetchResult.Error -> return SyncOutcome.Error(check.code, check.detail)
                    }
                }
                else -> findSyncGistId(token)
            }

            if (existingGistId == null) {
                createPrivateGist(token, localState)
            } else {
                when (val fetched = fetchGistContent(token, existingGistId)) {
                    is GistFetchResult.Found -> mergeAndPush(token, existingGistId, localState, fetched.content)
                    is GistFetchResult.NotFound -> createPrivateGist(token, localState)
                    is GistFetchResult.Error -> SyncOutcome.Error(fetched.code, fetched.detail)
                }
            }
        } catch (e: UnauthorizedSyncException) {
            SyncOutcome.Error(SyncErrorCode.UNAUTHORIZED, "${e.statusCode}")
        } catch (e: Exception) {
            SyncOutcome.Error(SyncErrorCode.NETWORK, e.message ?: "")
        }
    }

    private fun mergeAndPush(
        token: String,
        gistId: String,
        localState: GoldlistState,
        remoteJsonText: String
    ): SyncOutcome {
        val remoteState = try {
            if (remoteJsonText.isBlank()) {
                GoldlistState()
            } else {
                GoldlistRepository.deserialize(remoteJsonText, localState.settings.language)
            }
        } catch (_: Exception) {
            return SyncOutcome.Error(SyncErrorCode.PARSE_FAILED)
        }

        val merged = StateMerger.merge(localState, remoteState).let { state ->
            state.copy(settings = state.settings.copy(githubGistId = gistId))
        }

        val uploadText = GoldlistRepository.serialize(merged, includeSecrets = false).toString(2)
        val payload = JSONObject().apply {
            put("description", "Goldlist App Sync (Private)")
            put(
                "files",
                JSONObject().put(
                    SYNC_FILENAME,
                    JSONObject().put("content", uploadText)
                )
            )
        }

        val req = baseRequestBuilder("$API_BASE/gists/$gistId", token)
            .patch(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                return mapHttpError(resp.code, body)
            }
            return SyncOutcome.Success(
                mergedState = merged,
                gistId = gistId,
                syncedAtMillis = System.currentTimeMillis()
            )
        }
    }

    private fun createPrivateGist(token: String, localState: GoldlistState): SyncOutcome {
        val uploadText = GoldlistRepository.serialize(localState, includeSecrets = false).toString(2)
        val payload = JSONObject().apply {
            put("description", "Goldlist App Sync (Private)")
            put("public", false)
            put(
                "files",
                JSONObject().put(
                    SYNC_FILENAME,
                    JSONObject().put("content", uploadText)
                )
            )
        }

        val req = baseRequestBuilder("$API_BASE/gists", token)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                return mapHttpError(resp.code, body)
            }
            val createdId = JSONObject(body).optString("id", "")
            if (createdId.isEmpty()) {
                return SyncOutcome.Error(SyncErrorCode.PARSE_FAILED)
            }
            val updatedLocal = localState.copy(
                settings = localState.settings.copy(githubGistId = createdId)
            )
            return SyncOutcome.Success(
                mergedState = updatedLocal,
                gistId = createdId,
                syncedAtMillis = System.currentTimeMillis()
            )
        }
    }

    private fun findSyncGistId(token: String): String? {
        val req = baseRequestBuilder("$API_BASE/gists?per_page=100", token)
            .get()
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (resp.code == 401 || resp.code == 403) {
                throw UnauthorizedSyncException(resp.code)
            }
            if (!resp.isSuccessful) return null
            val arr = JSONArray(body)
            for (i in 0 until arr.length()) {
                val gist = arr.optJSONObject(i) ?: continue
                val files = gist.optJSONObject("files") ?: continue
                if (files.has(SYNC_FILENAME)) {
                    val id = gist.optString("id", "")
                    if (id.isNotEmpty()) return id
                }
            }
            return null
        }
    }

    private sealed interface GistFetchResult {
        data class Found(val content: String) : GistFetchResult
        data object NotFound : GistFetchResult
        data class Error(val code: SyncErrorCode, val detail: String = "") : GistFetchResult
    }

    private fun fetchGistContent(token: String, gistId: String): GistFetchResult {
        val req = baseRequestBuilder("$API_BASE/gists/$gistId", token)
            .get()
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (resp.code == 404) return GistFetchResult.NotFound
            if (resp.code == 401 || resp.code == 403) {
                return GistFetchResult.Error(SyncErrorCode.UNAUTHORIZED, "${resp.code}")
            }
            if (!resp.isSuccessful) {
                return GistFetchResult.Error(SyncErrorCode.HTTP_ERROR, "${resp.code}")
            }

            val root = JSONObject(body)
            val files = root.optJSONObject("files") ?: return GistFetchResult.Found("")
            val fileObj = files.optJSONObject(SYNC_FILENAME) ?: return GistFetchResult.Found("")

            val isTruncated = fileObj.optBoolean("truncated", false)
            val rawUrl = fileObj.optString("raw_url", "")
            if (isTruncated && rawUrl.isNotEmpty()) {
                val rawReq = baseRequestBuilder(rawUrl, token).get().build()
                httpClient.newCall(rawReq).execute().use { rawResp ->
                    if (!rawResp.isSuccessful) {
                        return GistFetchResult.Error(SyncErrorCode.HTTP_ERROR, "${rawResp.code}")
                    }
                    return GistFetchResult.Found(rawResp.body?.string().orEmpty())
                }
            }
            return GistFetchResult.Found(fileObj.optString("content", ""))
        }
    }

    private fun baseRequestBuilder(url: String, token: String): Request.Builder =
        Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "Goldlist-EInk-App")

    private fun mapHttpError(statusCode: Int, body: String): SyncOutcome.Error =
        when (statusCode) {
            401, 403 -> SyncOutcome.Error(SyncErrorCode.UNAUTHORIZED, "$statusCode")
            404 -> SyncOutcome.Error(SyncErrorCode.NOT_FOUND, "404")
            else -> {
                val msg = try {
                    JSONObject(body).optString("message", "").take(120)
                } catch (_: Exception) {
                    body.take(120)
                }
                SyncOutcome.Error(SyncErrorCode.HTTP_ERROR, "$statusCode: $msg")
            }
        }

    private class UnauthorizedSyncException(val statusCode: Int) : RuntimeException("HTTP $statusCode")
}
