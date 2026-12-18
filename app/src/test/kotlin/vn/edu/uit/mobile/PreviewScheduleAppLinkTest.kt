package vn.edu.uit.mobile

import android.content.Intent
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import vn.edu.uit.mobile.widgets.PreviewScheduleAppLink
import vn.edu.uit.mobile.widgets.WidgetRoute

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class PreviewScheduleAppLinkTest {
    private val host = "example.org"
    private val schedule = "https://$host/se114/schedule/"

    @Test fun acceptsTheConfiguredScheduleLinkWithAValidCalendarDate() {
        assertEquals(WidgetRoute("schedule", "2028-02-29"), read("$schedule?date=2028-02-29"))
        assertEquals(
            WidgetRoute("schedule", "2026-11-26"),
            read("http://$host/se114/schedule/?date=2026-11-26")
        )
    }

    @Test fun rejectsOutOfScopeLinksAndMalformedDates() {
        val invalidLinks = listOf(
            schedule,
            "$schedule?date=2026-02-29",
            "$schedule?date=2026-1-01",
            "$schedule?date=2026-11-25&date=2026-11-26",
            "https://suffix.$host/se114/schedule/?date=2026-11-25",
            "https://user@$host/se114/schedule/?date=2026-11-25",
            "https://$host:444/se114/schedule/?date=2026-11-25",
            "https://$host/se114/schedule?date=2026-11-25",
            "https://$host/se114/profile/?date=2026-11-25"
        )
        invalidLinks.forEach { url -> assertNull(url, read(url)) }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("$schedule?date=2026-11-25"))
        assertNull(PreviewScheduleAppLink.read(intent, ""))
        assertNull(PreviewScheduleAppLink.read(intent.setAction(Intent.ACTION_SEND), host))
    }

    private fun read(url: String) =
        PreviewScheduleAppLink.read(Intent(Intent.ACTION_VIEW, Uri.parse(url)), host)
}
