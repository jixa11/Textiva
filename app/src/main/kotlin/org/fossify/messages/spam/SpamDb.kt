package org.fossify.messages.spam

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** One message held in the spam folder (never written to the shared SMS store). */
data class SpamMessage(val id: Long, val address: String, val body: String, val date: Long, val reason: String)

/** A user rule. Matches when the sender contains [sender] AND the text contains [keyword]; empty = any. */
data class SpamRule(val id: Long, val allow: Boolean, val sender: String, val keyword: String)

/**
 * Spam folder + user rules. Same schema as the first standalone app (guard.db), so its data can be
 * copied over as-is.
 */
class SpamDb private constructor(context: Context) : SQLiteOpenHelper(context, "guard.db", null, 1) {

    companion object {
        @Volatile
        private var instance: SpamDb? = null

        fun get(context: Context): SpamDb =
            instance ?: synchronized(this) {
                instance ?: SpamDb(context.applicationContext).also { instance = it }
            }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE spam(_id INTEGER PRIMARY KEY, address TEXT, body TEXT, date INTEGER, reason TEXT)")
        db.execSQL("CREATE TABLE rules(_id INTEGER PRIMARY KEY, allow INTEGER, sender TEXT, keyword TEXT)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun addSpam(address: String, body: String, date: Long, reason: String) {
        val values = ContentValues().apply {
            put("address", address)
            put("body", body)
            put("date", date)
            put("reason", reason)
        }
        writableDatabase.insert("spam", null, values)
    }

    fun isAlreadySpam(address: String, body: String, date: Long): Boolean =
        android.database.DatabaseUtils.queryNumEntries(
            readableDatabase, "spam", "address=? AND date=? AND body=?", arrayOf(address, date.toString(), body)
        ) > 0

    fun spam(query: String = ""): List<SpamMessage> {
        val like = "%${query.trim()}%"
        val out = ArrayList<SpamMessage>()
        readableDatabase.rawQuery(
            "SELECT _id, address, body, date, reason FROM spam WHERE address LIKE ? OR body LIKE ? ORDER BY date DESC",
            arrayOf(like, like)
        ).use { c ->
            while (c.moveToNext()) {
                out.add(SpamMessage(c.getLong(0), c.getString(1) ?: "", c.getString(2) ?: "", c.getLong(3), c.getString(4) ?: ""))
            }
        }
        return out
    }

    fun spamCount(): Long = android.database.DatabaseUtils.queryNumEntries(readableDatabase, "spam")

    fun deleteSpam(id: Long) {
        writableDatabase.delete("spam", "_id=?", arrayOf(id.toString()))
    }

    fun deleteAllSpam() {
        writableDatabase.delete("spam", null, null)
    }

    fun rules(): List<SpamRule> {
        val out = ArrayList<SpamRule>()
        readableDatabase.rawQuery("SELECT _id, allow, sender, keyword FROM rules ORDER BY _id DESC", null).use { c ->
            while (c.moveToNext()) {
                out.add(SpamRule(c.getLong(0), c.getInt(1) == 1, c.getString(2) ?: "", c.getString(3) ?: ""))
            }
        }
        return out
    }

    fun addRule(allow: Boolean, sender: String, keyword: String) {
        val values = ContentValues().apply {
            put("allow", if (allow) 1 else 0)
            put("sender", sender.trim())
            put("keyword", keyword.trim())
        }
        writableDatabase.insert("rules", null, values)
        SpamClassifier.invalidateRules()
    }

    fun deleteRule(id: Long) {
        writableDatabase.delete("rules", "_id=?", arrayOf(id.toString()))
        SpamClassifier.invalidateRules()
    }
}
