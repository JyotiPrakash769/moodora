package app.moodora.android.data

import kotlinx.serialization.Serializable

/** Network models — mirror backend AccountDtos.java and LibraryDtos.java. */
@Serializable
data class Me(val id: String, val username: String, val displayName: String? = null, val createdAt: String)

@Serializable
data class AuthResponse(val token: String, val expiresAt: String, val user: Me)

@Serializable
data class RegisterRequest(val username: String, val password: String, val displayName: String?, val client: String = "android")

@Serializable
data class LoginRequest(val username: String, val password: String, val client: String = "android")

@Serializable
data class UpdateMe(val displayName: String)

@Serializable
data class ChangePassword(val currentPassword: String, val newPassword: String)

@Serializable
data class PasswordOnly(val password: String)

@Serializable
data class UserPreferences(
    val personalisationEnabled: Boolean = true,
    val saveMoodHistory: Boolean = false,
    val preferredLanguages: List<String> = emptyList(),
    val favouriteCountries: List<String> = emptyList(),
    val favouriteGenres: List<String> = emptyList(),
    val endingPreference: String? = null,
    val region: String? = null,
    val reducedMotion: Boolean = false,
)

@Serializable
data class DeviceSession(val client: String? = null, val createdAt: String, val lastUsedAt: String, val current: Boolean)

@Serializable
data class ForYou(val personalised: Boolean, val because: List<String> = emptyList(), val items: List<TitleSummary> = emptyList())

@Serializable
data class Cleared(val deleted: Int)

@Serializable
data class ListInfo(val id: String, val name: String, val isDefault: Boolean, val count: Int)

@Serializable
data class ListItem(val title: TitleSummary, val addedAt: String, val watched: Boolean, val rating: Int? = null, val note: String? = null)

@Serializable
data class ListView(val list: ListInfo, val lists: List<ListInfo>, val items: List<ListItem>)

/** [rating] is 1–10, shown as five stars with halves. */
@Serializable
data class TitleState(
    val inWatchlist: Boolean,
    val lists: List<String> = emptyList(),
    val watched: Boolean,
    val watchedAt: String? = null,
    val rating: Int? = null,
    val note: String? = null,
)

@Serializable
data class WatchedItem(val title: TitleSummary, val watchedAt: String, val rating: Int? = null)

@Serializable
data class AddRequest(val titleId: String, val listId: String? = null)

@Serializable
data class ListName(val name: String)

@Serializable
data class RatingBody(val rating: Int)

@Serializable
data class NoteBody(val note: String)

/** What MOODORA has learned from the person's reactions, in words (GET /users/me/taste). */
@Serializable
data class Taste(
    val personalisation: Boolean = true,
    val stage: String = "",
    val titles: Int = 0,
    val enjoys: List<String> = emptyList(),
    val avoids: List<String> = emptyList(),
    val genres: List<String> = emptyList(),
    val fewerGenres: List<String> = emptyList(),
    val languages: List<String> = emptyList(),
    val countries: List<String> = emptyList(),
    val since: String? = null,
)
