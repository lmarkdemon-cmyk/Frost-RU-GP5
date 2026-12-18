"""Regenerate the GP-5 display dictionary and 5x7 uppercase Russian font.
Only display strings use CP1251. MIDI, bank names and files retain their original encoding.
"""
from pathlib import Path
import re
root=Path(__file__).resolve().parents[1]/'firmware/controller'
# Each two-digit group is one 5-pixel row, high bit on the left.
glyphs={
'А':'0E11111F111111','Б':'1F10101E11111E','В':'1E11111E11111E','Г':'1F101010101010',
'Д':'060A0A0A0A1F11','Е':'1F10101E10101F','Ё':'0A001F101E101F','Ж':'1515150E151515',
'З':'0E11010601110E','И':'11111315191111','Й':'0A041113151911','К':'11121418141211',
'Л':'07090909090911','М':'111B1515111111','Н':'1111111F111111','О':'0E11111111110E',
'П':'1F111111111111','Р':'1E11111E101010','С':'0E11101010110E','Т':'1F040404040404',
'У':'1111110F01010E','Ф':'040E1515150E04','Х':'11110A040A1111','Ц':'12121212121F01',
'Ч':'1111110F010101','Ш':'1515151515151F','Щ':'15151515151F01','Ъ':'1C040407050507',
'Ы':'1111111D15151D','Ь':'1010101E11111E','Э':'0E11010701110E','Ю':'1215151D151512',
'Я':'0F11110F050911'}
strings="""RATE 2|ЧАСТОТА 2
SINE|СИНУС
TRI|ТРЕУГ.
SQUARE|МЕАНДР
SINGLE|ОДИН
SINGLE+|ОДИН+
INVERT|ПРОТИВОФАЗА
INVERT+|ПРОТИВОФАЗА+
3 PHASE|3 ФАЗЫ
3 PHASE+|3 ФАЗЫ+
DUAL|ДВА ГОЛОСА
NORMAL|ОБЫЧНЫЙ
REVERSE|РЕВЕРС
BLACK PILL CHORUS|BLACK PILL ХОРУС
BLACK PILL FLANGER|BLACK PILL ФЛЭНЖЕР
BLACK PILL VIBRATO|BLACK PILL ВИБРАТО
BLACK PILL TREMOLO|BLACK PILL ТРЕМОЛО
BLACK PILL DELAY|BLACK PILL ЭХО
SWEEP WIDTH IN MS|РАЗМАХ В МС
SECOND LFO RATE IN HZ|ЧАСТОТА ВТОРОГО ГЕН. В ГЦ
REVERSE BOUNCES BACK|ХОД ВПЕРЁД И НАЗАД
GLOBAL SETTINGS|ОБЩИЕ НАСТРОЙКИ
AUDIO|ЗВУК
DISPLAY|ЭКРАН
SYSTEM|СИСТЕМА
LANGUAGE|ЯЗЫК
RUSSIAN|РУССКИЙ
AUDIO / GLOBAL EQ|ЗВУК / ЭКВАЛАЙЗЕР
GLOBAL EQ|ОБЩИЙ ЭКВАЛАЙЗЕР
TAP TEMPO|ТЕМП
INPUT GAIN|УСИЛЕНИЕ ВХОДА
OUTPUT LEVEL|ГРОМКОСТЬ
OUTPUT MODE|РЕЖИМ ВЫХОДА
CAB OVERRIDE|ОБХОД КАБИНЕТОВ
BRIGHTNESS|ЯРКОСТЬ
HOME SCREEN|ГЛАВНЫЙ ЭКРАН
SETLIST HOLD|УДЕРЖАНИЕ
VERSION|ВЕРСИЯ
RESET SETTINGS|СБРОС НАСТРОЕК
FACTORY RESET|ПОЛНЫЙ СБРОС
GLOBAL BASS|НИЗКИЕ
GLOBAL MIDDLE|СРЕДНИЕ
GLOBAL TREBLE|ВЫСОКИЕ
TAP NOTE|ДЛИТЕЛЬНОСТЬ
TEMPO LIGHT|ИНДИКАТОР ТЕМПА
TAP TARGET|ОБЛАСТЬ
BACK|НАЗАД
FOOTSWITCH|ПЕДАЛЬ
FIRMWARE|ПРОШИВКА
DIRECT MONITORING|ПРЯМОЙ МОНИТОРИНГ
LED ON|ЦВЕТ ВКЛ
LED OFF|ЦВЕТ ВЫКЛ
SIGNAL CHAIN|ВИД ЦЕПИ
STEREO|СТЕРЕО
MONO|МОНО
ON|ВКЛ
OFF|ВЫКЛ
SETLIST|СЕТ-ЛИСТ
PRESET|ПРЕСЕТ
STOMP|БЛОК
CHAIN|ЦЕПЬ
PREV PART|ПРЕД. ЧАСТЬ
TUNER|ТЮНЕР
DOTTED 1/8|1/8 С ТОЧ.
GLOBAL|ВСЕ
SELECTED|ВЫБРАННЫЙ
SMALL|МЕЛКИЙ
MEDIUM|СРЕДНИЙ
LARGE|КРУПНЫЙ
MINT|МЯТНЫЙ
GREEN|ЗЕЛЁНЫЙ
BLUE|СИНИЙ
ICE|ЛЕДЯНОЙ
PURPLE|ФИОЛЕТОВЫЙ
PINK|РОЗОВЫЙ
RED|КРАСНЫЙ
ORANGE|ОРАНЖЕВЫЙ
YELLOW|ЖЁЛТЫЙ
WHITE|БЕЛЫЙ
EFFECT|ПО ЭФФЕКТУ
DARK|ПОГАШЕН
DIM RED|ТУСКЛ. КРАСН.
DIM BLUE|ТУСКЛ. СИНИЙ
DIM WHITE|ТУСКЛ. БЕЛЫЙ
DIM EFFECT|ТУСКЛ. FX
VALUE|ЗНАЧ.
EDIT|ПРАВ.
PRESS TO OPEN|НАЖАТЬ ДЛЯ ВХОДА
SETLIST VIEW ONLY|ТОЛЬКО ДЛЯ СЕТ-ЛИСТА
STOMP VIEW ONLY|ТОЛЬКО НА ЭКРАНЕ БЛОК
TAP SETS EVERY TEMPO FX|ТЕМП ДЛЯ ВСЕХ ЭФФЕКТОВ
TAP SETS SELECTED FX|ТЕМП ВЫБРАННОГО ЭФФЕКТА
PRESS TO SAVE AND EXIT|НАЖАТЬ: СОХРАНИТЬ И ВЫЙТИ
PRESS TO GO BACK|НАЖАТЬ: НАЗАД
REALLY ERASE PRESETS|ТОЧНО СТЕРЕТЬ ПРЕСЕТЫ,
ERASE EVERYTHING|СТЕРЕТЬ ВСЕ ДАННЫЕ?
SETTINGS TO DEFAULTS|СБРОСИТЬ НАСТРОЙКИ?
AMP MODELS AND IRS|МОДЕЛИ УСИЛИТЕЛЕЙ И IR?
CANCEL|ОТМЕНА
YES: ERASE ALL|ДА: СТЕРЕТЬ ВСЁ
YES|ДА
YES: RESET|ДА: СБРОСИТЬ
CANNOT BE UNDONE|ОТМЕНИТЬ БУДЕТ НЕЛЬЗЯ
PRESETS ARE KEPT|ПРЕСЕТЫ СОХРАНЯТСЯ
PRESETS|ПРЕСЕТЫ
NO PRESET|НЕТ ПРЕСЕТА
PARA: PRESET  FOOT: CTL|PARA: ПРЕСЕТ  ПЕДАЛЬ: CTL
PARA: PRESET  CTL: EMPTY|PARA: ПРЕСЕТ  CTL: ПУСТО
UPDATING|ОБНОВЛЕНИЕ
PLEASE WAIT|ПОДОЖДИТЕ
NO SETLIST|НЕТ СЕТ-ЛИСТА
ADD SONGS ON WEBSITE|ДОБАВЬТЕ ПЕСНИ НА САЙТЕ
PRESET MISSING / LOAD FAIL|ПРЕСЕТ НЕ ЗАГРУЖЕН
TAP NEXT / PARA SONG|ПЕДАЛЬ: ДАЛЕЕ  PARA: ПЕСНЯ
PARA: FX  FOOT: CTL|PARA: FX  ПЕДАЛЬ: CTL
PARA: FX  FOOT: BYPASS|PARA: FX  ПЕДАЛЬ: ОБХОД
DRUM MODE|РИТМ-МАШИНА
LOOP MODE|ЛУПЕР
READY|ГОТОВО
REC|ЗАПИСЬ
DUB|НАЛОЖ.
PLAY|ИГРАЕТ
COUNT|ОТСЧЁТ
DRUMS|УДАРНЫЕ
TRACK|ТРЕК
SECTION|ЧАСТЬ
CHAIN TOO BIG|ЦЕПЬ СЛИШКОМ ВЕЛИКА
DSP LIMIT|ПРЕДЕЛ DSP
REMOVE AN EFFECT|УДАЛИТЕ ЭФФЕКТ
TAP ON THE BEAT|НАЖИМАЙТЕ В ТАКТ
GLOBAL TAP TEMPO|ОБЩИЙ ТЕМП
UNSAVED|НЕ СОХРАНЁН
TYPE: CATEGORY|ТИП: КАТЕГОРИЯ
PARA: CATEGORY / OPEN|PARA: ВЫБОР / ОТКРЫТЬ
PARA: SELECT MODEL|PARA: ВЫБОР МОДЕЛИ
SAVE CURRENT PRESET|СОХРАНИТЬ ПРЕСЕТ
PARA: SELECT / OPEN|PARA: ВЫБОР / ОТКРЫТЬ
OVERWRITE THIS PRESET?|ПЕРЕЗАПИСАТЬ ПРЕСЕТ?
SAVE CURRENT SOUND?|СОХРАНИТЬ ЭТОТ ЗВУК?
REPLACE ALL EDITS?|ЗАМЕНИТЬ ВСЕ ПРАВКИ?
EMPTY PRESET|ПУСТОЙ ПРЕСЕТ
LOAD|ЗАГРУЗИТЬ
SAVE|СОХРАНИТЬ
SAVED IN THE PEDAL|ХРАНИТСЯ В ПЕДАЛИ
MUTE|ТИХО
TYPE|ТИП
POSITION|ПОЗИЦИЯ
ACTIVE|АКТИВЕН
ENABLE|ВКЛ
DISABLE|ВЫКЛ
REMOVE EFFECT|УДАЛИТЬ FX
CONFIRM?|УДАЛИТЬ?
BUILT IN|ВСТРОЕННЫЙ
UNAVAILABLE|НЕДОСТУПЕН
EMPTY|ПУСТО
PARA: ON/OFF / PRESS: BACK|PARA: ВКЛ/ВЫКЛ  НАЖ: НАЗАД
PRESS: REMOVE / TURN: NO|НАЖ: УДАЛИТЬ  ПОВОРОТ: НЕТ
PRESS TO CONFIRM|НАЖАТЬ ДЛЯ ПОДТВЕРЖДЕНИЯ
PARA: SELECT / EDIT|PARA: ВЫБОР / ПРАВКА
FACTORY SETUP FAILED|ОШИБКА ИНИЦИАЛИЗАЦИИ
SAVING / WAIT|СОХРАНЕНИЕ
SAVE FAILED|ОШИБКА СОХРАНЕНИЯ
LOADING / WAIT|ЗАГРУЗКА
LOAD FAILED|ОШИБКА ЗАГРУЗКИ
DSP ERROR|ОШИБКА DSP
SYNC BUSY|СИНХРОНИЗАЦИЯ
SYNC ROUTE|НАСТРОЙКА ЦЕПИ
SYNC WAIT|ОЖИДАНИЕ СВЯЗИ
ROUTE CHANGED|ЦЕПЬ ИЗМЕНЕНА
EDIT REJECTED|ПРАВКА ОТКЛОНЕНА
DSP READ ONLY|DSP: ТОЛЬКО ЧТЕНИЕ
OVERDRIVE|ОВЕРДРАЙВ
DISTORTION|ДИСТОРШН
DELAY|ЗАДЕРЖКА
REVERB|РЕВЕРБЕРАЦИЯ
MODULATION|МОДУЛЯЦИЯ
DYNAMICS / EQ|ДИНАМИКА / ЭКВАЛАЙЗЕР
UTILITY / CAB|СЕРВИС / КАБИНЕТ
AMP / CAPTURE|УСИЛИТЕЛИ / СНИМКИ
PITCH|ВЫСОТА ТОНА
DYNAMICS|ДИНАМИКА
UTILITY|СЕРВИС
AMP|УСИЛИТЕЛЬ
CAB IR|ИМПУЛЬС IR
LEVEL|УРОВЕНЬ
VOLUME|ГРОМКОСТЬ
GAIN|УСИЛЕНИЕ
DRIVE|ДРАЙВ
TONE|ТЕМБР
MIX|БАЛАНС
SUSTAIN|СУСТЕЙН
BLEND|БАЛАНС
TIME|ВРЕМЯ
RATE|ЧАСТОТА
SPEED|СКОРОСТЬ
DEPTH|ГЛУБИНА
FEEDBACK|ОБР. СВЯЗЬ
BASS|НИЗКИЕ
MIDDLE|СРЕДНИЕ
MID|СЕРЕДИНА
TREBLE|ВЫСОКИЕ
MODE|РЕЖИМ
MODEL|МОДЕЛЬ
ATTACK|АТАКА
RELEASE|СПАД
DECAY|ЗАТУХАНИЕ
FREQ|ЧАСТОТА
FILTER|ФИЛЬТР
RANGE|ДИАПАЗОН
SENS|ЧУВСТВ.
THRESHOLD|ПОРОГ
OUTPUT|ВЫХОД
INPUT|ВХОД
RATIO|СТЕПЕНЬ
PICKUP|ДАТЧИК
SHAPE|ФОРМА
PRESENCE|ПРИСУТСТВИЕ
BRIGHT|ЯРКОСТЬ
DAMP|ДЕМПФЕР
BALANCE|БАЛАНС
SIZE|РАЗМЕР
LOW CUT|СРЕЗ НЧ
HIGH CUT|СРЕЗ ВЧ
WIDTH|ШИРИНА
DRY|ИСХОДНЫЙ
WET|ЭФФЕКТ
DELAY TIME IN MS|ВРЕМЯ ЗАДЕРЖКИ В МС
SPEED IN HZ|ЧАСТОТА В ГЦ
HIGHER = BRIGHTER|БОЛЬШЕ = ЯРЧЕ
HIGHER = MORE REPEATS|БОЛЬШЕ ПОВТОРОВ
HIGHER = MORE DRIVE|БОЛЬШЕ ПЕРЕГРУЗА
0 DRY / HIGHER ADDS WET|0 = ЧИСТЫЙ СИГНАЛ
50 = UNITY / NOMINAL|50 = НОМИНАЛ
25 = UNITY GAIN|25 = БЕЗ УСИЛЕНИЯ
EFFECT LEVEL / DRY STAYS|УРОВЕНЬ ЭФФЕКТА
AGE|ИЗНОС
BIAS|СМЕЩЕНИЕ
BITS|БИТЫ
BODY|КОРПУС
BOOST|БУСТ
COLOR|ОКРАСКА
CUT|СРЕЗ
DIST|ПЕРЕГРУЗ
DROP|ПОНИЖЕНИЕ
DWELL|ПОСЫЛ
E.LEVEL|ЭФФЕКТ
ECHO|ЭХО
EXP|ЭКСПР.
F.BACK|ОБР. СВЯЗЬ
FOOT|ПЕДАЛЬ
FUZZ|ФУЗЗ
HI THR|ПОРОГ ВЧ
HIGH|ВЫСОКИЕ
HOLD|УДЕРЖАНИЕ
INTENS|ГЛУБИНА
LOW|НИЗКИЕ
LOW THR|ПОРОГ НЧ
MANUAL|ВРУЧНУЮ
MASTER|МАСТЕР
MATRIX|МАТРИЦА
MID FREQ|ЧАСТОТА СЧ
MID THR|ПОРОГ СЧ
OCT UP|ОКТ. ВВЕРХ
PEAK|ПИК
PEDAL|ПЕДАЛЬ
QUALITY|КАЧЕСТВО
REGEN|ОБР. СВЯЗЬ
REPEAT|ПОВТОР
RESO|РЕЗОНАНС
RISE|ПОДЪЁМ
SLOPE|КРУТИЗНА
STAGES|КАСКАДЫ
SUB|СУБ
SUB OCT|СУБОКТАВА
TAIL|ХВОСТ
THRESH|ПОРОГ
TOP|ВЕРХ
VOICE|ГОЛОС
VOL|ГРОМКОСТЬ
VOWEL 1|ГЛАСНАЯ 1
VOWEL 2|ГЛАСНАЯ 2
WAVE|ВОЛНА
WOW|ДЕТОНАЦИЯ
0 DRUM / 100 HORN|0 БАРАБАН / 100 РУПОР
0 DRY / 100 ACOUSTIC|0 ЧИСТЫЙ / 100 АКУСТИКА
0 DRY / 100 COMPRESSED|0 ЧИСТЫЙ / 100 СЖАТЫЙ
0 DRY / 100 CRUSHED|0 ЧИСТЫЙ / 100 БИТКРАШЕР
0 DRY / 100 WAH|0 ЧИСТЫЙ / 100 ВАУ
0 DRY / 100 WET|0 ЧИСТЫЙ / 100 ЭФФЕКТ
0 TRIANGLE / 100 SQUARE|0 ТРЕУГОЛЬНИК / 100 МЕАНДР
0.71 = BUTTERWORTH|0.71 = БАТТЕРВОРТ
1 = NO COMPRESSION|1 = БЕЗ СЖАТИЯ
100 = DROPPED ONLY|100 = ТОЛЬКО ПОНИЖЕННЫЙ
250 / 2500 HZ CROSSOVERS|СРЕЗЫ 250 / 2500 ГЦ
50 = FLAT|50 = РОВНО
50 = FLAT BAND LEVEL|50 = ПОЛОСА БЕЗ ИЗМЕНЕНИЙ
50 = UNITY|50 = БЕЗ УСИЛЕНИЯ
50 = UNITY / APPROX OF NAM|50 = НОМИНАЛ / МОДЕЛЬ NAM
50 = UNITY VOLUME|50 = ТА ЖЕ ГРОМКОСТЬ
50 FLAT / 100 + 100 = SAW|50 РОВНО / 100+100 ПИЛА
ACTIVE EQ DB / 0 = FLAT|АКТИВНЫЙ EQ / 0 = РОВНО
AMP HEAD ONLY / ADD IR CAB|УСИЛИТЕЛЬ БЕЗ КАБИНЕТА
ASYMMETRIC CLIPPING|АСИММЕТРИЧНОЕ ОГРАНИЧЕНИЕ
ATTACK TIME MS|ВРЕМЯ АТАКИ В МС
ATTACK/RELEASE BY PICKUP|АТАКА И СПАД ПО ДАТЧИКУ
BAND GAIN DB / 0 = FLAT|ПОЛОСА В ДБ / 0 = РОВНО
BLOCK ADDS FEEDBACK|БЛОК ДАЁТ ОБРАТНУЮ СВЯЗЬ
BODY MODEL / CLEAN INPUT|МОДЕЛЬ КОРПУСА / ЧИСТЫЙ
BODY RESONANCE|РЕЗОНАНС КОРПУСА
BOOST / I CLASSIC / II SCOOPED|I КЛАССИКА / II СРЕЗ СЧ
CAPTURE SLOT / 0 = DEFAULT|СЛОТ / 0 = ВСТРОЕННЫЙ
CARRIER FREQUENCY HZ|ЧАСТОТА НЕСУЩЕЙ В ГЦ
CHANNEL / BRT = BRIGHT CAP|КАНАЛ / BRT = ЯРЧЕ
CLEAN GAIN DB|ЧИСТОЕ УСИЛЕНИЕ В ДБ
CUTOFF FREQUENCY HZ|ЧАСТОТА СРЕЗА В ГЦ
CW BRIGHTER: RAT REVERSED|ВПРАВО ЯРЧЕ / RAT НАОБОРОТ
DARK TO BRIGHT|ОТ ТЁМНОГО К ЯРКОМУ
DB PER OCTAVE|ДБ НА ОКТАВУ
DELAY TIME MS|ВРЕМЯ ЗАДЕРЖКИ В МС
DOWN BY HALF STEPS|ВНИЗ ПО ПОЛУТОНАМ
DRY LEVEL|УРОВЕНЬ ЧИСТОГО ЗВУКА
ECHOES ALTERNATE L / R|ЭХО ПОПЕРЕМЕННО В Л / П
ENVELOPE DRIVEN WAH|ВАУ ПО ОГИБАЮЩЕЙ
ENVELOPE RELEASE MS|СПАД ОГИБАЮЩЕЙ В МС
FADE-IN TIME MS|ВРЕМЯ НАРАСТАНИЯ В МС
FEEDBACK / RESONANCE|ОБРАТНАЯ СВЯЗЬ / РЕЗОНАНС
FEWER = HARSHER|МЕНЬШЕ = РЕЗЧЕ
FIXED POSITION IN MANUAL|РУЧНАЯ ФИКСАЦИЯ ПОЗИЦИИ
FREEZE LOOP OF LAST TIME|ЗАЦИКЛИТЬ ПОСЛЕДНЕЕ ЭХО
FROST MULTIBAND / NOT MDP|МНОГОПОЛОСНЫЙ FROST
FUZZ OR BOOST GAIN|УСИЛЕНИЕ ФУЗЗА ИЛИ БУСТА
GUITAR / 0 = BASS ONLY|ГИТАРА / 0 = ТОЛЬКО БАС
HEEL 0 / TOE 100|ПЯТКА 0 / НОСОК 100
HIGH GAIN DISTORTION|СИЛЬНЫЙ ПЕРЕГРУЗ
HIGHER = DARKER POWER TONE|ВЫШЕ = ТЕМНЕЕ ОКОНЕЧНИК
HIGHER = DARKER REPEATS|ВЫШЕ = ТЕМНЕЕ ПОВТОРЫ
HIGHER = DEEPER|ВЫШЕ = ГЛУБЖЕ
HIGHER = DEEPER SWEEP|ВЫШЕ = БОЛЬШЕ РАЗМАХ
HIGHER = LONGER TAIL|ВЫШЕ = ДЛИННЕЕ ХВОСТ
HIGHER = MORE BASS CUT|ВЫШЕ = МЕНЬШЕ НИЗКИХ
HIGHER = MORE GATING|ВЫШЕ = СИЛЬНЕЕ ГЕЙТ
HIGHER = MORE SQUASH|ВЫШЕ = БОЛЬШЕ СЖАТИЕ
HIGHER = MORE SUPPRESSION|ВЫШЕ = БОЛЬШЕ ПОДАВЛЕНИЕ
HIGHER = QUIETER NOTES SWELL|ВЫШЕ = СЛЫШНЕЕ ТИХИЕ НОТЫ
HIGHER = SLOWER RELEASE|ВЫШЕ = МЕДЛЕННЕЕ СПАД
HOLD = MOMENTARY FOOT|HOLD: ПОКА НАЖАТА ПЕДАЛЬ
HP: MORE GAIN AND MIDS|HP: БОЛЬШЕ ДРАЙВА И СЧ
HUMAN MODE VOWEL|ГЛАСНАЯ В РЕЖИМЕ HUMAN
INPUT DRIVE DB / 0 = AS CAPTURED|ВХОД В ДБ / 0 = ОРИГИНАЛ
MAXIMUM NOISE ATTENUATION|МАКС. ОСЛАБЛЕНИЕ ШУМА
MIDDLE = SCOOPED MIDS|В ЦЕНТРЕ СРЕЗ СЕРЕДИНЫ
MIDDLE CENTRE HZ|ЦЕНТР СЕРЕДИНЫ В ГЦ
MODE CHANGE RESTARTS TAIL|СМЕНА РЕЖИМА СБРОСИТ ХВОСТ
MODULATION DEPTH|ГЛУБИНА МОДУЛЯЦИИ
MODULATION SPEED IN HZ|ЧАСТОТА МОДУЛЯЦИИ В ГЦ
MONO TAPE ECHO|ЛЕНТОЧНОЕ ЭХО МОНО
MUTE: BLOCK ON = SILENCE|ВКЛЮЧЕННЫЙ БЛОК ГЛУШИТ
NUMBER OF PHASE STAGES|ЧИСЛО КАСКАДОВ ФАЗЕРА
OCTAVE DOWN / SINGLE NOTES|ОКТАВА ВНИЗ / ОДНА НОТА
OCTAVE UP / EXPERIMENTAL|ОКТАВА ВВЕРХ / ТЕСТ
ON = EXPRESSION PEDAL CC 11|ВКЛ: ПЕДАЛЬ ЭКСПР. CC 11
ON: RANGE IS MANUAL SWEEP|ВКЛ: РУЧНОЙ ДИАПАЗОН
ON: RINGS OUT WHEN OFF|ХВОСТ ПОСЛЕ ВЫКЛЮЧЕНИЯ
OUTPUT LEVEL DB|УРОВЕНЬ ВЫХОДА В ДБ
OUTPUT TRIM / 50 = NOMINAL|ВЫХОД / 50 = НОМИНАЛ
PICK ATTACK / UPPER HARMONICS|АТАКА И ВЕРХНИЕ ГАРМОНИКИ
POWER DRIVE AND VOLUME|ДРАЙВ И ГРОМКОСТЬ
PREAMP DRIVE|ДРАЙВ ПРЕДУСИЛИТЕЛЯ
RECORDING SATURATION|НАСЫЩЕНИЕ ЗАПИСИ
RELEASE TIME MS|ВРЕМЯ СПАДА В МС
RESONANCE / 50 = CLASSIC|РЕЗОНАНС / 50 = КЛАССИКА
ROTOR SPEED / GLIDES|СКОРОСТЬ РОТОРА / ПЛАВНО
SAMPLE RATE KHZ|ЧАСТОТА ВЫБОРКИ В КГЦ
SEND INTO SPRINGS|ПОСЫЛ НА ПРУЖИНЫ
SIGNED RESONANCE|РЕЗОНАНС СО ЗНАКОМ
STEREO SPREAD / MONO OUT = DELAY|СТЕРЕО / МОНО = ЗАДЕРЖКА
SUB OCTAVE / EXPERIMENTAL|СУБОКТАВА / ТЕСТ
SWEEP CENTRE POSITION|ЦЕНТР ДИАПАЗОНА
TEMPO MODE RATE HZ|ЧАСТОТА ТЕМПА В ГЦ
TIME BETWEEN ECHOES MS|ИНТЕРВАЛ МЕЖДУ ЭХО В МС
TIME TO FULL DEPTH|ВРЕМЯ ДО ПОЛНОЙ ГЛУБИНЫ
TONE STACK|ТЕМБРОБЛОК
TREBLE LIFT|ПОДЪЁМ ВЫСОКИХ
TS9: HOTTER BRIGHTER OUT|TS9: ГРОМЧЕ И ЯРЧЕ
UNLATCH: ON WHILE HELD|ВКЛЮЧЕНО ПРИ УДЕРЖАНИИ
UPPER AMP RESPONSE|ОТКЛИК ВЫСОКИХ ЧАСТОТ
VIBRATO = WET ONLY|ВИБРАТО БЕЗ ЧИСТОГО ЗВУКА
VINTAGE FOOT PHASER STYLE|ВИНТАЖНЫЙ ФАЗЕР С ПЕДАЛЬЮ
SHIMMER|ШИММЕР
STANDARD|СТАНДАРТ
ENHANCED|УЛУЧШ.
FALL|СПАД
BYPASS|ОБХОД
MOMENT|ПОКА НАЖАТА
LATCH|ФИКСАЦИЯ
STD|СТАНД.
HQ|ВЫСОКОЕ
FREEZE PAD|ЗАМОРОЗКА ЗВУКА
SHIMMER REVERB|ШИММЕР
TAPE SATURATOR|НАСЫЩЕНИЕ ЛЕНТЫ
FREEZES THE LAST 186 MS|ЗАХВАТ ПОСЛЕДНИХ 186 МС
FADE IN 10 MS .. 2 S|ВХОД ОТ 10 МС ДО 2 С
FADE OUT 20 MS .. 4 S|СПАД ОТ 20 МС ДО 4 С
HIGHER = BRIGHTER PAD|ВЫШЕ = ЯРЧЕ ЗВУК
PAD OVER THE DRY GUITAR|ГРОМКОСТЬ ПОДЛОЖКИ
FOOTSWITCH: LATCH / HOLD|ПЕДАЛЬ: ФИКС./УДЕРЖАНИЕ
WOW AND FLUTTER DEPTH|ГЛУБИНА ДЕТОНАЦИИ"""
def generate():
    lines=['/* Generated by tools/pedal_ru.py. Do not edit byte literals by hand. */',
           '#ifndef FROST_RU_TABLE_H','#define FROST_RU_TABLE_H',
           'static const uint8_t frost_cyrillic[33][5]={']
    for ch in 'АБВГДЕЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯЁ':
        rows=bytes.fromhex(glyphs[ch])
        assert len(rows)==7 and max(rows)<32
        cols=[sum(((v>>(4-x))&1)<<y for y,v in enumerate(rows)) for x in range(5)]
        lines.append('    {'+','.join(map(str,cols))+'}, /* '+ch+' */')
    lines+=['};','#ifdef FROST_SLOT_EDITOR','static const struct {const char *en,*ru;} frost_words[]={']
    seen=set()
    for en,ru in sorted(line.split('|') for line in strings.splitlines()):
        assert en not in seen and len(ru)<=26 and re.fullmatch(r'[А-ЯЁA-Z0-9 .,?:=+/-]+',ru), (en,ru)
        seen.add(en)
        raw=''.join(chr(b) if b<128 else chr(92)+format(b,'03o') for b in ru.encode('cp1251'))
        lines.append('    {"'+en+'","'+raw+'"}, /* '+ru.strip()+' */')
    lines+=['};','#endif','#endif','']
    return '\n'.join(lines)
if __name__=='__main__':
    (root/'ru_table.h').write_bytes(generate().encode('utf8'))
