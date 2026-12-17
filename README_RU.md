# Gecko Display Diagnostics 0.2

Расширенная read-only диагностика дисплейного тракта Amlogic T7 / Android 14.

Собирает Build fingerprint и SoC properties; активный и поддерживаемые режимы дисплея; известные sysfs-пути Amlogic; ограниченный поиск доступных OSD/DRM/KMS/display-узлов в `/sys/class` и `/sys/devices/platform`; наличие `/dev/dri`, `/dev/graphics`, debugfs и других устройств.

Приложение работает с UID обычного приложения. Не использует root, Accessibility, MediaProjection, скрытые API, `dumpsys` или привилегированные shell-команды. Не пишет в sysfs и не меняет режимы дисплея. `NOT_FOUND_OR_HIDDEN` означает, что путь не виден приложению, но не доказывает отсутствие функции в ядре или HAL. Поиск ограничен глубиной 3 и бюджетом 500 записей на корень.

Сборка: GitHub Actions workflow `Build debug APK`; артефакт `app-debug.apk`.


## Версия 0.2.2
Исправлена ошибка компиляции: удалено обращение к недоступному свойству `Display.type`. Остальные диагностические проверки сохранены.


Версия 0.2.2: упрощено перечисление дополнительных дисплеев до стабильных публичных полей `displayId` и `name`, чтобы исключить несовместимые свойства vendor SDK.


## Версия 0.2.4 — Display Access & Permissions Probe

Дополнительно собирает только читаемую информацию о доступе приложения к sysfs, DRM и display-узлам: доступность, тип узла, UID/GID владельца, режим доступа, результат `canRead/canWrite` и короткое значение файла там, где чтение разрешено. Никаких записей, root-команд, Accessibility или MediaProjection. `canWrite` — только проверка API-доступа, запись не выполняется.

Особенно важны результаты для `/dev/dri/card0`, `/dev/dri/renderD128`, `/sys/class/video/hscaler_8tap_en`, `/sys/class/video/pre_hscaler_rate`, `/sys/class/video/pre_vscaler_rate` и OSD/DRM каталогов.


## Дополнения 0.2.4
- Читает стандартные sysfs-атрибуты DRM-коннекторов (`status`, `enabled`, `dpms`, `modes` и доступные дополнительные поля).
- Выполняет только безопасный тест `open()`/`close()` для `/dev/dri/card0`, `/dev/dri/renderD128` и `/dev/amvideo` в режимах O_RDONLY и O_RDWR.
- Не вызывает DRM ioctl, не меняет режимы, не записывает в sysfs и не выполняет modeset.
- Успешное открытие устройства не означает наличия прав на управление экраном или DRM-плоскостями.
