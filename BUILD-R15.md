# Сборка контроллера FX87 R15.1

Основа — [Frost RU FX87 R14](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/tree/fba02e6eadfc3ab3e248a2911ab568a6e598f868). Для R15 используется готовое дерево `platform-fx87`. Команды из старого файла `BUILD.md` относятся к R14. Повторная генерация дерева из исходников другой версии Frost сотрёт изменения платформы. В Android и DSP правок нет.

## Зависимости

- Linux x86-64 или WSL с поддержкой запуска 32-разрядных программ, Bash, Python 3.10+, Git, sha256sum, xz и tar. Для тестов на ПК нужны GCC и JDK с поддержкой `javac --release 8`.
- [Andes GCC 4.9.4 для NDS32 v3s](https://github.com/andestech/Andes-Development-Kit/releases/download/ast-v3_2_5-release-linux/nds32le-elf-mculib-v3s.txz). Скачивание и проверка SHA-256 описаны в `platform-fx87/release/setup-toolchain.sh`. Для этого контроллера достаточно части Andes. Компилятор ARM не требуется.
- [SDK BP1048 0.1.12](https://github.com/leadercxn/bp1048_sdk_v0.1.12/tree/8105bd864b04995d81c9f9ae77cb158259f39015). В образ контроллера статически включены фрагменты библиотек `libBtStack_Std.a`, `libAudioDecoderLibrary.a`, `libDriver.a`. Их хеши проверяет сборочный скрипт. Исходный архив R15 не содержит сами библиотеки и инструментальную цепочку. Библиотеки SDK в дерево исходников не входят. Для сборки используй указанный коммит SDK. Уведомления проекта и условия для сторонних компонентов приведены в CREDITS.md и THIRD-PARTY-NOTICES.txt.

## Воспроизведение

Распакуй в каталог без пробелов. Выполни из корня R15. Предполагается, что Andes распакован в `platform-fx87/fw-build/andes/v3s` либо его каталог bin уже есть в PATH.

```bash
git clone https://github.com/leadercxn/bp1048_sdk_v0.1.12.git ../bp-sdk
git -C ../bp-sdk checkout --detach 8105bd864b04995d81c9f9ae77cb158259f39015
export BP1048_SDK="$(cd ../bp-sdk/MVsB1_Base_SDK && pwd)"
export PATH="$PWD/platform-fx87/fw-build/andes/v3s/nds32le-elf-mculib-v3s/bin:$PATH"
bash platform-fx87/build-r15.sh
```

Результат находится в `platform-fx87/platform/nds32/out/Frost-RU-FX87-R15.1-BT-experimental-controller.bin`. Только этот упакованный образ предназначен для установщика. Тестовый `app.bin` представляет внутреннее содержимое секции. Сверяй SHA-256 с файлом `SHA256SUMS-R15` в корне. В `SHA256SUMS` сохранены контрольные суммы исходного релиза R14. Скрипт `verify.py` без аргументов проверяет исходники и каталоги. Его необязательный аргумент предназначен для старого комплекта R14.

## Тесты без GP-5

```bash
python3 -B platform-fx87/tools/r15/host_tests.py ../bp-sdk
bash platform-fx87/tools/r15/run_sbc.sh
bash platform-fx87/tools/r15/run_host_iss.sh
```

Для двух последних команд нужен `nds32le-elf-run` из Andes. Симулятор проверяет декодер на потоке от кодера SDK и отдельно проверяет инициализацию Bluetooth без физического радиоблока. В этой сборке компиляция и симуляция выполнены в WSL, упаковка и проверки Python и Java выполнены в Windows. Порядок проверки с телефоном приведён в [REMOTE-R15.md](platform-fx87/tools/r15/REMOTE-R15.md).

## Реализация

- `platform/nds32/bt/r15_radio.c` в дереве платформы связывает общий цикл Bluetooth и два прерывания с настройкой педали. База сопряжений хранится в ОЗУ. Принудительный пропуск Bluetooth при старте выполняется в `main.c`.
- `r15_gatt.c` обслуживает профиль BLE-MIDI Frost. `r15_a2dp.c` принимает данные SBC, декодирует их вне прерывания и передаёт в `bt_pcm.c`. Безопасное чтение байтов в `safe_bits.c` заменяет невыровненное чтение SDK. Исходный драйвер только для BLE сохранён для справки и исключён из компоновки.
- `usb_audio.c` смешивает фоновую дорожку с потоком воспроизведения перед отправкой на DSP R13. Память обмена радиоблока выделена в диапазоне 0x20038000…0x2003FFFF. Стек процессора занимает 16 КиБ. Верхняя граница приложения во флэш-памяти ограничена первым сектором данных 0x13F000.
- `tools/pack_intro.py` выбирает каждый второй кадр `intro.h` и сжимает его. `tools/test_intro.c` сравнивает декодированные пиксели с оригиналом. Протокол диагностики `7E 3F 0F` описан в разделе проверки Remote.
- В архиве сохранены исходные уведомления проекта в `CREDITS.md`, `THIRD-PARTY-NOTICES.txt` и файлах лицензий. Версия инструкции, относящаяся к исходной R14, находится в `README-R14.md`.
