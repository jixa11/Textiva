package org.fossify.messages.spam

import android.content.Context
import android.provider.Telephony.Sms
import org.fossify.messages.extensions.conversationsDB
import org.fossify.messages.extensions.getConversations
import org.fossify.messages.extensions.getThreadId
import org.fossify.messages.extensions.insertNewSMS
import org.fossify.messages.extensions.insertOrUpdateConversation
import org.fossify.messages.extensions.messagesDB
import org.fossify.messages.helpers.refreshConversations
import org.fossify.messages.helpers.refreshMessages

/** Moving messages between the shared SMS store (what every SMS app sees) and the spam folder. */
object SpamActions {

    /** Puts a spam-folder message back into the normal inbox and removes it from the folder. */
    fun restore(context: Context, message: SpamMessage, refresh: Boolean = true) {
        val threadId = context.getThreadId(message.address)
        context.insertNewSMS(
            address = message.address,
            subject = "",
            body = message.body,
            date = message.date,
            read = 1,
            threadId = threadId,
            type = Sms.MESSAGE_TYPE_INBOX,
            subscriptionId = -1
        )
        context.getConversations(threadId).firstOrNull()?.let { runCatching { context.insertOrUpdateConversation(it) } }
        SpamDb.get(context).deleteSpam(message.id)
        if (refresh) refreshConversations()
    }

    fun restoreAll(context: Context, messages: List<SpamMessage>): Int {
        messages.forEach { restore(context, it, refresh = false) }
        refreshMessages()
        refreshConversations()
        return messages.size
    }

    /** Spam-folder messages a new allow rule now lets through. */
    fun findSpamFreedByRule(context: Context, rule: SpamRule): List<SpamMessage> =
        SpamDb.get(context).spam().filter {
            SpamClassifier.ruleMatches(rule.sender, rule.keyword, it.address, it.body) &&
                SpamClassifier.check(context, it.address, it.body) == null
        }

    /** Inbox messages a new block rule now sends to spam. */
    fun findInboxBlockedByRule(context: Context, rule: SpamRule): List<Found> =
        findInbox(context) { address, body -> SpamClassifier.ruleMatches(rule.sender, rule.keyword, address, body) }

    /** Ads already in the inbox: (sms _id, thread_id, address, body, date, reason). */
    data class Found(val id: Long, val threadId: Long, val address: String, val body: String, val date: Long, val reason: String)

    fun findOldAds(context: Context): List<Found> = findInbox(context) { _, _ -> true }

    private fun findInbox(context: Context, filter: (String, String) -> Boolean): List<Found> {
        val out = ArrayList<Found>()
        context.contentResolver.query(
            Sms.Inbox.CONTENT_URI,
            arrayOf(Sms._ID, Sms.THREAD_ID, Sms.ADDRESS, Sms.BODY, Sms.DATE),
            null, null, null
        )?.use { c ->
            while (c.moveToNext()) {
                val address = c.getString(2).orEmpty()
                val body = c.getString(3).orEmpty()
                if (!filter(address, body)) continue
                val reason = SpamClassifier.check(context, address, body) ?: continue
                out.add(Found(c.getLong(0), c.getLong(1), address, body, c.getLong(4), reason))
            }
        }
        return out
    }

    /**
     * Copies each ad into the spam folder first, then deletes it from the shared store, in chunks.
     * Safe to re-run after an interruption: already-copied messages are not duplicated.
     */
    fun moveOldAds(context: Context, found: List<Found>, onProgress: (Int) -> Unit = {}): Int {
        val db = SpamDb.get(context)
        var moved = 0
        found.chunked(400).forEach { chunk ->
            val w = db.writableDatabase
            w.beginTransaction()
            try {
                chunk.forEach { if (!db.isAlreadySpam(it.address, it.body, it.date)) db.addSpam(it.address, it.body, it.date, it.reason) }
                w.setTransactionSuccessful()
            } finally {
                w.endTransaction()
            }
            val ids = chunk.joinToString(",") { it.id.toString() }
            moved += context.contentResolver.delete(Sms.CONTENT_URI, "${Sms._ID} IN ($ids)", null)
            chunk.forEach { runCatching { context.messagesDB.delete(it.id) } }
            onProgress(moved)
        }
        // Refresh the cached conversation list: drop threads that are now empty, update the rest.
        found.map { it.threadId }.toSet().forEach { threadId ->
            val conv = context.getConversations(threadId).firstOrNull()
            if (conv == null) {
                runCatching { context.conversationsDB.deleteThreadId(threadId) }
            } else {
                runCatching { context.insertOrUpdateConversation(conv) }
            }
        }
        refreshMessages()
        refreshConversations()
        return moved
    }
}
