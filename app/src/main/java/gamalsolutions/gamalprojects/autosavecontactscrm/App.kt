package gamalsolutions.gamalprojects.autosavecontactscrm

import android.app.Application
import gamalsolutions.gamalprojects.autosavecontactscrm.notifications.NotificationHelper

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createNotificationChannels(this)
    }
}
