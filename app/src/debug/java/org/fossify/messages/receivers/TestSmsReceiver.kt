package org.fossify.messages.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.fossify.messages.spam.SpamActions
import org.fossify.messages.spam.SpamDb

/**
 * DEBUG BUILDS ONLY (lives in src/debug). Feeds a fake incoming SMS through the same path as a real one:
 *   adb shell am broadcast -n org.fossify.messages.debug/org.fossify.messages.receivers.TestSmsReceiver \
 *       --es address X --es body Y
 * Extras for setup/cleanup: rule_sender/rule_keyword/rule_allow, cleanup=<marker>, move_old_ads=true|false.
 */
class TestSmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val pending = goAsync()
        Thread {
            // Only the PendingResult may be touched off the main thread.
            val result = try {
                handle(app, intent)
            } catch (e: Exception) {
                "ERROR ${e.javaClass.simpleName}: ${e.message}"
            }
            pending.resultData = result
            pending.finish()
        }.start()
    }

    private fun handle(app: Context, i: Intent): String {
        if (i.hasExtra("rule_sender")) {
            SpamDb.get(app).addRule(i.getBooleanExtra("rule_allow", true), i.getStringExtra("rule_sender").orEmpty(),
                i.getStringExtra("rule_keyword").orEmpty())
            return "RULE"
        }
        if (i.hasExtra("cleanup")) {
            val mark = "%" + i.getStringExtra("cleanup") + "%"
            val sms = app.contentResolver.delete(android.provider.Telephony.Sms.CONTENT_URI, "body LIKE ?", arrayOf(mark))
            val spam = SpamDb.get(app).writableDatabase.delete("spam", "body LIKE ?", arrayOf(mark))
            var rules = 0
            i.getStringArrayExtra("rule_senders")?.forEach {
                rules += SpamDb.get(app).writableDatabase.delete("rules", "sender=?", arrayOf(it))
            }
            org.fossify.messages.spam.SpamClassifier.invalidateRules()
            return "CLEAN sms=$sms spam=$spam rules=$rules"
        }
        if (i.hasExtra("move_old_ads")) {
            val found = SpamActions.findOldAds(app)
            val moved = if (i.getBooleanExtra("move_old_ads", false)) SpamActions.moveOldAds(app, found) else 0
            return "OLD found=${found.size} moved=$moved\n" +
                found.joinToString("\n") { "${it.address} | ${it.reason} | ${it.body.take(50).replace('\n', ' ')}" }
        }
        val address = i.getStringExtra("address") ?: return "NO_ADDRESS"
        val body = i.getStringExtra("body") ?: return "NO_BODY"
        return SmsReceiver().process(app, address, "", body, 0, -1)
    }
}
