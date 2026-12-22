# Frost RU для Valeton GP-5 · limin

**FX131 R16.2** — русское меню, 131 эффект, цепочка до девяти блоков и управление с Android по Bluetooth MIDI. Прошивка основана на [Frost](https://github.com/freelender/frost-gp5/tree/2cedc5da2a142a0f68c82de9fea57bc2bf3ca90d) и [OpenGP5](https://github.com/OpenGP5/OpenGP5). Это независимый проект сообщества.

## Скачать

| Что нужно | Файл | Когда выбирать |
| --- | --- | --- |
| Обновить GP-5 | [**R16.2 · полный BIN**](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/releases/download/FX131-R16.2-limin/Frost-RU-FX131-R16.2-full-limin.bin) | Для первого перехода и для обновления с FX84, FX87 или прежней FX131. Включает контроллер, DSP и DSP-data. |
| Управлять с телефона | [**Frost Remote 1.3.1 · APK**](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/releases/download/Remote-1.3.1/Frost-Remote-1.3.1.apk) | Android 6.0 и новее. Можно установить поверх публичной 1.2.1. |
| Обновить только аудиопроцессор | [R16.2 · только DSP](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/releases/download/FX131-R16.2-limin/Frost-RU-FX131-R16.2-DSP-limin.bin) | Только при уже установленном контроллере FX131 R16. Исправления футсвича, меню и диагностики требуют полного BIN. |

Выбери **один** BIN. На экране педали остаётся обозначение **FX131 RU R16**, установщик может показывать базовую версию Frost 0.3.0. Точный файл можно сверить по [SHA-256](SHA256SUMS).

[Релиз прошивки](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/releases/tag/FX131-R16.2-limin) · [Релиз приложения](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/releases/tag/Remote-1.3.1) · [Помощь при зависании на 0 %](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/blob/FX131-R16.2-limin/docs/GP5-ST-Link-tickfix-RU.md)

<p align="center">
  <a href="https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/blob/FX131-R16.2-limin/docs/assets/gp5-boot.gif"><img src="https://raw.githubusercontent.com/lmarkdemon-cmyk/Frost-RU-GP5/FX131-R16.2-limin/docs/assets/gp5-boot.gif" width="320" height="160" alt="Анимированная заставка Frost RU при включении GP-5"></a><br>
  <em>Заставка GP-5 · 78 кадров · 3,12 с</em>
</p>

## Переход с FX87

Перед обновлением сохрани копию данных и предыдущий BIN. При первом запуске FX131 формат хранения меняется с версии 3 на 4. Возврат старого BIN сам по себе не восстанавливает прежние данные. Редактор отклоняет копии с несовместимой схемой памяти.

У сцен и раскладок Chocolate Plus отдельные профили для FX87 и FX131. После перехода создай сцены для FX131 и проверь MIDI-назначения. Прежние эффекты 68–83 получили номера 117–132, а Shimmer, TapeSat и Freeze перенесены с 84–86 на 68–70. [Подробнее о переходе](Remote/Remote-1.3.0.md#переход-с-fx87).

## Что изменилось

- В R16.2 исправлено нажатие STOMP у FRACTURE и PITCHDLY. Уточнены короткие названия на экране. Служебный отчёт о нагрузке теперь содержит все девять блоков.
- GAIN BOOST и PICK SHAPER ограничивают экстремальные пики внутри цепи. Это устраняет выявленные отключения звука при сочетании с MZ на предельных настройках. Следи за уровнями входа и выхода.
- При выключении LO-FI, RING, SWEEP и ICE DELAY эхо затихает и при нулевых BITS или DEPTH. При таких настройках изменилось плавное включение.
- В [Remote 1.3.1](Remote/Remote-1.3.1.md) при пропущенном подтверждении редактор перечитывает состояние педали. Исправлен выход из режима «Только чтение», обновлены индикаторы и подсказки футсвича.

## Управление с телефона

Для редактора выбери **Frost** по Bluetooth MIDI. Для передачи музыки используется **Frost Audio**, поддержка A2DP экспериментальная. В приложении доступны цепочки, CTL, четыре сцены на пресет, тюнер, индикация нагрузки DSP и пиков, [Chocolate Plus](Remote/Chocolate-Plus.md), импорт своих NAM и IR.

Публичный APK поставляется без личной коллекции IR2. Если установить его поверх личной версии 1.3.1‑IR2, девять встроенных кабинетов исчезнут из меню приложения.

## Установка и восстановление

1. Сохрани текущие изменения. Сделай резервную копию через свой редактор. Для штатной прошивки используй Valeton Suite, для Frost — функцию Back up everything в [Frost Studio](https://freelender.github.io/frost-gp5/). Сохрани предыдущий образ для возврата. Форматы пресетов разных прошивок могут отличаться.
2. Убавь громкость. Закрой другие MIDI-редакторы. Подключи GP-5 по USB напрямую к компьютеру. Убедись, что кабель поддерживает передачу данных.
3. Открой [Frost Studio → Firmware](https://freelender.github.io/frost-gp5/#firmware) в Chrome или Edge. Разреши доступ к MIDI и SysEx. Выбери скачанный BIN **вручную** через поле Drop a firmware .bin. Сверь имя и разделы. Кнопка автоматической установки Frost относится к исходному проекту.
4. Подтверди запись. Не отключай питание и USB до завершения и перезапуска. Проверь версию **FX131 RU R16** в меню. Загрузчики и пользовательские разделы в образы не входят, но при переходе возможна миграция данных.
5. Установи APK на телефон, включи Bluetooth MIDI на GP-5, выйди из меню педали и нажми «Подключить» в Remote.

Если обновление прервалось, дождись сообщения об ошибке и сверься с [руководством Frost](Frost/docs/Installation%20Guide.MD). Для входа в режим обновления на обесточенной педали удерживай футсвитч и ручку PARA при подаче питания.

### Обновление зависло на 0 % при стирании DSP

**[Короткая инструкция и мастер для Windows без ввода команд](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/blob/FX131-R16.2-limin/docs/GP5-ST-Link-tickfix-RU.md#короткий-вариант-для-windows)** · [Ручной способ](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/blob/FX131-R16.2-limin/docs/GP5-ST-Link-tickfix-RU.md#ручной-способ)

Если в журнале повторяется `erase of the dsp section (no answer)`, а при обычном включении запускается старая прошивка, сначала проверь кабель данных, USB-порт без хаба и закрой другие MIDI-программы. В инструкции описаны наш случай, схема подключения и проверка результата после отключения ST-Link. При `error code 01` начни с [другой диагностики](https://opengp5.github.io/docs/platform/known-limits/#error-code-01). Для обычного перехода на Frost вскрывать GP-5 не требуется.

## Проверка

Полный BIN установлен по USB на GP-5 с R16.1. После перезапуска совпали данные 21 пресета, настройки, IR и активная цепь. На «02 Deluxe Clean» за 48 секунд пик нагрузки составил 73,6 % при тихом сигнале. За это время новых опозданий DSP и клиппинга не зарегистрировано. При игре результат зависит от сигнала и цепи.

В тестах на ПК прошли 3 144 прогона эффектов. На эмуляторе ARM проверены девять прежних срабатываний защиты. На Galaxy A54 проверено подключение, CTL и показания уровней в личной сборке 1.3.1. У публичного APK тот же код и подпись. Проверки сохранения эффектов и прослушивания с гитарой в этот прогон не входили.

## Исходники и авторы

[Прошивка](Frost) · [Платформа GP-5](platform-r16) · [Android](Remote) · [Сборка и проверка](BUILD-FX131.md) · [Авторы и условия использования](CREDITS.md)

Автор исходных алгоритмов пяти эффектов Black Pill — [STM Punk](https://boosty.to/stm_punk). В FX131 они занимают номера 117–121. [Публикация автора](https://boosty.to/stm_punk/posts/7ba13f01-e894-4727-9c26-3b80702811eb) · [Адаптация для GP-5](Frost/effects/blackpill/blackpill.c).

## Для репетиций

| Отдельная ветка | Что внутри | Скачать |
| --- | --- | --- |
| [Frost Drums 1.4.0](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/tree/drums-1.4.0) | Android, 120 ритмов, генератор минусовок, гриф, запись и лупер. Работает и без GP-5. | [APK](https://raw.githubusercontent.com/lmarkdemon-cmyk/Frost-RU-GP5/refs/heads/drums-1.4.0/downloads/Frost-Drums-1.4.0.apk) · [Инструкция](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/blob/drums-1.4.0/Frost-Drums-FX87/README.md) · [Демо WAV](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/tree/drums-1.4.0/downloads) |
| [FX87 R15.1 · экспериментальная](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/tree/fx87-r15.1-bt) | Bluetooth-аудио и управление Remote одновременно. Только контроллер для **FX87 с DSP R13**. | [Условия установки и BIN](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/blob/fx87-r15.1-bt/README.md) |

Установка Frost Drums не требует обновления педали. R15.1 нельзя устанавливать напрямую на заводскую прошивку. Для прежних версий есть [страница FX87 R14 и Remote 1.2.1](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/blob/FX131-R16.2-limin/README-R14.md).
