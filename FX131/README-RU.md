# Frost RU для Valeton GP-5 · limin

**FX131 R19** — русское меню, 131 эффект, цепочка до девяти блоков и управление с Android по Bluetooth MIDI. Прошивка основана на [Frost](https://github.com/freelender/frost-gp5/tree/2cedc5da2a142a0f68c82de9fea57bc2bf3ca90d) и [OpenGP5](https://github.com/OpenGP5/OpenGP5). Это независимый проект сообщества.

## Скачать

| Что установить | Файл | Для кого |
| --- | --- | --- |
| Прошивка GP-5 | [**R19 · полный BIN**](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/releases/download/FX131-R19-limin/Frost-RU-FX131-R19-full-limin.bin) | Заводская прошивка, FX84, FX87, FX131 до R16.2 включительно или неизвестная версия DSP. Включает контроллер, DSP и DSP-data. |
| Только контроллер | [**R19 · контроллер**](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/releases/download/FX131-R19-limin/Frost-RU-FX131-R19-controller-limin.bin) | Для FX131 с уже установленным экономичным DSP R16.3, включая сборки R17 и R18. |
| Редактор Android | [**Frost Remote 1.4.0 · APK**](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/releases/download/Remote-1.4.0/Frost-Remote-1.4.0.apk) | Android 6.0 и новее. Подпись совпадает с публичной 1.3.1. |

Для обновления педали выбери **один BIN**. Если сомневаешься в версии DSP, используй полный. На экране системы после установки появится **FX131 RU R19**. Установщик может показывать базовую версию Frost 0.3.0.

[Релиз прошивки](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/releases/tag/FX131-R19-limin) · [Релиз Android](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/releases/tag/Remote-1.4.0) · [Исходники FX131](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/releases/download/FX131-R19-limin/FX131-R19-source.zip) · [SHA-256](SHA256SUMS) · [Помощь при 0 %](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/blob/FX131-R19-limin/docs/GP5-ST-Link-tickfix-RU.md)

## Спектр на педали и телефоне

<p align="center">
  <img src="https://raw.githubusercontent.com/lmarkdemon-cmyk/Frost-RU-GP5/FX131-R19-limin/docs/assets/gp5-spectrum-r19.gif" width="480" alt="Экран GP-5 с названием Twin Sparkle, полосами спектра и частотной шкалой"><br>
  <em>R19 · имитация экрана 160 × 80 с тестовым сигналом</em>
</p>

На экране с именем пресета за названием видно 25 полос. Подписана каждая третья, от 63 Гц до 16 кГц. Бирюзовая метка 1k по центру означает 1 кГц. Шкала видна и в тишине. Телефон для этого не нужен. Чтобы открыть экран, выбери список пресетов и поверни PARA влево с первого блока цепи. Нажатие PARA возвращает в цепь.

В [Frost Remote 1.4.0](Remote/Remote-1.4.0.md) нажми на индикатор уровня или открой **Ещё → Спектр сигнала**. Для живого графика нужен контроллер FX131 R17 или новее. Звук берётся с педали до VOL. В режиме WET+DRY можно запомнить спектр входа и сравнить его с сигналом после эффектов. Пока открыт анализатор, R19 показывает канал, выбранный на телефоне. После закрытия экран педали снова показывает левый обработанный канал.

В полном образе установлен DSP R16.3 с экономичным байпасом. После плавного выключения BLEND COMP и трёх вариантов MZ тяжёлая часть их обработки пропускается. [Отдельный DSP и DSP-data](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/releases/download/FX131-R19-limin/Frost-RU-FX131-R19-DSP-limin.bin) нужны только для обновления аудиочасти совместимой FX131. Отдельный DSP не добавляет шкалу и экран спектра.

## Переход с FX87

Перед обновлением сохрани копию данных и предыдущий BIN. При первом запуске FX131 формат хранения меняется с версии 3 на 4. Возврат старого BIN сам по себе не восстанавливает прежние данные. Редактор отклоняет копии с несовместимой схемой памяти.

У сцен и раскладок Chocolate Plus отдельные профили для FX87 и FX131. После перехода создай сцены для FX131 и проверь MIDI-назначения. Прежние эффекты 68–83 получили номера 117–132, а Shimmer, TapeSat и Freeze перенесены с 84–86 на 68–70. [Подробнее о переходе](Remote/Remote-1.3.0.md#переход-с-fx87).

## Управление с телефона

Для редактора выбери **Frost** по Bluetooth MIDI. Для передачи музыки используется **Frost Audio**, поддержка A2DP экспериментальная. В приложении доступны цепочки, CTL, четыре сцены на пресет, тюнер, индикация нагрузки DSP и пиков, [Chocolate Plus](Remote/Chocolate-Plus.md), импорт своих NAM и IR.

Публичный APK поставляется без личной коллекции IR2. Если установить его поверх личной версии с IR2, девять встроенных кабинетов исчезнут из меню приложения.

## Установка и восстановление

1. Сохрани текущие изменения. Сделай резервную копию через свой редактор. Для штатной прошивки используй Valeton Suite, для Frost — функцию Back up everything в [Frost Studio](https://freelender.github.io/frost-gp5/). Сохрани предыдущий образ для возврата. Форматы пресетов разных прошивок могут отличаться.
2. Убавь громкость. Закрой другие MIDI-редакторы. Подключи GP-5 по USB напрямую к компьютеру. Убедись, что кабель поддерживает передачу данных.
3. Открой [Frost Studio → Firmware](https://freelender.github.io/frost-gp5/#firmware) в Chrome или Edge. Разреши доступ к MIDI и SysEx. Выбери скачанный BIN **вручную** через поле Drop a firmware .bin. Сверь имя и разделы. Кнопка автоматической установки Frost относится к исходному проекту.
4. Подтверди запись. Не отключай питание и USB до завершения и перезапуска. Проверь версию **FX131 RU R19** в меню. Загрузчики и пользовательские разделы в образы не входят, но при переходе возможна миграция данных.
5. Установи APK на телефон, включи Bluetooth MIDI на GP-5, выйди из меню педали и нажми «Подключить» в Remote.

Если обновление прервалось, дождись сообщения об ошибке и сверься с [руководством Frost](Frost/docs/Installation%20Guide.MD). Для входа в режим обновления на обесточенной педали удерживай футсвитч и ручку PARA при подаче питания.

### Обновление зависло на 0 % при стирании DSP

**[Короткая инструкция и мастер для Windows без ввода команд](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/blob/FX131-R19-limin/docs/GP5-ST-Link-tickfix-RU.md#короткий-вариант-для-windows)** · [Ручной способ](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/blob/FX131-R19-limin/docs/GP5-ST-Link-tickfix-RU.md#ручной-способ)

Если в журнале повторяется `erase of the dsp section (no answer)`, а при обычном включении запускается старая прошивка, сначала проверь кабель данных, USB-порт без хаба и закрой другие MIDI-программы. В инструкции описаны наш случай, схема подключения и проверка результата после отключения ST-Link. При `error code 01` начни с [другой диагностики](https://opengp5.github.io/docs/platform/known-limits/#error-code-01). Для обычного перехода на Frost вскрывать GP-5 не требуется.

## Проверка

На GP-5 установлен контроллер R19 поверх R18 с DSP R16.3. После перезапуска совпали контрольные суммы данных, каталог из 21 пресета, активная цепочка и настройки. На тихом входе счётчики показали 7 936 аудиоблоков без опозданий и аварийных переключений. Полный файл собран из тех же секций и проверен на компьютере. Отдельного прогона установки полного файла на педали и проверки звука с гитарой не проводилось.

На компьютере проверены 180 вариантов экрана, 54 тестовых тона и 77 проверок аудио, индикаторов и обмена с DSP. В дополнительном наборе старых тестов интерфейса на R18 и R19 одинаково не прошли 30 из 88 проверок. Часть из них ожидает прежнее действие футсвича и старые названия меню. Для Android прошли шесть наборов тестов Java. Подпись и содержимое публичного APK сверены отдельно, на телефон он не устанавливался.

<p align="center">
  <a href="https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/blob/FX131-R19-limin/docs/assets/gp5-boot.gif"><img src="https://raw.githubusercontent.com/lmarkdemon-cmyk/Frost-RU-GP5/FX131-R19-limin/docs/assets/gp5-boot.gif" width="320" height="160" alt="Анимированная заставка Frost RU при включении GP-5"></a><br>
  <em>Заставка GP-5 · 78 кадров · 3,12 с</em>
</p>

## Исходники и авторы

[Прошивка](Frost) · [Платформа GP-5](platform-r16) · [Android](Remote) · [Сборка и проверка](BUILD-FX131.md) · [Авторы и условия использования](CREDITS.md)

Автор исходных алгоритмов пяти эффектов Black Pill — [STM Punk](https://boosty.to/stm_punk). В FX131 они занимают номера 117–121. [Публикация автора](https://boosty.to/stm_punk/posts/7ba13f01-e894-4727-9c26-3b80702811eb) · [Адаптация для GP-5](Frost/effects/blackpill/blackpill.c).

## Для репетиций

| Отдельная ветка | Что внутри | Скачать |
| --- | --- | --- |
| [Frost Drums 1.4.0](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/tree/drums-1.4.0) | Android, 120 ритмов, генератор минусовок, гриф, запись и лупер. Работает и без GP-5. | [APK](https://raw.githubusercontent.com/lmarkdemon-cmyk/Frost-RU-GP5/refs/heads/drums-1.4.0/downloads/Frost-Drums-1.4.0.apk) · [Инструкция](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/blob/drums-1.4.0/Frost-Drums-FX87/README.md) · [Демо WAV](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/tree/drums-1.4.0/downloads) |
| [FX87 R15.1 · экспериментальная](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/tree/fx87-r15.1-bt) | Bluetooth-аудио и управление Remote одновременно. Только контроллер для **FX87 с DSP R13**. | [Условия установки и BIN](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/blob/fx87-r15.1-bt/README.md) |

Установка Frost Drums не требует обновления педали. R15.1 нельзя устанавливать напрямую на заводскую прошивку. Для прежних версий есть [страница FX87 R14 и Remote 1.2.1](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/blob/FX131-R19-limin/README-R14.md).
