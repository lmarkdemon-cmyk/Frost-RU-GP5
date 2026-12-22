# Frost RU для Valeton GP-5 · limin

Русский интерфейс, 87 эффектов, до девяти блоков в цепочке и управление с Android по Bluetooth MIDI. Сборка FX87 основана на [Frost v0.2.1](https://github.com/freelender/frost-gp5/tree/v0.2.1) и [OpenGP5](https://github.com/OpenGP5/OpenGP5). Это независимый экспериментальный проект сообщества.

<p align="center">
  <a href="docs/assets/gp5-boot.gif"><img src="docs/assets/gp5-boot.gif" width="320" height="160" alt="Анимированная заставка Frost RU при включении GP-5"></a><br>
  <em>Заставка GP-5 · 78 кадров · 3,12 с</em>
</p>

## Для репетиций

| Отдельная ветка | Что внутри | Скачать |
| --- | --- | --- |
| [Frost Drums 1.4.0](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/tree/drums-1.4.0) | Android, 120 ритмов, генератор минусовок, гриф, запись и лупер. Работает и без GP-5. | [APK](https://raw.githubusercontent.com/lmarkdemon-cmyk/Frost-RU-GP5/refs/heads/drums-1.4.0/downloads/Frost-Drums-1.4.0.apk) · [Инструкция](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/blob/drums-1.4.0/Frost-Drums-FX87/README.md) · [Демо WAV](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/tree/drums-1.4.0/downloads) |
| [FX87 R15.1 · экспериментальная](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/tree/fx87-r15.1-bt) | Bluetooth-аудио и управление Remote одновременно. Только контроллер для **FX87 с DSP R13**. | [Условия установки и BIN](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/blob/fx87-r15.1-bt/README.md) |

Установка Frost Drums не требует обновления педали. R15.1 нельзя устанавливать напрямую на заводскую прошивку. Для R14 и обычного Remote используй таблицу ниже.

## Скачать FX87 R14 · limin

| Что установлено сейчас | Какой файл нужен | Что он обновляет |
| --- | --- | --- |
| Заводская прошивка, FX84 или FX87 до R13 | [FX87 R14 · полный BIN](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/releases/download/FX87-R14-limin/Frost-RU-FX87-R14-full-limin.bin) | DSP, данные DSP и контроллер |
| FX87 с DSP R13 | [FX87 R14 · только контроллер](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/releases/download/FX87-R14-limin/Frost-RU-FX87-R14-controller-limin.bin) | Только приложение контроллера, раздел 0x62 |
| Android | [Frost Remote 1.2.1 · APK](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/releases/download/Remote-1.2.1/Frost-Remote-1.2.1.apk) | Приложение для Android 6.0 и новее |

**Выбери один BIN.** С R13 достаточно обновить контроллер. Для более ранней прошивки бери полный образ, чтобы видеть пики после каждого блока. Если R14 уже установлена, для обновления приложения достаточно APK.

### Что изменилось

- В режимах пресета и цепочки **CLIP** показывает номер и название первого блока, после которого пик достиг 0 дБFS. Метка **!** держится 0,9 с после последнего пика у каждого такого блока. Входная и выходная шкалы остаются на экране.
- Короткое нажатие футсвича на экране пресета переключает CTL, в цепочке — выбранный эффект. Если вернуть исходное состояние, звёздочка несохранённых правок исчезнет.
- В Frost Remote 1.2.1 вверху написано **LIMIN**. Имя Bluetooth остаётся **Frost**. Редактор показывает [индикаторы CTL и CLIP](Frost-Remote-FX87/Remote-1.2.0.md). Публичный APK поддерживает импорт своих IR без встроенной персональной коллекции.

![Индикация в симуляторе GP-5](docs/assets/R14-LCD.png)

[Релиз FX87 R14 · limin](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/releases/tag/FX87-R14-limin) · [Релиз приложения](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/releases/tag/Remote-1.2.1) · [Контрольные суммы SHA-256](SHA256SUMS-R14) · [Авторы и лицензии](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/blob/FX87-R14-limin/CREDITS.md)

## Установка и восстановление

1. Сохрани текущие изменения. Сделай резервную копию через свой редактор. Для штатной прошивки используй Valeton Suite, для Frost — функцию Back up everything в [Frost Studio](https://freelender.github.io/frost-gp5/). Сохрани предыдущий образ для возврата. Форматы пресетов разных прошивок могут отличаться.
2. Убавь громкость. Закрой другие MIDI-редакторы. Подключи GP-5 по USB напрямую к компьютеру. Убедись, что кабель поддерживает передачу данных.
3. Открой [Frost Studio → Firmware](https://freelender.github.io/frost-gp5/#firmware) в Chrome или Edge. Разреши доступ к MIDI и SysEx. Выбери скачанный BIN **вручную** через поле Drop a firmware .bin. Сверь имя и разделы. Кнопка автоматической установки Frost относится к исходному проекту.
4. Подтверди запись. Не отключай питание и USB до завершения и перезапуска. Проверь версию **FX87 RU R14** в меню. Загрузчики и пользовательские разделы в образы не входят, но при переходе возможна миграция данных.
5. Установи APK на телефон, включи Bluetooth MIDI на GP-5, выйди из меню педали и нажми «Подключить» в Remote.

Если обновление прервалось, дождись сообщения об ошибке и сверься с [руководством Frost](Frost-FX87/docs/Installation%20Guide.MD). Для входа в режим обновления на обесточенной педали удерживай футсвитч и ручку PARA при подаче питания.

### Обновление зависло на 0 % при стирании DSP

**[Короткая инструкция и мастер для Windows без ввода команд](docs/GP5-ST-Link-tickfix-RU.md#короткий-вариант-для-windows)** · [Ручной способ](docs/GP5-ST-Link-tickfix-RU.md#ручной-способ)

Если в журнале повторяется `erase of the dsp section (no answer)`, а при обычном включении запускается старая прошивка, сначала проверь кабель данных, USB-порт без хаба и закрой другие MIDI-программы. В инструкции описаны наш случай, схема подключения и проверка результата после отключения ST-Link. При `error code 01` начни с [другой диагностики](https://opengp5.github.io/docs/platform/known-limits/#error-code-01). Для обычного перехода на Frost вскрывать GP-5 не требуется.

## Что умеет приложение

- Выбор, копирование, переименование и сохранение 60 пресетов. Перетаскивание блоков и назначение группы CTL для короткого нажатия.
- Четыре сцены на номер пресета в памяти телефона, TAP TEMPO, общий байпас, журнал MIDI, тюнер с синхронизацией A4 и индикатор DSP.
- Работа с NAM и IR, возврат встроенного кабинета 00, экспорт FCM и WAV, сет-лист и копии .frostbackup для девяти блоков.
- [Редактор Chocolate Plus](Frost-Remote-FX87/Chocolate-Plus.md) и [инструкция по Remote](Frost-Remote-FX87/Remote-0.8.0.md).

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

Исходный модуль — `Fx.c`. [Адаптация для GP-5](Frost-FX87/effects/blackpill/blackpill.c) работает на частоте 44,1 кГц. Код обработки входит в DSP. Обновление только контроллера и установка Android-приложения его не заменяют.

## Что проверено

На GP-5 с DSP R13 установлено приложение контроллера R14. Проверены перезапуск, номер версии и получение данных по USB. Индикация перегрузки проверена в симуляторе на трёх размерах цепочки. Отдельного испытания с гитарой не было. Полный образ объединяет те же разделы DSP и контроллера. Установка объединённого файла за один проход отдельно не проверялась.

Для Remote 1.2.1 проверены подпись APK, каталог 87 эффектов и наличие заголовка LIMIN. На телефоне до этого проверялась версия 1.2.0.

## Исходники

- [Frost-FX87](Frost-FX87) содержит код эффектов и контроллера, протокол, тесты и веб-редактор.
- [platform-fx87](platform-fx87) содержит подготовленное дерево сборки GP-5.
- [Frost-Remote-FX87](Frost-Remote-FX87) содержит Android-приложение и тесты.
- [Сборка и проверка](BUILD.md) описывает инструменты, форматы и воспроизводимые проверки.

Проект не связан с производителями Valeton и M-VAVE. Названия продуктов используются для указания совместимости. Условия отдельных компонентов приведены в [CREDITS.md](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/blob/FX87-R14-limin/CREDITS.md).
