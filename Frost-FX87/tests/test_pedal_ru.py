"""Russian pedal UI through the real controller renderer and a simulated flash."""
import ctypes as ct
import os, sys, unittest
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
sys.path[:0]=[str(ROOT/'tools'),str(ROOT/'tests')]
import pedal_ru, settings_nav as nav
from host import build

class PedalRussian(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        target=ROOT/'build'/('ru_ui.dll' if os.name=='nt' else 'ru_ui.so')
        cls.c=ct.CDLL(str(build(target,ROOT/'tests/slot_editor_host.c',
            includes=[ROOT/'tests/stubs'],flags=['-DFROST_TEST_USB_MONITOR=1'])))
        cls.c.ge_localize.restype=ct.c_char_p
        cls.c.ge_localize.argtypes=[ct.c_char_p]

    def settle(self):
        for _ in range(300):
            self.c.ge_pump(1)
            self.c.ge_tick_draw()
            if self.c.ge_ready():return
        self.fail('not ready')

    def setUp(self):
        self.c.ge_init()
        self.settle()

    def test_dictionary_and_character_cells(self):
        self.assertEqual((ROOT/'firmware/controller/ru_table.h').read_text(encoding='utf8'),pedal_ru.generate())
        for row in pedal_ru.strings.splitlines():
            en,ru=row.split('|')
            self.assertEqual(self.c.ge_localize(en.encode()).decode('cp1251'),ru,en)
            self.assertLessEqual(len(ru)*6-1,155)
        self.assertEqual(self.c.ge_localize(b'MY PATCH'),b'MY PATCH')

    def test_language_roundtrip_and_buttons(self):
        c=self.c
        self.assertEqual(c.ge_language(),0)
        for direction,lang in ((1,1),(-1,0)):
            c.ge_long_press()
            nav.go_row(c,nav.LANGUAGE)
            self.assertEqual(c.ge_view(),9)
            c.ge_press()
            self.assertEqual(c.ge_view(),10)
            c.ge_turn(direction)
            self.assertEqual(c.ge_language(),lang)
            self.assertEqual(c.ge_paint(),0)
            self.assertEqual(c.ge_localize(b'LANGUAGE').decode('cp1251'),'LANGUAGE' if lang else 'ЯЗЫК')
            c.ge_press()
            nav.leave(c)
            self.settle()
            c.ge_reboot()
            self.settle()
            self.assertEqual(c.ge_language(),lang)
            self.assertEqual(c.ge_bluetooth_now(),1)

    def test_old_and_unknown_records_keep_other_settings(self):
        c=self.c
        c.ge_long_press()
        nav.set_value(c,nav.BLUETOOTH,1)
        nav.leave(c)
        self.settle()
        for code in (0,255,2,1):
            c.ge_language_record(code)
            c.ge_reboot()
            self.settle()
            self.assertEqual(c.ge_language(),int(code==1))
            self.assertEqual(c.ge_bluetooth_now(),0)

    def test_all_settings_render_and_reset_defaults_to_cancel(self):
        c=self.c
        c.ge_long_press()
        for lang in (0,1):
            if lang:nav.set_value(c,nav.LANGUAGE,1)
            for row in nav.PATH:
                nav.go_row(c,row)
                self.assertEqual(c.ge_paint(),0)
                if row in (nav.RESET,nav.FACTORY):
                    c.ge_press()
                    self.assertEqual(c.ge_view(),11)
                    self.assertEqual(c.ge_paint(),0)
                    c.ge_press()
                    self.assertEqual(c.ge_view(),9)
                    self.assertEqual(c.ge_language(),lang)
