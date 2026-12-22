# Сборка и проверка

## Проверка опубликованных файлов

В корне проекта выполни `python verify-r14.py` для проверки исходных файлов и каталогов. Для совместной проверки скачай оба BIN с пометкой `limin` и `THIRD-PARTY-NOTICES.txt` из [релиза прошивки](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/releases/tag/FX87-R14-limin). Положи их вместе с [APK версии 1.2.1](https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/releases/download/Remote-1.2.1/Frost-Remote-1.2.1.apk) в один каталог. Выполни `python verify-r14.py путь_к_каталогу`. Скрипт работает локально, проверяет SHA-256 и сверяет раздел контроллера в двух образах. Для отдельного релиза достаточно собственного файла SHA256SUMS из Assets.

## GP-5

Подготовленное дерево [platform-fx87](platform-fx87) содержит исходники контроллера R14 и DSP FX87 R13. Выполни [подготовку среды](platform-fx87/GETTING-STARTED.md) в Linux x86-64 или WSL. Затем из каталога platform-fx87 выполни команды

```sh
bash release/setup-toolchain.sh
mkdir -p build
bash platform/build_firmware.sh frost build/Frost-RU-FX87-R14-full-limin.bin
python3 tools/gp5tool.py check build/Frost-RU-FX87-R14-full-limin.bin
```

Для релиза полная прошивка собрана из двух разделов DSP из FX87 R13 и проверенного приложения R14. Состав полного файла — 0x63, 0x67, 0x62. Отдельный файл контроллера содержит только 0x62. Побайтовая воспроизводимость при независимой сборке на другом компьютере не проверялась.

## Android

Нужны Python 3, JDK с javac и jar, Android SDK Platform 34 и Build Tools 36.0.0. Сборка проверялась в Windows. Скрипт использует локальный ключ Android debug. Ключи не входят в исходники. APK с другой подписью нельзя установить поверх опубликованной версии. Перед удалением приложения сохрани важные локальные данные.

В каталоге Frost-Remote-FX87 выполни

```powershell
python build.py
python test/replay.py
node test/chocolate-vectors.mjs
```

Подписанный APK появится в dist. Публичная версия собирается без параметра `--ir2`. Подробнее о [локальной сборке с личными IR](Frost-Remote-FX87/Remote-1.1.0.md). Для запуска тестов конвертера через `node test/converter.cjs` нужен Node.js с поддержкой zlib.crc32. Прочие тесты включают сценарии для реальной педали. Перед их запуском изучи код и сделай копию данных.
