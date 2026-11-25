/*
 * Copyright (C) 2026 Whiscake
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU General Public License
 * as published by the Free Software Foundation; either version 2
 * of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program; If not, see <http://www.gnu.org/licenses/>.
 */
package com.buzbuz.smartautoclicker.activity.library

import android.util.Base64

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

import org.json.JSONArray
import org.json.JSONObject

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * What a creator posts to the library.
 *
 * @param stem the file name of the config, without extension. The same name updates the config posted before.
 * @param zip the backup of the config.
 * @param name the name shown in the library.
 * @param author the author shown in the library, the creator name unless another one is written.
 * @param description what the config does.
 * @param tags the tags of the config.
 * @param screen the resolution the config was made for, like 900x1600.
 */
data class LibraryPost(
    val stem: String,
    val zip: File,
    val name: String,
    val author: String,
    val description: String,
    val tags: List<String>,
    val screen: String,
)

/**
 * Send a post to the library in one push, on its own submit/ branch: the zip, its info file and a submission file
 * signed with the creator key. The library checks the signature and publishes it by itself.
 *
 * @return the branch the post was pushed to.
 */
suspend fun Creator.send(post: LibraryPost): String = withContext(Dispatchers.IO) {
    val file = "${post.stem}.zip"
    val zipBytes = post.zip.readBytes()
    val info = (JSONObject()
        .put("name", post.name)
        .put("description", post.description)
        .put("author", post.author)
        .put("creator", name)
        .put("tags", JSONArray(post.tags))
        .put("screen", post.screen)
        .toString(2) + "\n").toByteArray(Charsets.UTF_8)
    push(ACTION_POST, file, "Post ${post.name} by $name", mapOf(
        "configs/$file" to zipBytes,
        "configs/${post.stem}.info.json" to info,
    ))
}

/**
 * Ask the library to remove a config posted by this creator, with a signed submission file on its own submit/ branch.
 *
 * @param stem the file name of the config, without extension.
 * @return the branch the request was pushed to.
 */
suspend fun Creator.remove(stem: String): String = withContext(Dispatchers.IO) {
    push(ACTION_REMOVE, "$stem.zip", "Remove $stem by $name", emptyMap())
}

/**
 * Push the [files] and a signed submission file for an [action] on a [file], in one commit on a new submit/ branch
 * made from main.
 */
private fun Creator.push(action: String, file: String, message: String, files: Map<String, ByteArray>): String {
    val time = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        .apply { timeZone = TimeZone.getTimeZone("UTC") }
        .format(Date())
    val zipSha = files["configs/$file"]?.let(::sha256).orEmpty()
    val infoSha = files.entries.firstOrNull { it.key.endsWith(INFO_SUFFIX) }?.value?.let(::sha256).orEmpty()
    val submission = (JSONObject()
        .put("action", action)
        .put("author", name)
        .put("file", file)
        .put("zip_sha256", zipSha)
        .put("info_sha256", infoSha)
        .put("time", time)
        .put("signature", sign(listOf(action, name, file, zipSha, infoSha, time).joinToString("\n")))
        .toString(2) + "\n").toByteArray(Charsets.UTF_8)

    val main = github("GET", "git/ref/heads/main").getJSONObject("object").getString("sha")
    val baseTree = github("GET", "git/commits/$main").getJSONObject("tree").getString("sha")
    val tree = JSONArray()
    (files + (SUBMISSION_FILE to submission)).forEach { (path, content) -> tree.put(treeEntry(path, blob(content))) }
    val treeSha = github("POST", "git/trees", JSONObject().put("base_tree", baseTree).put("tree", tree)).getString("sha")
    val commit = github("POST", "git/commits", JSONObject()
        .put("message", message)
        .put("tree", treeSha)
        .put("parents", JSONArray().put(main))
    ).getString("sha")

    val branch = "submit/${branchName(name)}/${time.replace(Regex("[^0-9]"), "")}"
    github("POST", "git/refs", JSONObject().put("ref", "refs/heads/$branch").put("sha", commit))
    return branch
}

/**
 * @return the creator who posted a config of the library index, or its author for a config posted before the author
 * could be changed.
 */
fun JSONObject.postedBy(): String = optString("creator").ifEmpty { optString("author") }

/** @return the config file name for a [name]: letters, digits, spaces and - _ ( ) only. */
fun postStem(name: String): String =
    name.replace(Regex("[^\\p{L}\\p{N} ()_-]"), " ").replace(Regex("\\s+"), " ").trim().ifEmpty { "config" }

private fun Creator.sign(message: String): String =
    Mac.getInstance(HMAC).run {
        init(SecretKeySpec(key.toByteArray(Charsets.UTF_8), HMAC))
        doFinal(message.toByteArray(Charsets.UTF_8)).toHex()
    }

private fun Creator.blob(content: ByteArray): String = github("POST", "git/blobs", JSONObject()
    .put("content", Base64.encodeToString(content, Base64.NO_WRAP))
    .put("encoding", "base64")
).getString("sha")

private fun treeEntry(path: String, sha: String) =
    JSONObject().put("path", path).put("mode", "100644").put("type", "blob").put("sha", sha)

/** Call the GitHub API of the library repository with the creator token. */
private fun Creator.github(method: String, path: String, body: JSONObject? = null): JSONObject {
    val connection = (URL("$GITHUB_API/repos/$LIBRARY_REPOSITORY/$path").openConnection() as HttpURLConnection).apply {
        requestMethod = method
        connectTimeout = TIMEOUT_MS
        readTimeout = TIMEOUT_MS
        setRequestProperty("Authorization", "Bearer $token")
        setRequestProperty("Accept", "application/vnd.github+json")
        setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        if (body != null) {
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        }
    }
    try {
        val code = connection.responseCode
        if (code !in 200..299) {
            val reason = connection.errorStream?.bufferedReader()?.use { it.readText() }
                ?.let { runCatching { JSONObject(it).optString("message") }.getOrNull() }
                ?.takeIf { it.isNotBlank() }
            throw IllegalStateException(listOfNotNull("GitHub $code", reason).joinToString(": "))
        }
        return JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
    } finally {
        connection.disconnect()
    }
}

private fun branchName(name: String): String =
    name.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty { "creator" }

private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).toHex()

private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

/** The repository of the library, where the posts are sent. */
private const val LIBRARY_REPOSITORY = "barone138/ykwp-clicker-library"
private const val GITHUB_API = "https://api.github.com"
private const val SUBMISSION_FILE = "submission.json"
private const val INFO_SUFFIX = ".info.json"
private const val ACTION_POST = "post"
private const val ACTION_REMOVE = "remove"
private const val HMAC = "HmacSHA256"
private const val TIMEOUT_MS = 30_000
