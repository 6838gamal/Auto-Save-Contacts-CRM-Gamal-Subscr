package gamalsolutions.gamalprojects.autosavecontactscrm

import android.app.Application
import gamalsolutions.gamalprojects.autosavecontactscrm.notifications.NotificationHelper
import gamalsolutions.gamalprojects.autosavecontactscrm.services.SubscriptionRefreshJobService

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createNotificationChannels(this)
        SubscriptionRefreshJobService.schedule(this)
    }
}
