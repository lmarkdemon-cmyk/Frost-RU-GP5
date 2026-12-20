#!/usr/bin/env python3
"""Диагностика Bluetooth в Frost RU FX87 R15 через USB MIDI.

Скрипт запрашивает только состояние радио (7E 3F 0F). Никаких команд
для прошивки, записи настроек, сопряжения или перезагрузки.
"""
import argparse
import json
import math
import struct
import sys
import time


REQUEST = bytes.fromhex("7e 3f 0f")
HEADER = bytes.fromhex("7e 3f 01 0f")
FIELDS = struct.Struct("<4B11I")
FLAGS = (
    "started", "ready", "enabled", "a2dp_connected", "a2dp_streaming",
    "pcm_running", "codec_unsupported",
)
COUNTERS = (
    "input_hz", "packets", "decoded_sbc_frames", "dropped_packets",
    "decode_errors", "queued_pcm_frames", "underruns", "worst_poll_gap_ms",
    "faults", "last_error", "min_free_bytes",
)
BLE = ("off", "advertising", "connected")


class StatusError(Exception):
    """No usable reply from one specific R15 device."""


def parse_status(payload):
    """Parse the binary payload returned by gp5tool.ask, after SysEx decoding."""
    if payload is None:
        raise StatusError("Нет ответа. Проверь кабель USB и версию R15 с поддержкой A2DP.")
    if len(payload) != len(HEADER) + FIELDS.size or payload[:4] != HEADER:
        raise StatusError("Получен ответ другого формата. Нужна диагностика R15 версии 1.")
    flags, ble, notify, volume, *words = FIELDS.unpack_from(payload, 4)
    if flags & 0x80 or ble >= len(BLE) or notify > 1 or volume > 100:
        raise StatusError("В ответе R15 неверные флаги, режим BLE или громкость.")
    values = {name: bool(flags & (1 << i)) for i, name in enumerate(FLAGS)}
    values.update(ble_state=BLE[ble], midi_notify=bool(notify), volume_percent=volume)
    values.update(zip(COUNTERS, words))
    return values


def read_status(link, ask):
    return parse_status(ask(link, REQUEST, HEADER[:2], 2.0))


def select_port(ports, open_name, requested):
    names = [n for n in ports.names() if open_name in n or "Frost MIDI" in n]
    if not names:
        raise StatusError("Не найден MIDI-порт GP-5 Open FW. Подключи педаль по USB и закрой MIDI-редакторы.")
    if requested is not None:
        names = [name for name in names if name == requested]
        if not names:
            raise StatusError("Такого USB MIDI-порта Frost нет.")
    if len(names) != 1:
        raise StatusError("Подключи одну педаль или задай точное имя через --port.\n" + "\n".join(names))
    return names[0]


def format_status(s):
    yes = lambda key: "да" if s[key] else "нет"
    ble = {"off": "выключен", "advertising": "ожидает подключения",
           "connected": "подключён"}[s["ble_state"]]
    frequency = f"{s['input_hz']} Гц" if s["input_hz"] else "нет данных о частоте"
    lines = [
        f"Радио запущено — {yes('started')}   Готово — {yes('ready')}   Включено — {yes('enabled')}",
        f"BLE MIDI — {ble}   Уведомления MIDI — {yes('midi_notify')}",
        f"A2DP подключён — {yes('a2dp_connected')}   Поток — {yes('a2dp_streaming')}   {frequency}",
        f"Микшер PCM работает — {yes('pcm_running')}   В очереди {s['queued_pcm_frames']} кадров   Громкость {s['volume_percent']}%",
        f"Принято пакетов {s['packets']}   Декодировано кадров SBC {s['decoded_sbc_frames']}",
        f"Отброшено пакетов {s['dropped_packets']}   Ошибок декодера {s['decode_errors']}   Опустошений буфера {s['underruns']}",
        f"Макс. пауза опроса {s['worst_poll_gap_ms']} мс   Мин. свободная память BT {s['min_free_bytes']} Б",
        f"Сбоев радио {s['faults']}   Последний код 0x{s['last_error']:08X}",
    ]
    if s["codec_unsupported"]:
        lines.append("Кодек не поддерживается. Выбери SBC на телефоне, если это доступно.")
    if s["faults"]:
        reason = {
            0xE1: "Стеку Bluetooth не хватило памяти.",
            0xE2: "Стек Bluetooth не запустился.",
            0xE3: "BLE не запустился.",
        }.get(s["last_error"])
        if reason:
            lines.append(reason)
    return "\n".join(lines)


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--port", help="точное имя USB MIDI-порта при нескольких GP-5")
    parser.add_argument("--count", type=int, default=1, help="число опросов, по умолчанию 1, 0 до Ctrl+C")
    parser.add_argument("--interval", type=float, default=1.0, help="пауза в секундах между опросами, от 0.25 до 60")
    parser.add_argument("--json", action="store_true", help="один объект JSON на строку")
    args = parser.parse_args(argv)
    if args.count < 0 or not math.isfinite(args.interval) or not .25 <= args.interval <= 60:
        parser.error("Требуется --count >= 0 и --interval от 0.25 до 60.")
    try:
        import gp5tool
    except ImportError:
        parser.error("Запускай из комплекта platform-fx87/tools рядом с gp5tool.py, gp5_proto.py и htfw.py.")
    try:
        ports = gp5tool.MidiPorts()
        name = select_port(ports, gp5tool.OPEN_PORT, args.port)
        link = ports.open(name)
        try:
            time.sleep(.3)
            i = 0
            while not args.count or i < args.count:
                if i:
                    time.sleep(args.interval)
                s = read_status(link, gp5tool.ask)
                text = json.dumps(s) if args.json else ("\n" if i else "") + format_status(s)
                print(text, flush=True)
                i += 1
        finally:
            link.close()
    except KeyboardInterrupt:
        return 130
    except (ImportError, gp5tool.Problem) as exc:
        print(f"{exc}\nПроверь установку MIDI-модулей командой python -m pip install mido python-rtmidi",
              file=sys.stderr)
        return 2
    except (StatusError, OSError, RuntimeError, StopIteration) as exc:
        print(str(exc) or "Не удалось открыть USB MIDI-порт GP-5.", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
