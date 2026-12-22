package com.oblutack.timenote.feature_history.domain

/** The highest "How did it go?" rating. */
const val MAX_RATING = 5

/** How the session went, for exports: "Rating: 4 of 5". Empty without a rating. */
fun reviewLines(note: Timenote): List<String> =
    listOfNotNull(note.rating?.let { "Rating: ${it.coerceIn(0, MAX_RATING)} of $MAX_RATING" })
