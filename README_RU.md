# Gecko Display Diagnostics 0.1

Диагностическое Android-приложение для Geckotouch SL 14 / Amlogic 311D2 / Android 14.

## Назначение
Собирает безопасный read-only отчёт о модели устройства, дисплее, системных свойствах и доступности известных sysfs-узлов Amlogic/display (`free_scale`, `free_scale_axis`, `window_axis`).

## Важно
- Не использует Accessibility.
- Не использует MediaProjection.
- Не запрашивает root.
- Не записывает в sysfs и не меняет параметры дисплея.
- Доступ обычного приложения к sysfs ограничен. `NOT_FOUND` или `EXISTS_BUT_NOT_READABLE` не доказывают отсутствие функции в ядре.
- Не выполняет `dumpsys`/SurfaceFlinger или чтение защищённых vendor HAL интерфейсов.

## Сборка
GitHub Actions: Build Gecko Display Diagnostics 0.1. APK появится в Artifacts.

## Использование
1. Установить APK на Geckotouch.
2. Нажать «СОБРАТЬ ДИАГНОСТИКУ».
3. Нажать «ПОДЕЛИТЬСЯ ОТЧЁТОМ».
4. Отправить полученный текстовый отчёт в чат.
