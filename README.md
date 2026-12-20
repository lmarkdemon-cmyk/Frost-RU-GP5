# Frost Drums 1.4.0 для Android и Valeton GP-5

[Скачать APK для Android 6.0+](https://raw.githubusercontent.com/lmarkdemon-cmyk/Frost-RU-GP5/refs/heads/drums-1.4.0/downloads/Frost-Drums-1.4.0.apk) · [Инструкция](Frost-Drums-FX87/README.md) · [Исходники](Frost-Drums-FX87/) · [SHA-256](downloads/SHA256SUMS)

В этой ветке собран вариант Frost Remote для репетиций. Приложение устанавливается рядом с обычным Remote и работает без педали. Прошивка для работы драм-машины не нужна.

## Быстрый старт

1. Открой **Быстрая минусовка → Генератор**, задай стиль, тональность, темп и длину либо выбери **Случайная песня**. Для прослушивания нажми **Старт**.
2. В разделе **Песня** расставь куплеты, припевы и соло. В разделе **Гриф** следи за нотами текущего аккорда.
3. Для звучания через FX87 R15.1 выбери **Frost Audio** в настройках Bluetooth телефона. Для управления эффектами отдельно подключи **Frost** в приложении. [Инструкция R15.1](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/tree/fx87-r15.1-bt).

## Послушать

| Фонограмма | Размер | Темп | Длина |
| --- | --- | --- | --- |
| [Рок в ля миноре · WAV](https://raw.githubusercontent.com/lmarkdemon-cmyk/Frost-RU-GP5/refs/heads/drums-1.4.0/downloads/Frost-1.4-Rock-Am-100.wav) | 4/4 | 100 BPM | 1 мин 36 с |
| [Блюз в ля · WAV](https://raw.githubusercontent.com/lmarkdemon-cmyk/Frost-RU-GP5/refs/heads/drums-1.4.0/downloads/Frost-1.4-Blues-A-12-8.wav) | 12/8 | 90 BPM | 1 мин 52 с |

## Возможности

- 120 ритмов, 14 жанров и размеры 4/4, 3/4, 6/8, 12/8 и 7/8. Акустическая установка с [записями Virtuosity Drums](https://github.com/sfzinstruments/virtuosity_drums), синтетические ударные, свинг, сбивки и регулировка живости.
- Бас, ритм-гитара, пианино и синтезатор. Редактор аккордов, транспонирование, конструктор песни, подсказки гамм и пентатоники.
- Запись с микрофона или USB-аудиовхода, лупер на четыре слоя, компенсация задержки и экспорт WAV. Сохрани микс до закрытия сеанса.
- Внешние педали HID и BLE-MIDI с обучением кнопок. Работа зависит от поддержки этих режимов контроллером и Android.

**Статус проверки.** Автоматические тесты звука и редактора прошли на ПК. Запись, интерфейс и работу с внешним футсвитчем на физическом Android-устройстве ещё предстоит проверить.

## Исходники и лицензии

Инструкция по сборке находится в [Frost-Drums-FX87/README.md](Frost-Drums-FX87/README.md). Папка [Frost-Remote-FX87](Frost-Remote-FX87) содержит исходный Remote 1.2.1. Корневые BUILD.md, SHA256SUMS и verify.py относятся к [FX87 R14 и Remote 1.2.1](README-R14.md).

[Благодарности](CREDITS.md) · [Уведомления](THIRD-PARTY-NOTICES.txt) · [Акустические записи и авторы](Frost-Drums-FX87/assets/Virtuosity-Credits.txt) · [CC0](Frost-Drums-FX87/assets/Virtuosity-CC0.txt)
