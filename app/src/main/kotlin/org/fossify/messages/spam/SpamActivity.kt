package org.fossify.messages.spam

import android.content.Intent
import android.os.Bundle
import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.RecyclerView
import org.fossify.commons.extensions.adjustAlpha
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.getContrastColor
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.getAlertDialogBuilder
import org.fossify.commons.extensions.toast
import org.fossify.commons.extensions.updateTextColors
import org.fossify.commons.extensions.viewBinding
import org.fossify.commons.helpers.NavigationIcon
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.R
import org.fossify.messages.activities.SimpleActivity
import org.fossify.messages.databinding.ActivitySpamBinding
import org.fossify.messages.databinding.ItemSpamBinding

/** The spam folder: search, restore, always-allow a sender, delete, and clean up old ads. */
class SpamActivity : SimpleActivity() {

    private val binding by viewBinding(ActivitySpamBinding::inflate)
    private val adapter = SpamAdapter { open(it) }
    private var category = SpamCategory.ALL

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        setupEdgeToEdge(padBottomImeAndSystem = listOf(binding.spamList))
        setupMaterialScrollListener(scrollingView = binding.spamList, topAppBar = binding.spamAppbar)
        updateTextColors(binding.spamWrapper)
        binding.spamList.adapter = adapter
        binding.spamSearch.doAfterTextChanged { load() }
        binding.spamToolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.spam_rules -> startActivity(Intent(this, SpamRulesActivity::class.java)).let { true }
                R.id.spam_clean_old -> cleanOldAds().let { true }
                R.id.spam_delete_all -> deleteAll().let { true }
                else -> false
            }
        }
    }

    override fun onResume() {
        super.onResume()
        setupTopAppBar(binding.spamAppbar, NavigationIcon.Arrow)
        load()
    }

    private fun load() {
        val query = binding.spamSearch.text?.toString().orEmpty()
        ensureBackgroundThread {
            val db = SpamDb.get(this)
            val all = db.spam(query).map { it to SpamCategory.of(it.address, it.body) }
            val counts = all.groupingBy { it.second }.eachCount()
            val items = all.filter { category == SpamCategory.ALL || it.second == category }.map { it.first }
            val total = db.spamCount()
            runOnUiThread {
                binding.spamToolbar.title = getString(R.string.spam_folder_count, total.toInt())
                showCategories(all.size, counts)
                adapter.submit(items)
                binding.spamPlaceholder.beVisibleIf(items.isEmpty())
            }
        }
    }

    /** One rounded button per category with its count; the chosen one is filled with the theme color. */
    private fun showCategories(all: Int, counts: Map<SpamCategory, Int>) {
        val row = binding.spamCategories
        row.removeAllViews()
        val primary = getProperPrimaryColor()
        val text = getProperTextColor()
        val dp = resources.displayMetrics.density
        for (cat in SpamCategory.entries) {
            val n = if (cat == SpamCategory.ALL) all else counts[cat] ?: 0
            if (n == 0 && cat != SpamCategory.ALL && cat != category) continue
            val selected = cat == category
            val pill = android.widget.TextView(this).apply {
                this.text = getString(cat.label) + "  " + n
                textSize = 14f
                setPadding((14 * dp).toInt(), (7 * dp).toInt(), (14 * dp).toInt(), (7 * dp).toInt())
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 50 * dp
                    if (selected) setColor(primary) else setStroke((1 * dp).toInt(), text.adjustAlpha(0.35f))
                }
                setTextColor(if (selected) primary.getContrastColor() else text)
                setOnClickListener {
                    category = cat
                    load()
                }
            }
            row.addView(pill, android.widget.LinearLayout.LayoutParams(-2, -2).apply { marginEnd = (8 * dp).toInt() })
        }
    }

    private fun open(message: SpamMessage) {
        getAlertDialogBuilder()
            .setTitle(message.address)
            .setMessage(message.body)
            .setPositiveButton(R.string.spam_restore) { _, _ ->
                ensureBackgroundThread {
                    SpamActions.restore(this, message)
                    toast(R.string.spam_restored)
                    load()
                }
            }
            .setNeutralButton(R.string.spam_always_allow) { _, _ ->
                ensureBackgroundThread {
                    SpamDb.get(this).addRule(allow = true, sender = message.address, keyword = "")
                    SpamDb.get(this).spam().filter { it.address == message.address }
                        .forEach { SpamActions.restore(this, it) }
                    toast(getString(R.string.spam_sender_allowed, message.address))
                    load()
                }
            }
            .setNegativeButton(R.string.spam_delete) { _, _ ->
                ensureBackgroundThread {
                    SpamDb.get(this).deleteSpam(message.id)
                    load()
                }
            }
            .show()
    }

    private fun cleanOldAds() {
        toast(R.string.spam_scanning)
        ensureBackgroundThread {
            val found = SpamActions.findOldAds(this)
            runOnUiThread {
                if (found.isEmpty()) {
                    toast(R.string.spam_clean_none)
                    return@runOnUiThread
                }
                getAlertDialogBuilder()
                    .setMessage(getString(R.string.spam_clean_confirm, found.size))
                    .setPositiveButton(R.string.spam_move) { _, _ ->
                        ensureBackgroundThread {
                            val moved = SpamActions.moveOldAds(this, found)
                            toast(getString(R.string.spam_moved, moved))
                            load()
                        }
                    }
                    .setNegativeButton(org.fossify.commons.R.string.cancel, null)
                    .show()
            }
        }
    }

    private fun deleteAll() {
        val count = SpamDb.get(this).spamCount().toInt()
        if (count == 0) return
        getAlertDialogBuilder()
            .setMessage(getString(R.string.spam_delete_all_confirm, count))
            .setPositiveButton(R.string.spam_delete) { _, _ ->
                ensureBackgroundThread {
                    SpamDb.get(this).deleteAllSpam()
                    load()
                }
            }
            .setNegativeButton(org.fossify.commons.R.string.cancel, null)
            .show()
    }

    private class SpamAdapter(val onClick: (SpamMessage) -> Unit) : RecyclerView.Adapter<SpamAdapter.Holder>() {
        private var items: List<SpamMessage> = emptyList()

        fun submit(list: List<SpamMessage>) {
            items = list
            @Suppress("NotifyDataSetChanged")
            notifyDataSetChanged()
        }

        class Holder(val b: ItemSpamBinding) : RecyclerView.ViewHolder(b.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(ItemSpamBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun getItemCount() = items.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val m = items[position]
            holder.b.root.context.updateTextColors(holder.b.root)
            holder.b.spamItemTitle.text = m.address
            holder.b.spamItemBody.text = m.body
            holder.b.spamItemMeta.text = DateUtils.getRelativeTimeSpanString(
                m.date, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE
            ).toString() + "  ·  " + reasonText(holder.b.root.context, m.reason)
            holder.b.root.setOnClickListener { onClick(m) }
        }
    }
}

/** Reasons are stored in Persian (shared with the old app); show them in the current language. */
private fun reasonText(c: android.content.Context, reason: String) = when (reason) {
    SpamClassifier.REASON_RULE -> c.getString(org.fossify.messages.R.string.spam_reason_rule)
    SpamClassifier.REASON_OPTOUT -> c.getString(org.fossify.messages.R.string.spam_reason_optout)
    SpamClassifier.REASON_KEYWORDS -> c.getString(org.fossify.messages.R.string.spam_reason_keywords)
    else -> reason
}
