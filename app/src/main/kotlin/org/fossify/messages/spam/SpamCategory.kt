package org.fossify.messages.spam

import org.fossify.messages.R

/**
 * Groups spam so it is easier to look through. Worked out from sender and text when shown,
 * so it needs no database change and also applies to spam saved before this existed.
 */
enum class SpamCategory(val label: Int) {
    ALL(R.string.spam_cat_all),
    OPERATOR(R.string.spam_cat_operator),
    SHOPPING(R.string.spam_cat_shopping),
    FINANCE(R.string.spam_cat_finance),
    OTHER(R.string.spam_cat_other);

    companion object {
        private val OPERATOR_SENDER = Regex(
            "hamrah|mci|irancell|rightel|shatel|mtn|همراه ?اول|ایرانسل|رایتل|^\\+?(98)?(99|20|30|80|81)[0-9]{0,4}$"
        )
        private val SHOP_SENDER = Regex(
            "snapp|okala|digikala|digi|hyper|tapsi|torob|basalam|food|market|shop|alibaba|flytoday|filimo|namava|divar|sheypoor|jet|karnaval|banimode"
        )
        private val OPERATOR_TEXT = Regex("شارژ|بسته (اینترنت|مکالمه)|اینترنت|گیگ|سیم ?کارت|کد ?دستوری|volte|مشترک گرامی|اپراتور")
        private val FINANCE_TEXT = Regex("وام|تسهیلات|بیمه|بانک|سرمایه|بورس|سهام|طلا|اقساط|قسط|اعتبار|کارت اعتباری|صندوق|کارمزد|ارز")
        private val SHOP_TEXT = Regex("سفارش|خرید|فروشگاه|ارسال رایگان|غذا|رستوران|تخفیف|کد تخفیف|حراج|فروش|سوپرمارکت|بلیط|سفر|هتل|هایپر|مارکت|تومان|قیمت|ارزان|کیلو|%|٪")

        fun of(address: String, body: String): SpamCategory {
            val a = address.lowercase().replace(" ", "")
            val b = SpamClassifier.norm(body)
            return when {
                OPERATOR_SENDER.containsMatchIn(a) -> OPERATOR
                SHOP_SENDER.containsMatchIn(a) -> SHOPPING
                FINANCE_TEXT.containsMatchIn(b) -> FINANCE
                OPERATOR_TEXT.containsMatchIn(b) -> OPERATOR
                SHOP_TEXT.containsMatchIn(b) -> SHOPPING
                else -> OTHER
            }
        }
    }
}
