package org.fossify.messages.spam

import android.content.Context

/**
 * Decides whether an SMS is an ad. Tuned on a real Iranian inbox (27k messages):
 * - OTP / bank / bill / order-status / package-status messages are never spam.
 * - "لغو11" (the mandatory opt-out line) marks almost every ad.
 * - Operator ads (MCI ...) have no opt-out, so two or more promo keywords catch them.
 * - Personal mobile numbers are spam only with a numbered opt-out ("لغو11"), never for a plain "لغو".
 * User rules run first; an allow rule beats a block rule.
 */
object SpamClassifier {

    const val REASON_RULE = "قانون شما"
    const val REASON_OPTOUT = "لغو۱۱"
    const val REASON_KEYWORDS = "کلمات تبلیغاتی"

    private val IMPORTANT = Regex(
        "کد (تایید|تأیید|ورود|فعال|یکبار)|(?<![آ-ی])رمز|code|otp|برداشت|واریز|مانده|انتقال|صورت ?حساب" +
            "|مهلت پرداخت|پرداخت شما|به پایان رسید|تمام شد|مصرف شده|سقف مجاز|در دسترس|ورود به" +
            "|پستچی|مرسوله|نوبت شما" +
            "|سفارش ?شما|سفارشتون|سفارشتان|شماره سفارش|شناسه سفارش|درخواست شما|پذیرش شد|با موفقیت" +
            "|کارکرد|(بسته|سرویس)[^.]{0,60}(فعال|غیرفعال) ?ش|تحویل گرفت|به شهر مقصد|معرفی شده" +
            "|تماس بی ?پاسخ|تمام می ?شود|ارسال نشد|مالک دستگاه|(?<!طرف )قرارداد|قطع میان ?دوره"
    )
    /** Operator add-on ads that are never a notice, unless the text also carries a real notice. */
    private val AD_ALWAYS = Regex("آیا می ?دانستید|امضای تماس|آوای انتظار|آواهای انتظار|دستیار تماس")
    private val OPTOUT_ANY = Regex("لغو|انصراف ?[0-9]+")
    private val OPTOUT_NUM = Regex("(لغو|انصراف) ?[0-9]+")
    private val PROMO = Regex(
        "تخفیف|رایگان|جایزه|قرعه|هدیه|فرصت|پیشنهاد|جشنواره|فروش ویژه|خرید|سفارش|بسته|امتیاز|وام" +
            "|برنده|شانس|بیمه کن|اپلیکیشن|معرفی کن|گیگ|فعال ?سازی|کد ?دستوری|https?://|zbl\\.io|%|٪"
    )
    private val PERSONAL = Regex("(\\+98|0098|0)?9[0-9]{9}")

    /** Cached rules as (allow, sender lowercased, keyword normalized). */
    @Volatile
    private var rulesCache: List<Triple<Boolean, String, String>>? = null

    fun invalidateRules() {
        rulesCache = null
    }

    fun norm(s: String?): String {
        if (s == null) return ""
        val b = StringBuilder(s.length)
        for (ch in s) {
            b.append(
                when (ch) {
                    in '۰'..'۹' -> '0' + (ch - '۰')
                    in '٠'..'٩' -> '0' + (ch - '٠')
                    'ي', 'ى' -> 'ی'
                    'ك' -> 'ک'
                    '‌' -> ' '
                    else -> ch
                }
            )
        }
        return b.toString().lowercase()
    }

    fun isPersonal(address: String?): Boolean = address != null && PERSONAL.matches(address.replace(" ", ""))

    private fun rules(context: Context): List<Triple<Boolean, String, String>> =
        rulesCache ?: SpamDb.get(context).rules()
            .map { Triple(it.allow, it.sender.lowercase(), norm(it.keyword)) }
            .also { rulesCache = it }

    /** Same matching as [check] uses for user rules: sender contains [sender] AND text contains [keyword]. */
    fun ruleMatches(sender: String, keyword: String, address: String?, body: String?): Boolean {
        val s = sender.trim().lowercase()
        val k = norm(keyword.trim())
        return (s.isEmpty() || address.orEmpty().lowercase().contains(s)) && (k.isEmpty() || norm(body).contains(k))
    }

    /** @return null when the message is fine, otherwise a short reason it was treated as spam. */
    fun check(context: Context, address: String?, body: String?): String? {
        val b = norm(body)
        val a = address.orEmpty().lowercase()

        var blocked = false
        for ((allow, sender, keyword) in rules(context)) {
            val senderOk = sender.isEmpty() || a.contains(sender)
            val keywordOk = keyword.isEmpty() || b.contains(keyword)
            if (senderOk && keywordOk) {
                if (allow) return null
                blocked = true
            }
        }
        if (blocked) return REASON_RULE

        if (!isPersonal(address) && AD_ALWAYS.containsMatchIn(b)) {
            val notice = IMPORTANT.findAll(b).any { it.value != "در دسترس" }
            if (!notice) return REASON_KEYWORDS
        }
        if (IMPORTANT.containsMatchIn(b)) return null
        if (isPersonal(address)) return if (OPTOUT_NUM.containsMatchIn(b)) REASON_OPTOUT else null
        if (OPTOUT_ANY.containsMatchIn(b)) return REASON_OPTOUT
        return if (PROMO.findAll(b).count() >= 2) REASON_KEYWORDS else null
    }
}
