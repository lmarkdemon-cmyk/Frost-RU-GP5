# Сборка и проверка FX134 RU R21.1

В полном образе R21.1 использованы неизменённые DSP и DSP-data из полной FX134 R20L. Вариант для обновления контроллера требует, чтобы эти разделы уже были на педали. Подготовленное дерево **platform-r16** содержит код, который читает компилятор Andes. Папка **Frost** содержит те же заголовки и симулятор. После собственных правок синхронизируй обе копии slot_editor.h, midi_control.h, preset_store.h и firmware/version.h. Унаследованные руководства основного проекта описывают другие конфигурации.

## Инструменты и сборка для GP‑5

Нужны Linux x86‑64 с поддержкой 32-битных программ, Bash, Python 3, nds32le-elf-gcc 4.9.4 для контроллера и Arm GNU Toolchain 14.2.Rel1 (arm-none-eabi-gcc) для DSP. Внешний [BP1048 SDK 0.1.12](https://github.com/leadercxn/bp1048_sdk_v0.1.12/tree/8105bd864b04995d81c9f9ae77cb158259f39015) и компиляторы поставляются отдельно. Нужны права на использование библиотек SDK. Задай BP1048_SDK как абсолютный путь к MVsB1_Base_SDK. Запусти из каталога FX134. Для проверки исходников выполни sha256sum -c SHA256SUMS в этом каталоге.

```bash
set -eu
pins="$PWD/checks/sdk.sha256"
(cd "$BP1048_SDK" && sha256sum -c "$pins")
cd platform-r16
bash release/setup-toolchain.sh
GP5_FIRMWARE=frost bash platform/nds32/build.sh
python3 -B platform/nds32/pack.py
python3 -B platform/dsp/build.py dsp.bin --src responder.c --firmware frost -D AUDIO_PASSTHROUGH -D AUDIO_LEVEL -D RESIDENT_TICK_PATCH
cd ..
python3 -B checks/package.py platform-r16 --firmware-only
sha256sum Release/Frost-RU-FX134-R21.1-full-limin.bin
sha256sum Release/Frost-RU-FX134-R21.1-controller-limin.bin
```

Для сборки только контроллера пропусти команду platform/dsp/build.py и замени --firmware-only на --controller-only. Проверяй только полученный BIN.

SHA‑256 полного образа равна e9a97b76c730f4a40172bc75a15c0226457f075f7acb2453483aa96839414e65. Для сборки разделов DSP в R20L использовался Arm GNU Toolchain под Windows. Контрольная сумма SHA‑256 контроллера R21.1 равна `7600ff0e85061a70607d57b09c94ea1673de8c780a78afc7aa06189108151d74`. При двух сборках использован один и тот же Linux-компилятор в WSL. Bash-массив флагов в локальной копии сценария заменён на эквивалентные позиционные аргументы для Alpine ash. Проверки package.py проверяют адреса flash и RAM, точки входа и включённые функции Bluetooth. После приложения до области файлов остаётся 517 728 байт. Между концом статических данных RAM и границей EM остаётся 14 260 байт.

## Тесты на компьютере

Из каталога FX134 запусти следующие команды. Для проверки достаточно Clang или GCC. Для набора unittest использовался Clang 17. Параметр --storage у run.py позволяет дополнительно проверить локальную копию области из 33 секторов в оперативной памяти. Личные данные в архив не включены.

```bash
export CC=clang
python3 -B checks/r21/run.py Frost ../r21-host
cd Frost
python3 -B -m unittest discover -s tests -p test_flash_presets.py
python3 -B -m unittest discover -s tests -p test_quick_presets.py
python3 -B -m unittest discover -s tests -p test_midi.py
python3 -B -m unittest discover -s tests -p test_preset_client.py
python3 -B tools/clean_build.py --archive ../../r21-test-archive
python3 -B tools/check_repository.py --require-empty-build
```

## Формат

FPST v3 сохраняет размер 436 байт и прежнюю CRC32. Четыре маски по девять бит адресуют постоянные идентификаторы блоков. Отсутствие метки означает старые назначения по позициям. Метка с нулевыми масками сохраняет четыре свободные кнопки.

В первом блоке с числом параметров не более восьми последние восемь неиспользуемых байтов содержат ASCII CP1, затем девять полубайтов с битами A–D для блоков 0–8, начиная с младшего полубайта, и старший полубайт 0xA. Если у всех блоков 9–10 параметров, в байте режима обхода каждого блока бит 0 хранит прежний режим, биты 1–4 хранят A–D, биты 5–7 содержат маркер 101. Он распознаётся только при совпадении во всех девяти блоках. На DSP по-прежнему уходят исходные значения режима обхода и параметров. Группы вступают в силу только после подтверждённой загрузки пресета.

Режим USB MIDI у CHOCOLATE остаётся глобальным. На USB по-прежнему используется проверенный профиль Chocolate Plus Program Change B. На каждую кнопку сохраняется число ожидающих нажатий до обработки группы, на каждый специальный блок ставится до восьми ожидающих импульсов. Устаревшие события кнопок, ожидавшие дольше 1,5 секунды, отбрасываются.

## Проверка экрана R21.1

В checks/r21/display/screens.c перебираются 19 683 комбинации для каждого из двух порядков цепочки. Для каждого блока проверяются отсутствие в группе, включение и выключение. В checks/r21/actions/test.c проверен вывод пикселей после переключения двух пересекающихся групп одной командой MIDI. Команды сборки и модели DSP оставлены от R21.
