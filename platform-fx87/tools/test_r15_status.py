"""Offline checks for the R15 status reader. Run python test_r15_status.py.

This test uses the shared GP-5 SysEx codec with an in-memory MIDI link.
No MIDI backend or connected pedal is needed.
"""
import contextlib
import io
import json
import unittest
from unittest.mock import patch

import gp5tool
from gp5_proto import build_sysex, parse_sysex
import r15_status as status


# 52 bytes as sent by r15_radio_status, including counters above 16 bits.
SAMPLE = bytes.fromhex("""
    7e 3f 01 0f  3f 02 01 37
    80 bb 00 00  98 ba dc fe  05 04 03 02  52 00 00 00
    03 00 00 00  00 04 00 00  06 00 00 00  0b 00 00 00
    07 00 00 00  e3 00 00 00  00 40 00 00
""")


class FakeMidi:
    def __init__(self, responses=()):
        self.responses = iter(responses)
        self.sent = []
        self.closed = False

    def names(self):
        return ["GP-5 Open FW 2"]

    def open(self, name):
        self.port = name
        return self

    def flush(self):
        pass

    def send(self, raw):
        self.sent.append(parse_sysex(raw))

    def recv(self, timeout):
        return next(self.responses, None)

    def close(self):
        self.closed = True


class StatusTest(unittest.TestCase):
    def test_values(self):
        self.assertEqual(status.parse_status(SAMPLE), dict(
            started=True, ready=True, enabled=True, a2dp_connected=True,
            a2dp_streaming=True, pcm_running=True, codec_unsupported=False,
            ble_state="connected", midi_notify=True, volume_percent=55,
            input_hz=48000, packets=0xFEDCBA98, decoded_sbc_frames=0x02030405,
            dropped_packets=82, decode_errors=3, queued_pcm_frames=1024,
            underruns=6, worst_poll_gap_ms=11, faults=7, last_error=0xE3,
            min_free_bytes=16384,
        ))

    def test_flags(self):
        expected = ["started", "ready", "enabled", "a2dp_connected",
                    "a2dp_streaming", "pcm_running", "codec_unsupported"]
        for i, name in enumerate(expected):
            decoded = status.parse_status(SAMPLE[:4] + bytes([1 << i]) + SAMPLE[5:])
            self.assertEqual([k for k in expected if decoded[k]], [name])
        self.assertIn("SBC", status.format_status(decoded))

    def test_ble(self):
        for code, label in enumerate(("off", "advertising", "connected")):
            data = SAMPLE[:5] + bytes([code, 0]) + SAMPLE[7:]
            self.assertEqual(status.parse_status(data)["ble_state"], label)
            self.assertFalse(status.parse_status(data)["midi_notify"])

    def test_invalid_payload(self):
        for data in (None, b"", SAMPLE[1:], SAMPLE + b"\0"):
            with self.assertRaises(status.StatusError):
                status.parse_status(data)
        for index, invalid in enumerate((0, 0, 2, 14, 128, 3, 2, 101)):
            data = bytearray(SAMPLE)
            data[index] = invalid
            with self.assertRaises(status.StatusError):
                status.parse_status(data)

    def test_port_selection(self):
        ports = FakeMidi()
        ports.names = lambda: ["GP-5", "Other"]
        with self.assertRaises(status.StatusError):
            status.select_port(ports, gp5tool.OPEN_PORT, None)
        ports.names = lambda: ["GP-5 Open FW 1", "Frost MIDI 2"]
        with self.assertRaises(status.StatusError):
            status.select_port(ports, gp5tool.OPEN_PORT, None)
        self.assertEqual(status.select_port(ports, gp5tool.OPEN_PORT,
                                            "Frost MIDI 2"), "Frost MIDI 2")

    def run_cli(self, midi, *args):
        out, err = io.StringIO(), io.StringIO()
        with patch.object(gp5tool, "MidiPorts", return_value=midi), \
                patch.object(status.time, "sleep"), \
                contextlib.redirect_stdout(out), contextlib.redirect_stderr(err):
            code = status.main(args)
        self.assertTrue(midi.closed)
        self.assertEqual(midi.port, "GP-5 Open FW 2")
        for frame in midi.sent:
            self.assertEqual(frame, (1, 0, 3, b"\x7e\x3f\x0f", True))
        return code, out.getvalue(), err.getvalue()

    def test_command_and_replies(self):
        reply = build_sysex(1, 0, SAMPLE)
        midi = FakeMidi([build_sysex(1, 0, b"\x7e\x3e"), reply, reply])
        code, out, err = self.run_cli(midi, "--json", "--count", "2")
        self.assertEqual((code, err, len(midi.sent)), (0, "", 2))
        self.assertEqual([json.loads(line) for line in out.splitlines()],
                         [status.parse_status(SAMPLE)] * 2)

    def test_timeout(self):
        midi = FakeMidi()
        code, out, err = self.run_cli(midi)
        self.assertEqual((code, out, len(midi.sent)), (1, "", 1))
        self.assertIn("Нет ответа", err)


if __name__ == "__main__":
    unittest.main()
