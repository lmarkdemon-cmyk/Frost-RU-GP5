# Авторы и условия использования

## Автор эффектов Black Pill

[STM Punk](https://boosty.to/stm_punk) написал исходные алгоритмы **Black Pill Guitar Fx** для STM32. В сборку **limin** для GP-5 вошли пять адаптированных эффектов.

[Публикация автора с исходниками на Boosty от 5 мая 2026 года](https://boosty.to/stm_punk/posts/7ba13f01-e894-4727-9c26-3b80702811eb) · [Канал STM Punk на YouTube](https://www.youtube.com/@STM-punk)

| ID | На педали | Эффект |
| --- | --- | --- |
| 68 | BP CH | Хорус |
| 69 | BP FL | Флэнжер |
| 70 | BP VIB | Вибрато |
| 71 | BP TR | Тремоло |
| 72 | BP DLY | Дилей с обратным воспроизведением |

Исходный модуль — `Fx.c`. [Адаптация для GP-5](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/blob/eeb5a9a79431b55b6442e556a1d4b14a24d29832/Frost-FX87/effects/blackpill/blackpill.c) работает на частоте 44,1 кГц. Код обработки входит в DSP. Обновление только контроллера и установка Android-приложения его не заменяют.

STM Punk разрешил опубликовать исходники адаптации и готовую прошивку в этом проекте. Отдельная лицензия на дальнейшее использование этих пяти алгоритмов пока не согласована. По вопросам использования в других проектах обращайся к [STM Punk](https://boosty.to/stm_punk).

## Основа проекта

- [Frost](https://github.com/freelender/frost-gp5) — исходная прошивка, веб-редактор, конвертер и форматы данных. [MIT](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/blob/eeb5a9a79431b55b6442e556a1d4b14a24d29832/Frost-FX87/LICENSE).
- [OpenGP5](https://github.com/OpenGP5/OpenGP5) — платформа, загрузка и драйверы. [MIT](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/blob/eeb5a9a79431b55b6442e556a1d4b14a24d29832/platform-fx87/LICENSE).
- Airwindows, DaisySP, DaisySeedProjects и WaveOD — [уведомления для адаптированных эффектов](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/blob/eeb5a9a79431b55b6442e556a1d4b14a24d29832/Frost-FX87/effects/openfx).
- Встроенный кабинет и другие заимствования описаны в [уведомлениях Frost](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/blob/eeb5a9a79431b55b6442e556a1d4b14a24d29832/Frost-FX87/THIRD_PARTY_NOTICES.md).

В прошивке есть пользовательская анимация включения. Авторство видео и разрешение на его дальнейшее распространение не подтверждены. Изображённые люди не идентифицированы. В APK кадров этой анимации нет.

Сохраняй [тексты уведомлений](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/blob/eeb5a9a79431b55b6442e556a1d4b14a24d29832/THIRD-PARTY-NOTICES.txt) при передаче соответствующих компонентов. Лицензия MIT исходных проектов относится к охваченному ею коду. Она не устанавливает права на чужие видеоматериалы, товарные знаки и отдельные алгоритмы. Публичный доступ к файлам не означает выдачу единой лицензии на весь комплект.
