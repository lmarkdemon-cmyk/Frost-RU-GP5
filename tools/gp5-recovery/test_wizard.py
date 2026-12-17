"""Offline tests. No USB, MIDI or ST-Link access, even if a pedal is connected."""
from contextlib import redirect_stdout
from unittest.mock import Mock, patch, call
import io
import tempfile
import unittest

import wizard as w


class WizardTest(unittest.TestCase):
    def setUp(self):
        out = redirect_stdout(io.StringIO())
        out.__enter__()
        self.addCleanup(out.__exit__, None, None, None)
        self.hw = Mock()
        self.yes = Mock()

    def test_order(self):
        self.hw.tick.side_effect = [0, 0, 1, 1]
        w.restore(self.hw, self.yes)
        w.finish(self.hw, self.yes)
        self.assertEqual(self.hw.mock_calls, [
            call.debug("save"), call.debug("check"), call.debug("nudge"), call.flash(),
            call.tick(), call.tick(), call.tick(apply=True), call.disconnected(), call.tick()])
        self.assertEqual([c.args[-1] for c in self.yes.call_args_list if len(c.args) == 2],
                         ["1", "TREM", "FIX"])

    def test_decline_flash(self):
        with patch("builtins.input", side_effect=["1", "", "", ""]):
            with self.assertRaises(w.Stop):
                w.restore(self.hw)
        self.assertEqual(self.hw.mock_calls, [call.debug("save"), call.debug("check")])

    def test_decline_tick(self):
        self.hw.tick.return_value = 0
        with patch("builtins.input", side_effect=["", "нет"]):
            with self.assertRaises(w.Stop):
                w.finish(self.hw)
        self.assertEqual(self.hw.mock_calls, [call.tick()])

    def test_unrelated_failure(self):
        with patch("builtins.input", return_value="01"), self.assertRaises(w.Stop):
            w.restore(self.hw)
        self.assertFalse(self.hw.mock_calls)

    def test_stall_check_fails(self):
        self.hw.debug.side_effect = [None, w.Stop("other DSP")]
        with self.assertRaises(w.Stop):
            w.restore(self.hw, self.yes)
        self.assertEqual(self.hw.mock_calls, [call.debug("save"), call.debug("check")])

    def test_ram_failed(self):
        self.hw.debug.side_effect = [None, None, w.Stop("timer")]
        with self.assertRaises(w.Stop):
            w.restore(self.hw, self.yes)
        self.hw.flash.assert_not_called()

    def test_already_fixed(self):
        self.hw.tick.return_value = 1
        w.finish(self.hw, self.yes)
        self.assertEqual(self.hw.mock_calls, [call.tick(), call.disconnected(), call.tick()])

    def test_state_changed_at_confirmation(self):
        self.hw.tick.side_effect = [0, 1]
        with self.assertRaises(w.Stop):
            w.finish(self.hw, self.yes)
        self.assertEqual(self.hw.mock_calls, [call.tick(), call.tick()])

    def test_cold_check_failed(self):
        self.hw.tick.side_effect = [1, 0]
        with self.assertRaises(w.Stop):
            w.finish(self.hw, self.yes)

    def test_bad_image(self):
        with self.assertRaises(w.Stop):
            w.verified_image(Mock(), bytes(120984))

    def test_wrong_sections(self):
        gp = Mock()
        gp.inspect.return_value = ([(0x65, b"presets")], [])
        with patch.object(w, "TREM_SHA", w.sha256(b"sample").hexdigest()):
            with self.assertRaises(w.Stop):
                w.verified_image(gp, b"sample")

    def test_io_guards(self):
        gp = Mock(MODE_OPEN="open firmware", MODE_STOCK="stock firmware", MODE_LOADER="update mode")
        gp.is_pedal_port.side_effect = lambda port: port.startswith("GP-5")
        gp.find.return_value = ("GP-5", "stock firmware")
        hw = w.Hardware(gp, None, None, None)
        hw.log = Mock()
        hw.ports.names.return_value = ["GP-5", "GP-5 2"]
        with self.assertRaises(w.Stop):
            hw.mode(gp.MODE_STOCK)
        hw.ports.names.return_value = ["GP-5"]
        with self.assertRaises(w.Stop):
            hw.disconnected()
        with self.assertRaises(w.Stop):
            hw.flash()
        gp.flash.assert_not_called()
        with self.assertRaises(w.Stop):
            hw.tick(apply=True)
        gp.cmd_tickfix.assert_not_called()

    def test_unsupported_state_even_if_command_reports_success(self):
        gp = Mock(TICK_STATES={0: "not applied (known)", 1: "applied"})
        hw = w.Hardware(gp, None, None, None)
        hw.mode = hw.log = Mock()
        def unknown(_):
            print("DSP updater fix: this pedal's DSP updater isn't the known one: not applied")
            return 0
        gp.cmd_tickfix.side_effect = unknown
        with self.assertRaises(w.Stop):
            w.finish(hw, self.yes)
        self.assertEqual(gp.cmd_tickfix.call_count, 1)
        self.assertFalse(gp.cmd_tickfix.call_args.args[0].apply)

    def test_modified_table(self):
        with tempfile.TemporaryDirectory() as d:
            hw = w.Hardware(Mock(), Mock(), None, None)
            hw.mode = Mock()
            hw.table = w.Path(d) / "table.bin"
            hw.table.write_bytes(bytes(512))
            hw.table_digest = b"previous"
            with self.assertRaises(w.Stop):
                hw.debug("nudge")
            hw.j7.main.assert_not_called()


if __name__ == "__main__":
    unittest.main()
