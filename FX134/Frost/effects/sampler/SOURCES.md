# Банк SAMPLE

Использованы шесть записей из библиотеки Fart Lab. В локальных manifest.json и SOURCES.txt для них указана лицензия CC0‑1.0. Файлы в таблице приведены в порядке воспроизведения «По кругу».

| Название | WAV в Fart Lab | Исходный файл | Название и автор |
|---|---|---|---|
| Басовый | preset_1_0.wav | 445998.mp3 | [Fart 1 · Breviceps](https://freesound.org/people/Breviceps/sounds/445998/) |
| Хлопок | preset_0_0.wav | 0241.wav | [Flatulence #3 · DenisChardonnet](https://bigsoundbank.com/flatulence-3-s0241.html) |
| Тягучий | preset_0_1.wav | 1031.wav | [Flatulence #4 · Joseph SARDIN](https://bigsoundbank.com/flatulence-4-s1031.html) |
| Короткий | preset_0_3.wav | 874487.mp3 | [Fart - Close recording · Sadiquecat](https://freesound.org/people/Sadiquecat/sounds/874487/) |
| Урчащий | preset_1_1.wav | 445999.mp3 | [Fart 2 · Breviceps](https://freesound.org/people/Breviceps/sounds/445999/) |
| Лягушка | preset_1_2.wav | 558488.mp3 | [small-realpoot110-bullfrog.wav · Jixolros](https://freesound.org/people/Jixolros/sounds/558488/) |

Готовый банк хранится в bank.h в формате IMA ADPCM, моно, 22 050 Гц, 4 бита на отсчёт. Файл bank.json содержит данные для интерфейса. Для воспроизведения и сборки страницы достаточно этих файлов.

Для пересоздания банка из исходной библиотеки потребуется NumPy. Из каталога src выполни `python sampler/encode.py ПУТЬ_К_КАТАЛОГУ_assets/audio`. Скрипт сверяет SHA‑256 оригиналов с манифестом Fart Lab. Оригинальная библиотека в комплект не входит.
