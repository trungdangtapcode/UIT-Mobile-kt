package vn.edu.uit.mobile.widgets

import android.content.Intent
import kotlinx.datetime.LocalDate

internal object PreviewScheduleAppLink {
    private val datePattern = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")

    fun read(intent: Intent?, host: String): WidgetRoute? {
        if (host.isEmpty() || intent?.action != Intent.ACTION_VIEW) return null
        val uri = intent.data ?: return null
        // Both web schemes resolve to the same local route without a network request.
        if (uri.scheme != "https" && uri.scheme != "http") return null
        if (uri.encodedAuthority != host || uri.encodedPath != "/se114/schedule/") return null
        val date = uri.getQueryParameters("date").singleOrNull() ?: return null
        if (!datePattern.matches(date) || runCatching { LocalDate.parse(date) }.isFailure) return null
        return WidgetRoute("schedule", date)
    }
}
