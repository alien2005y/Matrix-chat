# Matrix محلی (آزمایشی)

پیش‌نیاز: Docker و Docker Compose روی کامپیوتر خودتان.

## مراحل

1. همه فایل‌ها را در یک پوشه بگذارید (مثلاً `matrix-local`) و داخل آن ترمینال را باز کنید.

2. ساخت تنظیمات اولیه Synapse:
```
docker run -it --rm -v $(pwd)/synapse:/data \
  -e SYNAPSE_SERVER_NAME=localhost \
  -e SYNAPSE_REPORT_STATS=no \
  matrixdotorg/synapse:latest generate
```
(در ویندوز PowerShell به جای `$(pwd)` از `${PWD}` استفاده کنید.)

3. فایل `synapse/homeserver.yaml` را باز کنید و تغییرات `homeserver-patch-local.yaml` را اعمال کنید.

4. اجرا:
```
docker compose -f docker-compose.local.yml up -d
docker compose -f docker-compose.local.yml logs -f synapse
```

5. ساخت کاربر (برای ادمین `-a` و برای کاربر عادی `--no-admin`):
```
docker compose -f docker-compose.local.yml exec synapse \
  register_new_matrix_user -c /data/homeserver.yaml \
  -u admin -a http://localhost:8008
```
یک کاربر دوم هم بسازید (`-u ali --no-admin`) تا بتوانید چت دو نفره را امتحان کنید.

6. در مرورگر `http://localhost:8080` را باز کنید و وارد شوید. برای کاربر دوم از یک پنجره Incognito استفاده کنید.

## تست از گوشی (روی همان Wi-Fi)
1. IP محلی کامپیوتر را پیدا کنید (مثلاً `192.168.1.20`).
2. در `element-config.local.json` مقدار `base_url` را به `http://192.168.1.20:8008` تغییر دهید (فقط وقتی می‌خواهید از Element Web روی گوشی هم استفاده کنید).
3. فایروال کامپیوتر باید پورت‌های ۸۰۰۸ و ۸۰۸۰ را اجازه دهد.
4. در اپ Element اندروید، «Change server» را بزنید و `http://192.168.1.20:8008` را وارد کنید.

نکته: بعضی نسخه‌های Element (به‌خصوص Element X) اتصال HTTP را قبول نمی‌کنند. اگر خطا گرفتید، برای تست موبایل به نسخه دامنه‌دار با HTTPS نیاز دارید.

## توقف و پاک‌سازی
```
docker compose -f docker-compose.local.yml down      # توقف
docker compose -f docker-compose.local.yml down -v   # توقف
rm -rf pgdata synapse                                # پاک‌کردن کامل داده‌ها
```
