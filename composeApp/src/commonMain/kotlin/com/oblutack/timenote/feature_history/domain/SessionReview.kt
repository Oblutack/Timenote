package com.oblutack.timenote.feature_history.domain

import kotlinx.serialization.Serializable

/** Whether the person did what they set out to do ("Did you?" on the summary). Stored by name. */
@Serializable
enum class IntentionOutcome(val displayName: String) {
    YES("Yes"), PARTLY("Partly"), NO("No")
}

/** The highest "How did it go?" rating. */
const val MAX_RATING = 5

/** "★★★★☆" for a rating (out of range values are held to 0..[MAX_RATING]). */
fun ratingStars(rating: Int): String {
    val r = rating.coerceIn(0, MAX_RATING)
    return "\u2605".repeat(r) + "\u2606".repeat(MAX_RATING - r)
}

/** Cleans what was typed for storage: trimmed, and nothing at all when it is blank. */
fun String?.orNullIfBlank(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

/** The session's own words about how it went, for exports: "Intention: ... \u2014 Yes", "Rating: ...", "Reflection: ...". */
fun reviewLines(note: Timenote): List<String> = buildList {
    note.intention.orNullIfBlank()?.let { intention ->
        add("Intention: $intention" + (note.intentionOutcome?.let { " \u2014 ${it.displayName}" } ?: ""))
    }
    note.rating?.let { add("Rating: ${ratingStars(it)}") }
    note.reflection.orNullIfBlank()?.let { add("Reflection: $it") }
}
