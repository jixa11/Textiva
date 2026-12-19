package org.fossify.messages.spam

import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.RecyclerView
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.getAlertDialogBuilder
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.setupDialogStuff
import org.fossify.commons.extensions.toast
import org.fossify.commons.extensions.updateTextColors
import org.fossify.commons.extensions.viewBinding
import org.fossify.commons.helpers.NavigationIcon
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.R
import org.fossify.messages.activities.SimpleActivity
import org.fossify.messages.databinding.ActivitySpamRulesBinding
import org.fossify.messages.databinding.DialogSpamRuleBinding
import org.fossify.messages.databinding.ItemSpamBinding

/**
 * Exceptions and custom blocks. Allow rules always win, e.g. sender=Snapp + keyword=تخفیف lets Snapp
 * discounts through while its other ads stay in spam.
 */
class SpamRulesActivity : SimpleActivity() {

    private val binding by viewBinding(ActivitySpamRulesBinding::inflate)
    private val adapter = RulesAdapter { confirmDelete(it) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        setupEdgeToEdge(padBottomImeAndSystem = listOf(binding.spamRulesList))
        setupMaterialScrollListener(scrollingView = binding.spamRulesList, topAppBar = binding.spamRulesAppbar)
        updateTextColors(binding.spamRulesWrapper)
        binding.spamRulesList.adapter = adapter
        binding.spamRulesToolbar.setOnMenuItemClickListener { item ->
            if (item.itemId == R.id.spam_add_rule) {
                addRule()
                true
            } else {
                false
            }
        }
        load()
    }

    override fun onResume() {
        super.onResume()
        setupTopAppBar(binding.spamRulesAppbar, NavigationIcon.Arrow)
    }

    private fun load() {
        ensureBackgroundThread {
            val rules = SpamDb.get(this).rules()
            runOnUiThread {
                adapter.submit(rules)
                binding.spamRulesPlaceholder.beVisibleIf(rules.isEmpty())
            }
        }
    }

    private fun addRule() {
        val dialog = DialogSpamRuleBinding.inflate(layoutInflater)
        dialog.spamRuleAllow.setTextColor(getProperTextColor())
        dialog.spamRuleBlock.setTextColor(getProperTextColor())
        getAlertDialogBuilder()
            .setPositiveButton(org.fossify.commons.R.string.ok, null)
            .setNegativeButton(org.fossify.commons.R.string.cancel, null)
            .apply {
                setupDialogStuff(dialog.root, this, R.string.spam_add_rule) { alert ->
                    alert.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val sender = dialog.spamRuleSender.text?.toString().orEmpty().trim()
                        val keyword = dialog.spamRuleKeyword.text?.toString().orEmpty().trim()
                        if (sender.isNotEmpty() || keyword.isNotEmpty()) {
                            val allow = dialog.spamRuleAllow.isChecked
                            SpamDb.get(this@SpamRulesActivity).addRule(allow, sender, keyword)
                            load()
                            applyToExisting(SpamRule(0, allow, sender, keyword))
                        }
                        alert.dismiss()
                    }
                }
            }
    }

    /**
     * A new rule also covers messages already received: an allow rule offers to bring matching spam
     * back to the inbox, a block rule offers to move matching inbox messages to spam.
     */
    private fun applyToExisting(rule: SpamRule) {
        ensureBackgroundThread {
            val freed = if (rule.allow) SpamActions.findSpamFreedByRule(this, rule) else emptyList()
            val blocked = if (rule.allow) emptyList() else SpamActions.findInboxBlockedByRule(this, rule)
            val count = freed.size + blocked.size
            if (count == 0) return@ensureBackgroundThread
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                val msg = if (rule.allow) R.string.spam_rule_apply_allow else R.string.spam_rule_apply_block
                getAlertDialogBuilder()
                    .setMessage(getString(msg, count))
                    .setPositiveButton(R.string.spam_move) { _, _ ->
                        ensureBackgroundThread {
                            val moved = if (rule.allow) SpamActions.restoreAll(this, freed) else SpamActions.moveOldAds(this, blocked)
                            runOnUiThread { toast(getString(R.string.spam_moved, moved)) }
                        }
                    }
                    .setNegativeButton(org.fossify.commons.R.string.cancel, null)
                    .show()
            }
        }
    }

    private fun confirmDelete(rule: SpamRule) {
        getAlertDialogBuilder()
            .setMessage(R.string.spam_rule_delete_confirm)
            .setPositiveButton(R.string.spam_delete) { _, _ ->
                SpamDb.get(this).deleteRule(rule.id)
                load()
            }
            .setNegativeButton(org.fossify.commons.R.string.cancel, null)
            .show()
    }

    private class RulesAdapter(val onClick: (SpamRule) -> Unit) : RecyclerView.Adapter<RulesAdapter.Holder>() {
        private var items: List<SpamRule> = emptyList()

        fun submit(list: List<SpamRule>) {
            items = list
            @Suppress("NotifyDataSetChanged")
            notifyDataSetChanged()
        }

        class Holder(val b: ItemSpamBinding) : RecyclerView.ViewHolder(b.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(ItemSpamBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun getItemCount() = items.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val r = items[position]
            val ctx = holder.b.root.context
            ctx.updateTextColors(holder.b.root)
            holder.b.spamItemTitle.setText(if (r.allow) R.string.spam_rule_allow else R.string.spam_rule_block)
            holder.b.spamItemBody.text = ctx.getString(
                R.string.spam_rule_detail,
                r.sender.ifEmpty { ctx.getString(R.string.spam_rule_any_sender) },
                r.keyword.ifEmpty { ctx.getString(R.string.spam_rule_any_text) }
            )
            holder.b.spamItemMeta.text = ""
            holder.b.root.setOnClickListener { onClick(r) }
        }
    }
}
