# WatchFit Android LAN client

Отдельное тестовое приложение для WatchFit, чтобы не перезаписывать существующее приложение с applicationId `com.example.myapplication`. Его applicationId: `com.example.watchfit.mobile`.

## Сборка

Требуется Windows, Android Studio, Android SDK Platform 36 и JDK 17+. Открой папку `WatchFitMobile` в Android Studio, дождись Gradle Sync и выбери Build → Build APK(s). Либо запусти `Build-WatchFit-APK.bat`: он скачает Gradle 8.11.1 с официального сайта, проверит официальный SHA-256 и соберёт APK.

APK: `app/build/outputs/apk/debug/app-debug.apk`.

## Использование

1. Запусти API на Windows-компьютере с `WatchFitBackend/scripts/Start-WatchFit.bat`.
2. Скопируй LAN-адрес API из PowerShell (например `http://192.168.0.120:8080`).
3. В приложении введи адрес и API key, нажми «Сохранить адрес и ключ».
4. Нажми «Проверить подключение к API» — должны быть `API: UP` и `База данных: UP`.
5. Выдай разрешения Health Connect.
6. Синхронизируй Amazfit Pace в Zepp.
7. Нажми «Считать данные Zepp и отправить в API». После загрузки приложение получает summary и последние записи обратно из базы и отображает их.

Приложение читает только данные Health Connect с источником `com.huami.watch.hmwatchmanager`, за последние 30 дней. Данные не записываются обратно в Health Connect.

## Сеть

Поскольку приложение использует LAN HTTP URL, телефон должен иметь маршрут к IP компьютера. В стандартной конфигурации это одна локальная Wi-Fi/LAN сеть. Частный адрес компьютера `192.168.x.x` недоступен из мобильного интернета или другой несвязанной сети без VPN/публичного адреса/туннеля. Для выбранного сценария без внешних сервисов это ожидаемое ограничение.
