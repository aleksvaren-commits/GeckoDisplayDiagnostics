# Gecko Display Diagnostics 0.2

Расширенная read-only диагностика дисплейного тракта Amlogic T7 / Android 14.

Собирает Build fingerprint и SoC properties; активный и поддерживаемые режимы дисплея; известные sysfs-пути Amlogic; ограниченный поиск доступных OSD/DRM/KMS/display-узлов в `/sys/class` и `/sys/devices/platform`; наличие `/dev/dri`, `/dev/graphics`, debugfs и других устройств.

Приложение работает с UID обычного приложения. Не использует root, Accessibility, MediaProjection, скрытые API, `dumpsys` или привилегированные shell-команды. Не пишет в sysfs и не меняет режимы дисплея. `NOT_FOUND_OR_HIDDEN` означает, что путь не виден приложению, но не доказывает отсутствие функции в ядре или HAL. Поиск ограничен глубиной 3 и бюджетом 500 записей на корень.

Сборка: GitHub Actions workflow `Build debug APK`; артефакт `app-debug.apk`.
