package org.fossify.messages

import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import org.fossify.commons.FossifyApp
import org.fossify.commons.extensions.hasPermission
import org.fossify.commons.helpers.PERMISSION_READ_CONTACTS
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.extensions.rescheduleAllScheduledMessages
import org.fossify.messages.helpers.MessagingCache

class App : FossifyApp() {
    override val isAppLockFeatureAvailable = true

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        org.fossify.messages.spam.AppPrefs.applyToResources(this)
    }

    override fun onCreate() {
        super.onCreate()
        // Notifications and receivers use the app context, so give it the chosen language too.
        org.fossify.messages.spam.AppPrefs.applyToResources(this)
        // Every AppCompat screen (ours and the shared Fossify library's) follows this.
        val code = org.fossify.messages.spam.AppPrefs.lang(this)
        androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(
            if (code.isEmpty()) androidx.core.os.LocaleListCompat.getEmptyLocaleList()
            else androidx.core.os.LocaleListCompat.forLanguageTags(code)
        )
        if (hasPermission(PERMISSION_READ_CONTACTS)) {
            listOf(
                ContactsContract.Contacts.CONTENT_URI,
                ContactsContract.Data.CONTENT_URI,
                ContactsContract.DisplayPhoto.CONTENT_URI
            ).forEach {
                try {
                    contentResolver.registerContentObserver(it, true, contactsObserver)
                } catch (_: Exception) {
                }
            }
        }

        ensureBackgroundThread {
            rescheduleAllScheduledMessages()
        }
    }

    private val contactsObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            MessagingCache.namePhoto.evictAll()
            MessagingCache.participantsCache.evictAll()
        }
    }
}
