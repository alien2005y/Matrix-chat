# راه‌اندازی آزمایشی Matrix

## پیش‌نیاز
- سرور لینوکس (اوبونتو ۲۲/۲۴) با Docker و Docker Compose
- دو ساب‌دامنه که به IP سرور اشاره کنند: `matrix.example.com` و `chat.example.com`
- پورت‌های ۸۰ و ۴۴۳ باز باشند

## مراحل

1. همه فایل‌ها را در یک پوشه (مثلاً `matrix-lab`) بگذارید و `example.com` را در `Caddyfile` و `element-config.json` با دامنه خودتان عوض کنید.

2. رمز دیتابیس:
```
echo "POSTGRES_PASSWORD=$(openssl rand -hex 16)" > .env
cat .env
```

3. ساخت تنظیمات اولیه Synapse:
```
docker run -it --rm -v $(pwd)/synapse:/data \
  -e SYNAPSE_SERVER_NAME=matrix.example.com \
  -e SYNAPSE_REPORT_STATS=no \
  matrixdotorg/synapse:latest generate
```

4. فایل `synapse/homeserver.yaml` را باز کنید و محتوای `homeserver-patch.yaml` را اعمال کنید (رمز دیتابیس را همان مقدار `.env` بگذارید).

5. اجرا:
```
docker compose up -d
docker compose logs -f synapse
```

6. ساخت ادمین:
```
docker compose exec synapse register_new_matrix_user \
  -c /data/homeserver.yaml -u admin -a http://localhost:8008
```

7. ورود: آدرس `https://chat.example.com` را باز کنید و با ادمین وارد شوید.

8. ساخت توکن دعوت برای کاربران جدید (در Element: Settings، یا با API ادمین). کاربران با توکن ثبت‌نام می‌کنند.

## اپ موبایل
اپ **Element** (اندروید/iOS) را نصب کنید، «Edit» کنار آدرس سرور را بزنید و `https://matrix.example.com` را وارد کنید.

## بکاپ و امنیت (حتی در آزمایش)
- بکاپ: `docker compose exec postgres pg_dump -U synapse synapse > backup.sql` و کپی پوشه `synapse/` (شامل کلید امضا)
- فایروال: `ufw allow 22,80,443/tcp && ufw enable`
- کاربران باید کلید بکاپ رمزنگاری را در Element ذخیره کنند.
