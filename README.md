# اپ استودیو | AppStudio

اپلیکیشن‌ساز اندرویدی فارسی با معماری Hybrid (Kotlin + Jetpack Compose + WebView).

## وضعیت فعلی
- داشبورد فارسی و منوی اصلی
- ایجاد و فهرست پروژه‌های نمونه (فعلاً در حافظه نشست)
- مدیریت فایل با Android System Picker برای عکس، موسیقی، ویدیو، PDF و فونت
- ویرایش HTML و پیش‌نمایش با WebView
- گردش‌کار GitHub Actions برای ساخت APK آزمایشی

## اجرا
1. Android Studio نسخه سازگار با Android Gradle Plugin 8.7 را نصب کنید.
2. مخزن را Clone و پوشه را در Android Studio باز کنید.
3. JDK 17 را انتخاب و Gradle Sync را اجرا کنید.
4. روی دستگاه یا Emulator اجرا کنید.

## ساخت APK
از مسیر Build > Build APK(s) در Android Studio استفاده کنید. در GitHub نیز با هر Push به شاخه main، گردش‌کار Android CI اجرا می‌شود و APK آزمایشی را به‌عنوان Artifact منتشر می‌کند.

## محدودیت‌های نسخه آغازین
ذخیره‌سازی دائمی پروژه‌ها، ویرایشگر بصری، پل امن Native، موتور ساخت APK برای برنامه‌های خروجی، همگام‌سازی ابری و Firebase هنوز پیاده‌سازی نشده‌اند. دسترسی JavaScript در WebView در این نسخه غیرفعال است.
