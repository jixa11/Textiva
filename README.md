# Textiva

<p align="center"><img src="app/src/main/res/drawable-xxxhdpi/ic_launcher_textiva.png" width="96" alt="Textiva icon"></p>

**Textiva is an SMS app for Android that keeps your inbox for the messages that matter.**
Promotional SMS from operators, shops, food delivery, banks and loan offers go to a separate spam folder automatically, so they never show up in your inbox or notifications. Your personal messages, verification codes, bank transactions, bills and order updates stay where they are.

[فارسی](#فارسی)

## Features

- **Automatic ad filtering** for Persian SMS: recognises the mandatory opt-out line (`لغو۱۱`), operator promotions (Hamrah-e Aval, Irancell, …) and common promo wording.
- **Important messages are protected**: OTP / verification codes, bank transactions, bills, missed-call notices, package status and order updates are never treated as ads.
- **Spam folder with categories**: Operator, Shopping & food, Banks & loans, Other. Search, restore a message, or always allow a sender.
- **Your own rules**: always block or always allow a sender and/or keyword. Allow rules win.
- **Cleans up old ads**: on first launch Textiva finds ads already in your inbox and offers to move them (they can be moved back).
- **Sent / delivered ticks** on every message (one tick = sent, two = delivered).
- **Separate SMS vibration pattern**, so you can tell an SMS from other notifications.
- **Persian and English UI**, independent of the phone language. Custom theme colors.
- Everything runs **on the device**. No internet permission is used for filtering and no message leaves your phone.

## How it works

Only the default SMS app receives incoming SMS on Android, so Textiva needs to be set as the default SMS app. Each incoming message is checked by a small on-device classifier (`app/src/main/kotlin/org/fossify/messages/spam/`); ads are stored in the app's private spam folder instead of the shared SMS store.

## Building

Requirements: JDK 17 and the Android SDK.

```
./gradlew assembleFossDebug     # debug build
./gradlew assembleFossFast      # optimized build signed with the debug key, for personal use
./gradlew assembleFossRelease   # release build (needs your own keystore.properties)
```

## Credits and license

Textiva is a fork of [Fossify Messages](https://github.com/FossifyOrg/Messages) and keeps its license, the **GNU General Public License v3.0** (see [LICENSE](LICENSE)). Many thanks to the Fossify team for the solid base.

---

## فارسی

**Textiva یه برنامه پیامک برای اندرویده که صندوق پیامت رو فقط برای پیام‌های مهم نگه می‌داره.**
پیامک‌های تبلیغاتی اپراتورها، فروشگاه‌ها، غذا، بانک و وام خودکار می‌رن توی پوشه اسپم و نه توی صندوق دیده می‌شن نه اعلان می‌دن. پیام‌های شخصی، کد تأیید، تراکنش بانکی، قبض و وضعیت سفارش سر جاشون می‌مونن.

- تشخیص خودکار تبلیغ فارسی («لغو۱۱»، تبلیغ اپراتورها، کلمه‌های تبلیغاتی)
- پیام‌های مهم هیچ‌وقت اسپم نمی‌شن: کد تأیید، تراکنش بانکی، قبض، تماس بی‌پاسخ، وضعیت سفارش
- پوشه اسپم دسته‌بندی‌شده: اپراتور، خرید و غذا، بانک و وام، سایر؛ با جستجو و امکان برگردوندن
- قانون‌های دلخواه: همیشه مسدود یا همیشه مجاز برای فرستنده یا کلمه
- اولین اجرا: تبلیغ‌های قبلی صندوق رو پیدا می‌کنه و پیشنهاد انتقال می‌ده
- یک تیک برای ارسال، دو تیک برای تحویل
- ویبره جدا برای پیامک
- فارسی و انگلیسی، تم با رنگ دلخواه
- همه‌چیز روی خود گوشی انجام می‌شه و هیچ پیامی جایی فرستاده نمی‌شه

برای کار کردن، Textiva باید برنامه پیش‌فرض پیامک باشه.
