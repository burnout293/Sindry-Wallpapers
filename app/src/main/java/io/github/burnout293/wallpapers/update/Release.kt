package io.github.burnout293.wallpapers.update

import org.json.JSONException
import org.json.JSONObject

/** A version published on GitHub, with the one file that matters. */
data class Release(val version: String, val notes: String, val address: String, val size: Long, val sha256: String?) {
    fun toJson(): String = JSONObject().put("version", version).put("notes", notes).put("address", address).put("size", size).put("sha256", sha256 ?: JSONObject.NULL).toString()

    companion object {
        fun fromJson(text: String): Release? = try {
            JSONObject(text).run { Release(getString("version"), getString("notes"), getString("address"), getLong("size"), text("sha256")) }
        } catch (_: JSONException) {
            null
        }

        /**
         * Reads what GitHub answers for the latest release. Null when it holds no file of the expected name,
         * or no version made of numbers. Throws [JSONException] when it is not an answer of GitHub.
         */
        fun read(answer: String, fileName: (String) -> String): Release? {
            val json = JSONObject(answer)
            val version = json.getString("tag_name").removePrefix("v")
            if (numbers(version) == null) return null
            val files = json.getJSONArray("assets")
            val file = (0 until files.length()).map(files::getJSONObject).find { it.getString("name") == fileName(version) } ?: return null
            val digest = file.text("digest")
            return Release(version, json.text("body").orEmpty().trim(), file.getString("browser_download_url"), file.getLong("size"), digest?.substringAfter("sha256:", "")?.ifEmpty { null })
        }

        /** Whether [version] comes after [current]: 0.10.0 is newer than 0.9.0. */
        fun newer(version: String, current: String): Boolean {
            val a = numbers(version) ?: return false
            val b = numbers(current) ?: return false
            for (i in 0 until maxOf(a.size, b.size)) {
                val order = a.getOrElse(i) { 0 }.compareTo(b.getOrElse(i) { 0 })
                if (order != 0) return order > 0
            }
            return false
        }

        private fun numbers(version: String): List<Int>? = version.split('.').map { it.toIntOrNull()?.takeIf { n -> n >= 0 } ?: return null }

        private fun JSONObject.text(key: String): String? = if (isNull(key)) null else getString(key)
    }
}
