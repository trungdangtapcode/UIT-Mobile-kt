package vn.edu.uit.mobile

import android.app.Application
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import vn.edu.uit.mobile.data.*
import vn.edu.uit.mobile.widgets.WidgetRuntime

class UitApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        vn.edu.uit.mobile.schedule.TimetableImageShares.cleanup(this)
        vn.edu.uit.mobile.schedule.CalendarFileShares.cleanup(this)
        startKoin {
            androidContext(this@UitApplication)
            modules(workspaceModule())
        }
        UitSyncWorker.schedule(this)
        vn.edu.uit.mobile.data.AnnouncementSyncWorker.schedule(this)
        WidgetRuntime.observe(this)
    }
}
