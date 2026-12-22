package com.oblutack.timenote.core

import com.oblutack.timenote.feature_timer.domain.SessionTemplate

private const val START_TEMPLATE_PREFIX = "start_template:"

/** What the app is asked to open when a button of the Templates widget is tapped: the timer, started from template [id]. */
fun startTemplateRoute(id: String): String = START_TEMPLATE_PREFIX + id

/** The template id inside a start-template route, or null when [route] is something else. */
fun startedTemplateId(route: String?): String? =
    route?.takeIf { it.startsWith(START_TEMPLATE_PREFIX) }?.removePrefix(START_TEMPLATE_PREFIX)?.takeIf { it.isNotBlank() }

/** One button of the Templates widget. */
data class TemplateButton(val id: String, val label: String)

/** The first [limit] templates (in the order they were made) as buttons, labelled with the template's name. */
fun templateButtons(templates: List<SessionTemplate>, limit: Int): List<TemplateButton> =
    templates.take(limit).map { t ->
        TemplateButton(t.id, t.name.trim().ifBlank { t.title.trim() }.ifBlank { "Template" })
    }
