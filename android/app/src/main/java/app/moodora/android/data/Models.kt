package app.moodora.android.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Network models — mirror backend CatalogDtos.java. */
@Serializable
data class TitleSummary(
    val id: String,
    val type: String,
    val title: String,
    val originalTitle: String,
    val year: Int? = null,
    val country: String? = null,
    val language: String? = null,
    val genres: List<String> = emptyList(),
    val runtimeMinutes: Int? = null,
    val episodeCount: Int? = null,
    val posterUrl: String? = null,
    val endingTone: String? = null,
)

@Serializable
data class EmotionalProfile(
    val scores: Map<String, Int>,
    val endingTone: String? = null,
    val verified: Boolean,
    val method: String,
    val taxonomyVersion: String,
)

@Serializable
data class Source(val name: String, val licence: String, val url: String? = null, val attribution: String? = null)

@Serializable
data class Credit(val name: String, val role: String)

@Serializable
data class TitleDetail(
    val summary: TitleSummary,
    val synopsis: String? = null,
    val aliases: List<String> = emptyList(),
    val backdropUrl: String? = null,
    val episodeMinutes: Int? = null,
    val people: List<Credit> = emptyList(),
    val emotionalProfile: EmotionalProfile? = null,
    val sources: List<Source> = emptyList(),
)

@Serializable
data class Facet(val code: String, val name: String, val count: Long)

@Serializable
data class Facets(
    val types: List<Facet> = emptyList(),
    val countries: List<Facet> = emptyList(),
    val languages: List<Facet> = emptyList(),
    val genres: List<Facet> = emptyList(),
    val minYear: Int? = null,
    val maxYear: Int? = null,
)

@Serializable
data class Page<T>(val items: List<T>, val page: Int, val size: Int, val total: Long)

@Serializable
data class MoodRequest(val text: String)

@Serializable
data class MoodInterpretation(
    @SerialName("current_mood") val currentMood: String? = null,
    @SerialName("desired_mood") val desiredMood: String? = null,
    @SerialName("content_type") val contentType: String = "any",
    val genres: List<String> = emptyList(),
    val countries: List<String> = emptyList(),
    val languages: List<String> = emptyList(),
    val intensity: String? = null,
    val ending: String = "any",
    val avoid: List<String> = emptyList(),
    val clarification: String? = null,
    val engine: String = "rules",
)
