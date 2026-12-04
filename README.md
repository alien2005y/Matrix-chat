# پیتیست چت — اپ اندروید پیام‌رسان Matrix

اپ اندروید اختصاصی (نوشته‌شده با Kotlin و Jetpack Compose) برای سرور Matrix داخلی `chat.pitist.ir`.
بدون هیچ وابستگی به سرویس خارجی (بدون FCM/گوگل). رمزنگاری سرتاسری (E2EE) با Matrix Rust SDK.

## راه‌اندازی

1. محتوای فایل `ca.crt` (گواهی CA خودتان) را در این مسیر بگذارید:
   `app/src/main/res/raw/pitist_ca.pem`
2. (اختیاری) فونت B Yekan را در `app/src/main/assets/fonts/BYekan.ttf` بگذارید. به مجوز فونت دقت کنید.
3. (اختیاری ولی توصیه‌شده) امضای ثابت: در Settings → Secrets مخزن این‌ها را بسازید:
   `KEYSTORE_B64` (فایل jks به‌صورت base64)، `KEYSTORE_PASSWORD`، `KEY_ALIAS`، `KEY_PASSWORD`.
   بدون این‌ها، APK با کلید debug امضا می‌شود و هر بیلد امضای متفاوتی دارد (باید قبل از به‌روزرسانی، نسخه قبلی را پاک کنید).
4. با هر push روی `main`، تب Actions → Build APK → Artifacts فایل APK را می‌دهد.

## تنظیم لازم روی Synapse

```yaml
auto_accept_invites:
  enabled: true
  only_for_direct_messages: true
user_directory:
  enabled: true
  search_all_users: true
```

## نکات

- کلید بازیابی را حتماً از منوی اپ بسازید و جای امن نگه دارید؛ بدون آن با گم شدن گوشی تاریخچه پیام‌ها از بین می‌رود.
- اعلان‌ها فقط «پیام جدید» نشان می‌دهند (بدون محتوا). در شیائومی، بهینه‌سازی باتری و اجرای خودکار را برای اپ خاموش/مجاز کنید.
