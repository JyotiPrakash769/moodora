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
    /** Card-sized rendition of the same artwork, where the provider offers one. */
    val posterThumbUrl: String? = null,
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
    /** Longest film or episode that fits the time the person said they have. */
    @SerialName("max_minutes") val maxMinutes: Int? = null,
    @SerialName("hidden_gems") val hiddenGems: Boolean = false,
    val clarification: String? = null,
    val engine: String = "rules",
)

// ---------------------------------------------------------------- VibeAI (mirror backend vibeai/)

@Serializable
data class RecommendRequest(val text: String, val size: Int = 12)

@Serializable
data class Recommendation(
    val title: TitleSummary,
    /** Spoiler-free; "ai" when written by the local model and checked, else built from the profile. */
    val explanation: String,
    val explanationSource: String,
    val feel: List<String> = emptyList(),
    val feelVerified: Boolean = false,
    val saved: Boolean = false,
    /** A title the person enjoyed that feels much like this one. */
    val because: String? = null,
)

@Serializable
data class RecommendResult(
    val sessionId: String? = null,
    val interpretation: MoodInterpretation,
    val items: List<Recommendation> = emptyList(),
    val personalised: Boolean = false,
    val semantic: Boolean = false,
    val note: String? = null,
    /** A short description of the request, for [ExplainRequest]. */
    val want: String? = null,
)

@Serializable
data class TranscribeResponse(val text: String)

@Serializable
data class ExplainRequest(val want: String, val titleIds: List<String>)

@Serializable
data class ExplainResponse(val explanations: Map<String, String> = emptyMap())

@Serializable
data class FeedbackRequest(val titleId: String, val signal: String, val sessionId: String? = null, val undo: Boolean = false)

@Serializable
data class SimilarItem(val title: TitleSummary, val sharedFeel: List<String> = emptyList())

@Serializable
data class SimilarResponse(val items: List<SimilarItem> = emptyList())

@Serializable
data class Gem(val title: TitleSummary, val feel: List<String> = emptyList(), val feelVerified: Boolean = false, val because: String? = null)

@Serializable
data class Gems(val personalised: Boolean = false, val items: List<Gem> = emptyList())

@Serializable
data class FeelsLike(val basedOn: TitleSummary, val items: List<SimilarItem> = emptyList())

@Serializable
data class MoodHistoryEntry(val id: String, val text: String, val createdAt: String, val results: Int = 0)

// ---------------------------------------------------------------- Couple Mode

/** One person in Couple Mode. The name only appears in the explanations sent back; nothing is stored. */
@Serializable
data class Partner(val name: String = "", val text: String)

@Serializable
data class CoupleRequest(val first: Partner, val second: Partner, val size: Int = 12)

/** A pick for two. [suits]: "both", "first" or "second" (whom it leans towards). */
@Serializable
data class CouplePick(
    val title: TitleSummary,
    val explanation: String,
    val explanationSource: String,
    val feel: List<String> = emptyList(),
    val feelVerified: Boolean = false,
    val saved: Boolean = false,
    val suits: String = "both",
    val fitFirst: Double = 0.0,
    val fitSecond: Double = 0.0,
    val because: String? = null,
) {
    fun asRecommendation() = Recommendation(title, explanation, explanationSource, feel, feelVerified, saved, because)
}

@Serializable
data class CoupleResult(
    val first: MoodInterpretation,
    val second: MoodInterpretation? = null,
    val items: List<CouplePick> = emptyList(),
    val personalised: Boolean = false,
    val semantic: Boolean = false,
    val note: String? = null,
    val want: String? = null,
    /** One request was too vague; the question is for that person ("first" or "second"). */
    val clarification: String? = null,
    val clarificationFor: String? = null,
)

/** Discover: a title it found, and why ("title", "alias", "spelling", "words", "person" or "story"). */
@Serializable
data class DiscoverHit(val title: TitleSummary, val match: String, val why: String, val score: Double = 0.0)

@Serializable
data class DiscoverPerson(val name: String, val roles: List<String> = emptyList(), val titles: Long = 0,
                          val knownFor: List<String> = emptyList())

@Serializable
data class Understood(val year: Int? = null, val types: List<String> = emptyList(), val story: Boolean = false)

/** [best] is the title Discover is confident was meant, not repeated in [results]; [correction] the spelling it used. */
@Serializable
data class Discovery(
    val query: String,
    val best: DiscoverHit? = null,
    val results: List<DiscoverHit> = emptyList(),
    val people: List<DiscoverPerson> = emptyList(),
    val correction: String? = null,
    val understood: Understood = Understood(),
)
