# Сборка GP-5 FX131 RU R16.2

В каталоге Frost находятся изменяемые исходники и тесты, в Remote — Android. В platform-r16 находится подготовленное дерево, использованное при сборке контроллера и DSP, с заголовком IR и заставкой. Для повторного запуска компилятора внешние WAV и GIF не нужны. Изменения в Frost не копируются в platform-r16 автоматически.

Основа Frost — 2cedc5da2a142a0f68c82de9fea57bc2bf3ca90d. Подготовка использовала OpenGP5 ce8417c80e78832c6744a0f606b6049303238699 и media dd399a2a94a2e0dadcd2a0a6188e74aa1a05b9db. Платформа двойного Bluetooth происходит из Frost RU eeb5a9a79431b55b6442e556a1d4b14a24d29832. Включена заставка и микшер этой версии. В контроллер статически включены части библиотек BP1048 SDK 0.1.12 `libBtStack_Std.a`, `libAudioDecoderLibrary.a` и `libDriver.a`. Для сборки загрузи SDK отдельно. Версии проверяются по [контрольным суммам](checks/sdk.sha256).

## Сборка из подготовленного дерева

В Linux x86-64 нужны Bash, Python 3, Git, curl, tar, xz, поддержка запуска 32-битной цепочки Andes и права на использование SDK. Из каталога FX131 или корня распакованного архива выполни команды ниже. Для уже скачанного SDK задай путь в BP1048_SDK и пропусти первые две команды.

```bash
git clone https://github.com/leadercxn/bp1048_sdk_v0.1.12.git bp-sdk
git -C bp-sdk checkout --detach 8105bd864b04995d81c9f9ae77cb158259f39015
export BP1048_SDK="$PWD/bp-sdk/MVsB1_Base_SDK"
pins="$PWD/checks/sdk.sha256"
(cd "$BP1048_SDK" && sha256sum -c "$pins") || exit 1
cd platform-r16
bash release/setup-toolchain.sh
GP5_FIRMWARE=frost bash platform/nds32/build.sh
python3 -B platform/nds32/pack.py
python3 -B platform/dsp/build.py dsp.bin --src responder.c --firmware frost -D AUDIO_PASSTHROUGH -D AUDIO_LEVEL -D RESIDENT_TICK_PATCH
cd ..
python3 -B checks/package.py platform-r16 --firmware-only
```

Итоговый BIN появится в Release. Для R16 используй только полный образ. В промежуточном каталоге out есть отдельный раздел контроллера, он не предназначен для установки на FX87.

## Проверки

Укажи в CC путь к Clang или GCC. Из корня архива запусти команды ниже. У четырёх задержек при нулевых BITS или DEPTH включение стало плавным. Для них тест сравнивает отсчёты после окончания перехода. Для сравнения с FX87 используй параметр `--reference` для `Frost/tests/test_fx131.py` с путём к каталогу Frost-FX87.

```bash
python3 -B Frost/tools/check_repository.py
python3 -B checks/read_legacy.py
python3 -B checks/meters.py
python3 -B checks/chain_131.py
python3 -B Frost/tests/test_fx131.py
(cd Frost/tests && python3 -B -m unittest test_boost_tails)
```

Проверка `checks/startup.py` дополнительно требует два дерева сборки с файлами dsp.bin и build/audit/dsp.elf. Первым аргументом укажи сборку исходной Frost, вторым — FX131. Проверка сопоставляет начальные векторы и переходы, не гарантируя запуск на педали.

## Android

В Windows с Android SDK 34, Build Tools 36.0.0, JDK и Python перейди в `Remote` и выполни `python -B -X utf8 build.py`. Публичный APK появится в каталоге `dist`. См. [инструкцию Remote 1.3.1](Remote/Remote-1.3.1.md). Секретные ключи, частный архив IR2, сторонние SDK и история Git в комплект не включены. Для обновления установленного приложения потребуется тот же локальный ключ подписи.

Оригинальные пять алгоритмов Black Pill принадлежат STM Punk. В документах версии FX87 они занимали номера 68–72. В текущем каталоге их номера 117–121. Уведомления о компонентах этой основы сохранены в каталоге notices.
