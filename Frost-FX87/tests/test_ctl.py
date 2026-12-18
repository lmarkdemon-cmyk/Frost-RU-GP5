"""Preset CTL assignments through real PARA/foot gestures and simulated flash."""
import ctypes as ct
import os
from pathlib import Path
import sys
import unittest
ROOT=Path(__file__).resolve().parents[1]
sys.path[:0]=[str(ROOT/'tools'),str(ROOT/'tests')]
from host import build
import settings_nav as N

class CtlTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.lib=ct.CDLL(str(build(ROOT/('build/ctl.dll' if os.name=='nt' else 'build/ctl.so'),ROOT/'tests/slot_editor_host.c',includes=[ROOT/'tests/stubs'])))
    def setUp(self):
        self.lib.ge_init();self.settle();self.lib.ge_paint();self.settle()
    def settle(self):
        c=self.lib;stable=0
        for _ in range(400):
            c.ge_pump(1)
            stable=stable+1 if c.ge_ready() else 0
            if stable>=6:return
        self.fail('controller did not settle')
    def select(self,slot):
        c=self.lib
        for _ in range(16):   # up to one turn per block (nine on a nine-slot pedal)
            if c.ge_selected()==slot:return
            c.ge_turn(1)
        self.fail('slot not found')
    def assign(self,slot,on=1):
        c=self.lib;self.select(slot);c.ge_press()
        c.ge_turn(c.ge_row_total()-4);self.assertEqual(c.ge_row_kind(c.ge_parameter()),7)
        c.ge_press();c.ge_turn(on-((c.ge_ctl_mask()>>slot)&1));self.assertEqual(c.ge_paint(),0)
        c.ge_press();c.ge_foot();self.settle()
    def mode(self,on=1,tap=False,home=None):
        c=self.lib;c.ge_long_press()
        if tap:N.set_value(c,N.TAP_TEMPO,1)
        if home is not None:N.set_value(c,N.HOME,home)
        N.set_value(c,N.FOOTSWITCH,on-c.ge_ctl_mode());N.leave(c);self.settle()
    def states(self):return [self.lib.ge_actual_enabled(i) for i in range(self.lib.ge_slot_count())]
    def screen(self):
        c=self.lib
        self.assertEqual(c.ge_view(),12)
        self.assertEqual(c.ge_paint(),0)
        return [tuple(c.ge_pixel(160*y+x) for x in range(160)) for y in range(80)]
    def assert_dirty(self,expected):
        c=self.lib;frame=self.screen()
        star=any(p!=frame[0][0] for row in frame[3:10] for p in row[23:28])
        self.assertEqual(star,expected)
        self.assertEqual(c.ge_changed(),expected)
        reply=(ct.c_uint8*100)()
        self.assertGreaterEqual(c.ge_host(bytes([126,54]),2,reply),12)
        self.assertEqual(reply[:3],[126,54,1])
        self.assertEqual(reply[11],expected)
    def test_ctl_round_trip_clears_star_without_saving(self):
        c=self.lib;self.assign(0);self.assign(1)
        self.select(1);c.ge_foot();self.settle()
        self.assertTrue(c.ge_flash_save(1));self.settle()
        self.mode(home=1);self.assert_dirty(False)
        writes=c.ge_flash_ops()
        for states,dirty in [([0,1],True),([1,0],False)]:
            c.ge_foot();self.settle()
            self.assertEqual(self.states()[:2],states)
            self.assert_dirty(dirty)
        self.assertEqual(c.ge_flash_ops(),writes)
    def test_ctl_round_trip_keeps_parameter_and_assignment_edits(self):
        c=self.lib;self.assign(1)
        self.assertTrue(c.ge_queue_raw(0,0,1250));self.settle()
        self.assertTrue(c.ge_flash_save(1));self.settle()
        self.mode(home=1);self.assert_dirty(False)
        def toggle_twice():
            before=self.states()
            for _ in range(2):
                c.ge_foot();self.settle();self.assert_dirty(True)
            self.assertEqual(self.states(),before)
        self.assertTrue(c.ge_queue_raw(0,0,1500));self.settle()
        toggle_twice()
        self.assertTrue(c.ge_queue_raw(0,0,1250));self.settle();self.assert_dirty(False)
        for on in (1,0):
            c.ge_press();self.assign(0,on)
            self.assertEqual(c.ge_ctl_mask(),2|on)
            self.assert_dirty(bool(on))
            if on:toggle_twice()
    def test_preset_ctl_names_in_chain_order_and_mixed_states(self):
        c=self.lib
        c.ge_set_ctl_mask(5)
        c.ge_select(2);c.ge_foot();self.settle()
        self.assertEqual(self.states()[:3],[1,1,0])
        self.assertTrue(c.ge_flash_save(2));self.settle()
        self.mode(home=1)
        before=self.screen();bg=before[0][0]
        # Two tiles. Check fill, outline and the actual label ink independently.
        self.assertEqual(before[61][16],before[54][22])
        self.assertNotEqual(before[61][16],bg)
        self.assertEqual(before[61][84],bg)
        self.assertNotEqual(before[54][90],bg)
        def ink(frame,x):
            return [tuple(p!=row[x+2] for p in row[x+4:x+60]) for row in frame[58:65]]
        gain,eq=ink(before,14),ink(before,82)
        self.assertNotEqual(gain,eq)
        c.ge_foot();self.settle();after=self.screen()
        self.assertEqual(after[12:54],before[12:54])
        self.assertEqual(after[61][16],bg)
        self.assertEqual(after[61][84],before[54][90])
        self.assertEqual((ink(after,14),ink(after,82)),(gain,eq))
        order=(ct.c_uint8*9)(2,0,1,3,4,5,6,7,8)
        self.assertEqual(c.ge_web_order(order,9),1);self.settle()
        moved=self.screen()
        self.assertEqual((ink(moved,14),ink(moved,82)),(eq,gain))
        self.assertNotEqual(moved[3][74:],before[3][74:])
    def test_preset_ctl_all_nine_and_recall_empty(self):
        c=self.lib
        self.assertTrue(c.ge_flash_save(1));self.settle()
        for i,model in enumerate((83,84,85,0,2),4):
            self.assertTrue(c.ge_type_change(i,model));self.settle()
        c.ge_set_ctl_mask(511)
        request=bytes([126,32,2])+b'LONG PRESET NAME'
        c.ge_host(request,len(request),(ct.c_uint8*100)());self.settle()
        self.mode(home=1)
        grid=self.screen();bg=grid[0][0]
        self.assertTrue(any(p!=bg for row in grid[12:32] for p in row))
        for y in (34,46,58):
            for x in (1,54,107):
                self.assertNotEqual(grid[y][x+10],bg)
                self.assertEqual(grid[y+5][x+51],bg)
            self.assertTrue(all(p==bg for p in grid[y+11]))
        self.assertTrue(c.ge_flash_load(1));self.settle()
        empty=self.screen()
        self.assertEqual(c.ge_ctl_mask(),0)
        self.assertTrue(all(p==bg for row in empty[54:70] for p in row))
        self.assertNotEqual(empty[72:],grid[72:])
        self.assertTrue(c.ge_flash_load(2));self.settle()
        self.assertEqual(self.screen()[12:70],grid[12:70])
    def test_default_selected_and_empty_ctl_group(self):
        c=self.lib;self.assertEqual(c.ge_ctl_mask(),0);self.assertEqual(c.ge_ctl_mode(),0)
        before=self.states();c.ge_foot();self.settle();self.assertEqual(self.states(),[v^(i==1) for i,v in enumerate(before)])
        self.mode(home=1);before=self.states();c.ge_foot();self.settle();self.assertEqual(self.states(),before)
    def test_preset_chain_return_and_lamp_both_footswitch_preferences(self):
        c=self.lib
        for preference in (0,1):
            with self.subTest(preference=preference):
                self.setUp();self.assign(0);self.assign(2)
                self.assertTrue(c.ge_flash_save(3));self.settle()
                self.assertTrue(c.ge_flash_save(7));self.settle()
                self.select(1);self.mode(preference,home=1)
                self.assertEqual(c.ge_view(),12)
                before=self.states();self.assertEqual(before[:3],[1,1,1])
                self.assertNotEqual(c.ge_led(),0)
                c.ge_foot();self.settle()
                group=[v^(i in (0,2)) for i,v in enumerate(before)]
                self.assertEqual(self.states(),group);self.assertEqual(c.ge_led(),0)
                self.assertEqual(c.ge_current_preset(),7)
                c.ge_press();self.assertEqual(c.ge_view(),0)
                self.select(1);self.assertNotEqual(c.ge_led(),0)
                c.ge_foot();self.settle()
                self.assertEqual(self.states(),[v^(i==1) for i,v in enumerate(group)])
                self.assertEqual(c.ge_led(),0)
                c.ge_foot();self.settle();self.assertEqual(self.states(),group)
                c.ge_advance(15001);c.ge_tick_draw();self.assertEqual(c.ge_view(),12)
                self.assertEqual(c.ge_led(),0)
                c.ge_foot();self.settle();self.assertEqual(self.states(),before)
                self.assertEqual(c.ge_current_preset(),7);self.assertEqual(c.ge_ctl_mask(),5)
    def test_chain_ignores_tap_and_ctl_even_for_a_tempo_block(self):
        c=self.lib;self.assign(0);self.mode(1,tap=True)
        self.assertEqual(c.ge_type_change(4,17),1);self.settle();c.ge_select(4)
        before=self.states();c.ge_foot();self.settle()
        self.assertEqual(self.states(),[v^(i==4) for i,v in enumerate(before)])
        self.assertEqual(c.ge_tap_mode(),0)
        c.ge_foot_hold();self.assertEqual(c.ge_view(),14)
    def test_chain_toggles_freeze_without_latching(self):
        c=self.lib;self.assertEqual(c.ge_type_change(4,86),1);self.settle();c.ge_select(4)
        self.assertEqual(c.ge_value(4,5),1)
        for target in (1,0):
            c.ge_foot();self.settle()
            self.assertEqual((c.ge_actual_enabled(4),c.ge_value(4,0)),(target,0))
            self.assertEqual(bool(c.ge_led()),bool(target))
    def test_mixed_states_toggle_individually_and_unassigned_stay(self):
        c=self.lib;self.assign(0);self.assign(1)
        self.select(1);c.ge_foot();self.settle();before=self.states()
        self.assertEqual(before[:2],[1,0]);self.select(3);self.mode(home=1)
        c.ge_foot();self.settle();self.assertEqual(self.states(),[v^(i in (0,1)) for i,v in enumerate(before)])
        c.ge_foot();self.settle();self.assertEqual(self.states(),before)
        self.assertEqual(c.ge_ctl_mask(),3)
    def test_hold_tuner_does_not_toggle_ctl_and_bounce_toggles_once(self):
        c=self.lib;self.assign(0);self.assign(2);self.mode(home=1);before=self.states()
        c.ge_foot_hold();self.settle();self.assertEqual(c.ge_view(),14);self.assertEqual(self.states(),before)
        c.ge_foot();self.settle();self.assertEqual(c.ge_view(),12)
        for down,ms in [(1,60),(0,3),(1,3),(0,3),(1,3),(0,80)]:c.ge_foot_edge(down,ms)
        c.ge_tick_draw();self.settle();self.assertEqual(self.states(),[v^(i in (0,2)) for i,v in enumerate(before)])
    def test_assignments_saved_per_patch_and_recalled_after_reboot(self):
        c=self.lib;self.assign(0);self.assign(2);self.mode()
        self.assertEqual(c.ge_flash_save(0),1);self.settle()
        self.assign(0,0);self.assign(1)
        self.assertEqual(c.ge_flash_save(1),1);self.settle();self.assertEqual(c.ge_ctl_mask(),6)
        self.assertEqual(c.ge_flash_load(0),1);self.settle();self.assertEqual(c.ge_ctl_mask(),5)
        self.assertEqual(c.ge_flash_load(1),1);self.settle();self.assertEqual(c.ge_ctl_mask(),6)
        c.ge_reboot();self.settle();c.ge_paint();self.settle()
        self.assertEqual(c.ge_ctl_mode(),1);self.assertEqual(c.ge_ctl_mask(),6)
    def test_ctl_overrides_tap_tempo_in_stomp(self):
        c=self.lib;self.assign(0);self.mode(tap=True,home=2)
        self.assertEqual(c.ge_view(),13);before=self.states();c.ge_foot();self.settle()
        self.assertEqual(self.states(),[v^(i==0) for i,v in enumerate(before)])
        self.assertEqual(c.ge_tap_mode(),0)
    def test_legacy_preset_defaults_to_disabled_and_replacement_clears_ctl(self):
        c=self.lib;self.assertEqual(c.ge_flash_save(0),1);self.settle()
        self.assign(1);self.assertEqual(c.ge_flash_load(0),1);self.settle();self.assertEqual(c.ge_ctl_mask(),0)
        self.assign(1);c.ge_press();c.ge_turn(c.ge_human_count(c.ge_type(1))+2)
        c.ge_press();c.ge_press();self.settle();self.assertEqual(c.ge_type(1),255);self.assertEqual(c.ge_ctl_mask(),0)
    def test_position_keeps_assignment_and_lost_reply_does_not_double_toggle(self):
        c=self.lib;self.assign(0);c.ge_press();c.ge_turn(c.ge_human_count(c.ge_type(0))+1)
        c.ge_press();c.ge_turn(2);c.ge_press();self.settle();c.ge_foot()
        self.assertEqual(c.ge_order(2),0);self.assertEqual(c.ge_ctl_mask(),1)
        self.mode(home=1);before=self.states();c.ge_drop(1,1);c.ge_foot();self.settle()
        self.assertEqual(self.states(),[v^(i==0) for i,v in enumerate(before)])
    def test_edit_cancel_preserves_assignment_and_menu_foot_is_back(self):
        c=self.lib;self.assign(0);before=self.states();self.select(0);c.ge_press();c.ge_turn(c.ge_row_total()-4)
        c.ge_press();c.ge_turn(1);c.ge_foot();self.assertEqual(c.ge_view(),1)
        self.assertEqual(c.ge_ctl_mask(),1);c.ge_foot();self.settle();self.assertEqual(self.states(),before)

if __name__=='__main__':unittest.main()
