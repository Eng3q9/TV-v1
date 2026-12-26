package com.custom.gtvlauncher

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object TmdbClient {

    suspend fun fetchTrending(apiKey: String): List<MediaItem> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext emptyList()
        val endpoint =
            "https://api.themoviedb.org/3/trending/all/week?api_key=$apiKey&language=ar-SA"
        try {
            val conn = URL(endpoint).openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.requestMethod = "GET"
            if (conn.responseCode != 200) return@withContext emptyList()

            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val arr = json.optJSONArray("results") ?: return@withContext emptyList()
            val list = mutableListOf<MediaItem>()

            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val mediaType = obj.optString("media_type", "movie")
                if (mediaType != "movie" && mediaType != "tv") continue

                val title = obj.optString("title").ifBlank { obj.optString("name") }
                    .ifBlank { obj.optString("original_title") }
                if (title.isBlank()) continue

                val overview = obj.optString("overview").ifBlank {
                    "عمل رائج هذا الأسبوع — اضغط لمشاهدة الإعلان التشويقي على YouTube"
                }
                val rating = obj.optDouble("vote_average", 0.0)
                val dateRaw = obj.optString("release_date").ifBlank { obj.optString("first_air_date") }
                val year = if (dateRaw.length >= 4) dateRaw.substring(0, 4) else ""
                val posterPath = obj.optString("poster_path")
                val backdropPath = obj.optString("backdrop_path")

                val posterUrl = if (posterPath.isNotBlank() && posterPath != "null")
                    "https://image.tmdb.org/t/p/w342$posterPath" else ""
                val backdropUrl = if (backdropPath.isNotBlank() && backdropPath != "null")
                    "https://image.tmdb.org/t/p/w780$backdropPath" else posterUrl

                list.add(
                    MediaItem(
                        id = obj.optInt("id"),
                        title = title,
                        overview = overview,
                        rating = rating,
                        year = year,
                        posterUrl = posterUrl,
                        backdropUrl = backdropUrl,
                        mediaType = mediaType
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }
}
