"""Russian GP-5 recovery assistant. Launch via START.cmd under embedded Python."""
from contextlib import contextmanager, redirect_stdout
from datetime import datetime
from hashlib import sha256
from pathlib import Path
from types import SimpleNamespace
from urllib.request import Request, urlopen
from zipfile import ZipFile
import ctypes
import io
import json
import os
import socket
import subprocess
import sys

ROOT = Path(__file__).resolve().parent
GUIDE = "https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/blob/main/docs/GP5-ST-Link-tickfix-RU.md"
RELEASE = "https://github.com/lmarkdemon-cmyk/Frost-RU-GP5/releases/tag/FX87-R8-limin"
TREM_SHA = "ae92a73eff2d6d0046400711395615859b9b8fb3b61a04a9b2d35461b8215691"
OPEN = "OpenGP5-5fc720880d3a4d7a786b617072f3494a33e40bf8"
TOOLS = ("gp5tool.py", "j7_nudge.py", "gp5_link.py", "gp5_proto.py", "htfw.py")


class Stop(Exception):
    """An unmet prerequisite or a deliberate user stop."""


def require(test, message):
    if not test:
        raise Stop(message)


def prompt(message, expected=""):
    print("\n" + message)
    hint = "Enter — дальше, 0 — выйти" if not expected else f"Введите {expected} для подтверждения, иначе выход"
    require(input(hint + " > ").strip().upper() == expected, "Остановлено пользователем.")


def unpack(name, item, work):
    ext = ".zip" if name in ("opengp5", "openocd") else ".whl"
    archive = ROOT / "cache" / (name + ext)
    data = archive.read_bytes() if archive.exists() else b""
    if sha256(data).hexdigest() != item["sha256"]:
        print("  Загрузка:", name)
        with urlopen(Request(item["url"], headers={"User-Agent": "FrostRU-J7/1.0"}), timeout=90) as r:
            data = r.read(16 * 1024 * 1024)
        require(sha256(data).hexdigest() == item["sha256"],
                "Не совпал SHA-256 для " + name + ". Не используйте этот архив.")
        archive.write_bytes(data)
    with ZipFile(io.BytesIO(data)) as z:
        if name == "opengp5":
            for f in TOOLS:
                z.extract(f"{OPEN}/tools/{f}", work)
            z.extract(f"{OPEN}/docs/flasher/firmware/GP-5_tremolo.bin", work)
        else:
            z.extractall(work)
    print("  OK  " + name)


def prepare(work):
    print("Проверка компонентов и образа Tremolo 1.3.0")
    sources = json.loads((ROOT / "sources.json").read_text(encoding="utf-8"))
    for key in ("opengp5", "openocd", "packaging", "mido", "python-rtmidi"):
        unpack(key, sources[key], work)
    sys.path[:0] = [str(work / OPEN / "tools"), str(work)]
    import gp5tool as gp
    import j7_nudge as j7
    import mido
    import rtmidi

    # Do not inherit a Bluetooth port, test harness or another MIDI backend.
    for var in list(os.environ):
        if var.startswith("GP5_"):
            del os.environ[var]
    mido.set_backend("mido.backends.rtmidi", load=True)
    ocd = work / "xpack-openocd-0.12.0-7" / "bin" / "openocd.exe"
    probe = subprocess.run([str(ocd), "--version"], cwd=ocd.parent, capture_output=True, timeout=12)
    require(probe.returncode == 0 and b"0.12.0" in probe.stdout + probe.stderr,
            "Не запускается OpenOCD 0.12. Проверьте версию Windows и распаковку.")
    blob = (work / OPEN / "docs" / "flasher" / "firmware" / "GP-5_tremolo.bin").read_bytes()
    sections = verified_image(gp, blob)
    print("  OK  Tremolo 1.3.0, только DSP и приложение. Файлы готовы.")
    return Hardware(gp, j7, ocd, sections)


def verified_image(gp, blob):
    require(sha256(blob).hexdigest() == TREM_SHA, "Не совпал SHA-256 Tremolo.")
    sections, _ = gp.inspect(blob)
    require([(t, len(data)) for t, data in sections] == [(0x63, 49992), (0x62, 70904)],
            "Неожиданные разделы образа. Запись запрещена.")
    return sections


@contextmanager
def stay_awake():
    """Keep Windows awake during the session without changing its power plan."""
    set_state = ctypes.windll.kernel32.SetThreadExecutionState
    require(set_state(0x80000001), "Не удалось запретить автоматический сон.")
    try:
        yield
    finally:
        set_state(0x80000000)


class Hardware:
    def __init__(self, gp, j7, ocd, sections):
        self.gp, self.j7, self.ocd, self.sections = gp, j7, ocd, sections
        self.directory = ROOT / "reports" / datetime.now().strftime("%Y%m%d-%H%M%S-%f")
        self.table = self.directory / "j7-vector-table.bin"
        self.table_digest = None
        self.ports = gp.MidiPorts()

    def log(self, text):
        self.directory.mkdir(parents=True, exist_ok=True)
        with (self.directory / "status.txt").open("a", encoding="utf-8") as f:
            f.write(str(text).replace(str(self.directory), "[reports]") + "\n")

    def devices(self):
        return [p for p in self.ports.names() if self.gp.is_pedal_port(p)]

    def mode(self, expected):
        devices = self.devices()
        require(len(devices) == 1,
                "Нужна ровно одна GP-5 на USB. Проверьте кабель и закройте MIDI-редакторы.")
        name, mode = self.gp.find(self.ports)
        self.log("USB: " + str(mode))
        require(name == devices[0] and mode == expected,
                f"Нужен режим «{expected}», получен «{mode or 'нет ответа'}». Проверьте USB и режим запуска.")

    def disconnected(self):
        require(not self.devices(), "GP-5 всё ещё видна по USB. Проверка после отключения не завершена.")

    def debug(self, action):
        self.mode(self.gp.MODE_STOCK if action == "save" else self.gp.MODE_LOADER)
        if action != "save":
            require(self.table_digest and sha256(self.table.read_bytes()).digest() == self.table_digest,
                    "Копия таблицы отсутствует или изменилась. Начните с обычной загрузки.")
        # Use the stock J7 script and its checks, with a free local Tcl port.
        with socket.socket() as sock:
            sock.bind(("127.0.0.1", 0))
            port = sock.getsockname()[1]
        result = io.StringIO()
        with redirect_stdout(result):
            rc = self.j7.main([action, "--adapter", "st-link", "--table", str(self.table),
                               "--openocd", str(self.ocd), "--port", str(port)])
        output = result.getvalue()
        self.log(output)
        target = {"save": "Saved a clean copy", "check": "is stalled the known way",
                  "nudge": "timer counts again"}[action]
        if rc != 0 or target not in output:
            print(output.strip())
            raise Stop("J7: проверка не пройдена. Проверьте драйвер ST-Link, режим и проводку.\n"
                       "Если зависание не подтверждено или загрузчик другой, не продолжайте.")
        if action == "save":
            require(self.j7.load_saved(self.table) is not None, "Нет действительной таблицы DSP.")
            self.table_digest = sha256(self.table.read_bytes()).digest()

    def flash(self):
        self.mode(self.gp.MODE_LOADER)
        print("Идёт запись Tremolo. Не закрывайте окно и не отключайте питание.")
        last = [None]

        def progress(name, sent, count):
            mark = (name, 10 * (10 * sent // count))
            if last[0] != mark:
                last[0] = mark
                print(f"  {name}  {mark[1]}%")

        # Use the exact in-memory sections inspected earlier. No user-selected file.
        mode = self.gp.flash(self.ports, self.sections, print, progress)
        self.log("Tremolo: " + str(mode))
        require(mode == self.gp.MODE_OPEN, "Запись завершена, но запуск Tremolo не подтверждён.\n"
                "Не запускайте запись заново. Если на экране появилась Tremolo, используйте пункт 2.")

    def tick(self, apply=False):
        self.mode(self.gp.MODE_OPEN)
        result = io.StringIO()
        with redirect_stdout(result):
            rc = self.gp.cmd_tickfix(SimpleNamespace(apply=apply))
        self.log(result.getvalue())
        # Match the complete success line. Unknown updaters also include "not applied".
        status = result.getvalue().strip().splitlines()[-1:]
        for state in (1, 0):
            if rc == 0 and status == ["DSP updater fix: " + self.gp.TICK_STATES[state]]:
                return state
        raise Stop("DSP не подтвердил состояние tickfix. Не повторяйте запись.\n"
                   "Сохраните отчёт и проверьте версию Tremolo и загрузчика.")


def restore(hw, ask=prompt):
    print("\nТолько для повторяющейся ошибки «erase of the dsp section (no answer)».")
    print("При error code 01, BOOTLOAD при каждом включении или сбое посреди записи выйдите.")
    ask("Если старая прошивка запускается и другой кабель не помог, подтвердите\n"
        "именно ошибку «no answer». Сохраните пресеты и IR, закройте редакторы.", "1")
    ask("Шаг 1. Отключите питание и USB обоих устройств. Найдите J7 рядом с JAT.\n"
        "Считайте от треугольника: 1 — GND, 3 — SWCLK, 4 — SWDIO.\n"
        "Оставьте 2, 5, 3.3V и 5V свободными. Проверьте контакты и шлейф дисплея.\n"
        "Включите GP-5 без кнопок по USB и подключите ST-Link к тому же ПК.\n"
        "Дождитесь обычного запуска заводской прошивки.")
    hw.debug("save")
    print("Таблица DSP сохранена. Это не копия пресетов.")
    ask("Шаг 2. Оставьте провода на месте. Отключите питание GP-5, включая её USB.\n"
        "Зажмите футсвитч и ручку PARA, подключите USB педали и отпустите обе кнопки.\n"
        "Дождитесь режима обновления.")
    hw.debug("check")
    ask("Шаг 3. Известное зависание подтверждено. Дальше мастер запустит таймер\n"
        "в ОЗУ и сразу запишет OpenGP5 Tremolo 1.3.0 вместо заводских DSP и приложения.\n"
        "Убедитесь, что резервная копия готова. Не трогайте USB, питание и провода.\n"
        "С этого момента не закрывайте окно до окончания записи.", "TREM")
    hw.debug("nudge")
    hw.flash()
    print("Tremolo записана.")


def finish(hw, ask=prompt):
    ask("Шаг 4. Убедитесь, что установлена именно Tremolo 1.3.0 и она запустилась.\n"
        "Для другой прошивки нажмите 0. Сейчас проверим состояние tickfix.")
    state = hw.tick()
    if state == 0:
        ask("Исправления пока нет. Команда tickfix --apply навсегда изменит 4 байта\n"
            "загрузчика DSP без стирания. Штатного отката нет. Сбой питания может\n"
            "повредить загрузчик. Для записи оставьте питание и USB подключёнными.", "FIX")
        require(hw.tick() == 0, "Состояние изменилось. Запись отменена.")
        print("Запись tickfix. Не отключайте питание.")
        require(hw.tick(apply=True) == 1, "Не удалось проверить результат записи.")
    else:
        print("Исправление уже есть. Повторная запись не нужна.")
    ask("Шаг 5. DSP подтвердил исправление. Полностью отключите питание и USB\n"
        "педали и отладчика. Снимите провода J7 на обесточенной плате.\n"
        "Пока НЕ подключайте USB. Нажмите Enter при отключённой педали.")
    hw.disconnected()
    ask("Теперь подключите только GP-5 к USB без нажатия кнопок.\n"
        "Дождитесь обычного запуска Tremolo.")
    require(hw.tick() == 1, "После перезапуска исправление не подтверждено. Не ставьте Frost.")
    print("\nГОТОВО. После перезапуска DSP подтвердил tickfix.")
    print("Отключите питание и соберите педаль. Сейчас установлена Tremolo.")
    print("Для перехода на Frost RU используйте полный BIN по USB:\n" + RELEASE)


def main():
    work = Path(sys.executable).resolve().parent
    require(work.parent == ROOT / "cache" and work.name.startswith("run-"),
            "Распакуйте ZIP в отдельную папку и откройте START.cmd.")
    hw = prepare(work)
    print("\n1   Восстановить GP-5 с заводской прошивкой через ST-Link V2")
    print("2   Продолжить, если уже установили Tremolo 1.3.0 и она запускается")
    print("0   Выйти без подключения к педали")
    choice = input("\nНомер > ").strip()
    if choice not in {"1", "2"}:
        print("Выход. Мастер не обращался к педали.")
        return
    print("Папка отчёта: " + str(hw.directory))
    print("Закройте Valeton Suite, Frost Studio и Bluetooth-редактор.\n"
          "Оставьте подключённой только одну GP-5. Отключите другие отладчики.")
    with stay_awake():
        if choice == "1":
            restore(hw)
        finish(hw)


if __name__ == "__main__":
    try:
        main()
    except (KeyboardInterrupt, SystemExit, Exception) as exc:
        print("\nСТОП. " + str(exc))
        print("Не повторяйте запись вслепую. Если питание прервалось во время\n"
              "записи, сначала выясните, что успело записаться. Инструкция:\n" + GUIDE)
        sys.exit(1)
