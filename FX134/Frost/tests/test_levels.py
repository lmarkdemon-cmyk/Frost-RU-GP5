"""R16 pedal and remote clip/CTL reports and backwards-compatible single-pixel meters."""
import ctypes as ct
import math
import os
from pathlib import Path
import sys
import unittest
ROOT=Path(__file__).resolve().parents[1]
sys.path[:0]=[str(ROOT/'tools'),str(ROOT/'tests')]
from host import build
import test_ctl

class LevelTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        filename='levels.dll' if os.name=='nt' else 'levels.so'
        cls.lib=ct.CDLL(str(build(ROOT/'build'/filename,ROOT/'tests/levels_host.c',
                                  includes=[ROOT/'tests/stubs'])))
    def setUp(self):
        self.ctl=test_ctl.CtlTests()
        self.ctl.lib=self.lib
        self.ctl.setUp()
        self.lib.lv_view(0)
        self.assertEqual(self.lib.ge_paint(),0)
    def reply(self,*trailing):
        r=(ct.c_uint8*100)()
        q=bytes([126,28,*trailing])
        return r[:self.lib.ge_host(q,len(q),r)]
    def advance(self,ms=33):
        self.lib.ge_advance(ms)
        self.assertEqual(self.lib.ge_paint(),0)
        return self.reply(3)
    def pixels(self):
        return [self.lib.ge_pixel(i) for i in range(12800)]
    def test_remote_r16_read_protocol(self):
        import zlib
        def read(cmd,*args):
            p=(ct.c_uint8*128)()
            q=bytes([126,cmd,*args])
            data=bytes(p[:self.lib.ge_host(q,len(q),p)])
            self.assertEqual(data[:3],bytes([126,cmd,1]))
            return data
        self.assertEqual(read(28,2)[14],133)
        self.assertEqual(read(54)[3],9)
        settings=read(48)
        self.assertEqual((len(settings),settings[3]),(31,2))
        self.assertEqual(zlib.crc32(settings[4:-4]),int.from_bytes(settings[-4:],'little'))
        for group in range(29):
            self.assertEqual(read(58,group,0,0)[3:5],bytes([group,0]))
        max_count=0
        for fx in range(133):
            self.lib.lv_slot(8,fx,1)
            slot=read(20,8)
            self.assertEqual((slot[4],read(24)[11]),(fx,fx))
            self.assertEqual(len(slot),24 if slot[7]<=8 else 28)
            max_count=max(max_count,slot[7])
        self.assertEqual(max_count,10)
    def test_ctl_and_chain_gestures(self):
        c=self.lib
        def state():
            return sum(c.ge_actual_enabled(i)<<i for i in range(9))
        c.ge_set_ctl_mask(5)
        c.lv_view(12)
        initial=state()
        for bits in (5,0):
            c.ge_foot()
            self.ctl.settle()
            self.assertEqual(state(),initial^bits)
        c.ge_press()
        self.assertEqual(c.ge_view(),0)
        for bits in (1<<c.ge_selected(),0):
            c.ge_foot()
            self.ctl.settle()
            self.assertEqual(state(),initial^bits)
        c.ge_press()
        self.assertEqual(c.ge_row_kind(c.ge_row_total()-1),6)
        c.ge_turn(-1)
        c.ge_press()
        self.assertEqual(c.ge_view(),3)
    def test_scale(self):
        for q in range(32769):
            self.assertEqual(self.lib.lv_convert(q),max(0,round(120+40*math.log10(max(1,q)/32768))),q)
    def test_compatibility(self):
        c=self.lib
        old=[self.reply(*arg) for arg in ([],[1],[2])]
        self.assertEqual(list(map(len,old)),[10,15,31])
        rev=c.ge_revision()
        for _ in range(40):c.lv_legacy()
        c.lv_pair(32769,0);c.lv_pair(1000,65535)
        self.assertEqual(self.advance(),[126,28,1,1,16,0,0,0])
        c.lv_pair(0,0)
        self.assertEqual(self.advance(),[126,28,1,1,16,1,0,0])
        c.lv_pair(3277,16384)
        self.assertEqual(self.advance(),[126,28,1,1,16,1,80,108])
        self.assertEqual(c.lv_short(7),0)
        self.assertEqual(c.lv_short(8),8)
        self.assertEqual(c.lv_short_ext(17),0)
        self.assertEqual(c.lv_short_ext(18),18)
        self.assertEqual(self.reply(4)[:12],[126,28,1,2,16,3,80,108,0,0,0,0])
        self.assertEqual(self.reply(5),[126,28,0])
        self.assertEqual([self.reply(*arg) for arg in ([],[1],[2])],old)
        self.assertEqual(c.ge_revision(),rev)
    def test_hold_decay_stale_and_wrap(self):
        c=self.lib
        c.lv_reset_time(0xfffffff0,0xfffffffe)
        c.lv_pair(32768,0);c.lv_pair(0,16384)
        for _ in range(22):c.lv_pair(0,0)
        self.assertEqual(self.advance()[5:],[1,120,108])
        for _ in range(4):
            c.lv_pair(0,0)
            self.assertEqual(self.advance()[5:],[1,120,108])
        c.lv_pair(0,32768)
        self.assertEqual(self.advance()[5:],[1,117,120])
        self.assertEqual(self.advance(249)[5:],[1,117,120])
        self.assertEqual(self.advance(33)[5:],[0,0,0])
        c.lv_pair(0,0)
        self.assertEqual(self.advance()[5:],[1,0,0])
        for _ in range(90):c.lv_pair(16384,32768)
        self.assertEqual(self.advance()[5:],[1,108,120])
    def test_clip_mask_physical_bits_lifetime_and_duplicates(self):
        c=self.lib
        self.assertEqual(c.ge_slot_count(),9)
        c.lv_slot(0,30,1);c.lv_slot(1,132,0);c.lv_slot(2,255,1);c.lv_slot(8,3,1)
        c.ge_set_ctl_mask(0x107)
        c.lv_preset(24);c.lv_revision(0x98765432)
        self.assertEqual(self.reply(4),[126,28,1,2,16,2,0,0,3,1,0,0,24,0x32,0x54,0x76,0x98,0])
        writes=c.ge_flash_ops()
        c.lv_clip(7,0);c.lv_clip(0x100,1)
        for _ in range(20):c.lv_clip(0,0)
        self.advance()
        self.assertEqual(self.reply(4),[126,28,1,2,16,7,80,108,3,1,1,1,24,0x32,0x54,0x76,0x98,0])
        c.lv_clip(0,1);self.advance(450)
        self.assertEqual(self.reply(4)[10:12],[1,1])
        c.lv_clip(0x100,1);self.advance(400)
        self.assertEqual(self.reply(4)[10:12],[1,1])
        c.lv_clip(0,0);self.advance(50)
        self.assertEqual(self.reply(4)[10:12],[0,1])
        c.lv_clip(0,0);self.advance(850)
        self.assertEqual(self.reply(4)[10:12],[0,0])
        self.assertEqual(c.ge_flash_ops(),writes)
        self.assertEqual(self.reply(4)[13:17],[0x32,0x54,0x76,0x98])
    def test_ctl_and_clip_follow_slot_after_real_reorder(self):
        c=self.lib
        c.ge_set_ctl_mask(1)
        c.lv_clip(1,0);self.advance()
        before=self.reply(4)
        self.assertEqual(before[8:12],[1,0,1,0])
        order=bytes(reversed(range(9)))
        self.assertTrue(c.ge_web_order(order,len(order)))
        self.ctl.settle()
        self.assertEqual(c.ge_order(8),0)
        after=self.reply(4)
        self.assertNotEqual(after[13:17],before[13:17])
        self.assertEqual(after[8:12],[1,0,0,0])
        c.lv_clip(1,1);self.advance()
        self.assertEqual(self.reply(4)[8:12],[1,0,1,0])
    def test_clips_lost_link_wrap_and_new_context(self):
        c=self.lib
        c.lv_slot(0,30,1);c.lv_slot(8,3,1)
        c.ge_set_ctl_mask(0x101)
        c.lv_reset_time(0xfffffff0,0xfffffffe)
        self.reply(4)
        def pulse(mask):
            c.lv_clip(mask,1);self.advance()
            return self.reply(4)[5:12]
        good=[7,80,108,1,1,1,1]
        reset=[3,80,108,1,1,0,0]
        self.assertEqual(pulse(257),good)
        c.lv_legacy();self.advance(250)
        self.assertEqual(self.reply(4)[5:12],[2,0,0,1,1,0,0])
        self.assertEqual(pulse(257),good)
        c.lv_pair(3277,16384);self.advance()
        self.assertEqual(self.reply(4)[5:12],reset)
        for change,val in ((c.lv_preset,7),(c.lv_revision,99)):
            self.assertEqual(pulse(257),good)
            c.lv_clip(257,1);change(val)
            self.assertEqual(self.reply(4)[5:12],reset)
            self.assertEqual(pulse(0),[7,80,108,1,1,0,0])
        for change,val in ((c.lv_bypass,1),(c.lv_view,14)):
            self.assertEqual(pulse(257),good)
            change(val);self.assertEqual(pulse(257),reset)
            change(0);self.assertEqual(self.reply(4)[5:12],reset)
            self.assertEqual(pulse(0),[7,80,108,1,1,0,0])
        c.lv_override(1);self.reply(4)
        self.assertEqual(pulse(257),[7,80,108,1,1,1,0])
        c.lv_recall(1)
        self.assertEqual(self.reply(4)[5:12],[1,80,108,0,0,0,0])
        c.lv_recall(0);self.reply(4)
        for _ in range(80):c.lv_clip(0,1)
        self.assertEqual(pulse(1),[7,80,108,1,1,1,0])
        for _ in range(50):
            c.lv_pair(0,0)
            last=self.advance()
        self.assertEqual(last[5:],[1,0,0])
    def test_edges_and_colours(self):
        c=self.lib
        for view in (0,12,13,15):
            c.lv_view(view)
            self.advance(300)
            base=self.pixels()
            c.lv_pair(3277,32768)
            self.advance()
            frame=self.pixels()
            expected=base[:]
            for y,marks in ((1,(112,136)),(78,(128,144))):
                for x in marks:expected[y*160+x]=0xffff
            self.assertEqual(expected[160:-160],frame[160:-160])
            blue,green,amber,red,track=0x3cdf,0x2790,0xfdc4,0xf988,0x1947
            self.assertEqual(frame[:160],[blue]*95+[green]*12+[track]*53)
            self.assertEqual(frame[-160:],[blue]*95+[green]*33+[amber]*24+[red]*8)
            self.advance(300)
            self.assertEqual(self.pixels(),base)
    def test_every_half_db_and_silence(self):
        c=self.lib
        colours=[0x3cdf]*95+[0x2790]*33+[0xfdc4]*24+[0xf988]*8
        for code in range(121):
            q=round(32768*10**((code-120)/40)) if code else 0
            c.lv_pair(q,q)
            self.assertEqual(self.advance()[5:],[1,code,code])
            width=round(code*160/120)
            expected=colours[:width]+[0x1947]*(160-width)
            for y in (0,79):
                self.assertEqual([c.ge_pixel(160*y+x) for x in range(160)],expected,code)
            self.assertEqual([c.ge_pixel(p) for p in (272,296,12608,12624)],[0xffff]*4)
    def test_menu_no_bars_and_return(self):
        c=self.lib
        c.lv_view(9);self.advance();base=self.pixels()
        c.lv_pair(32768,32768);self.advance()
        self.assertEqual(self.pixels(),base)
        c.lv_view(12);self.advance()
        self.assertEqual(c.ge_pixel(0),0x3cdf)
        self.assertEqual(c.ge_pixel(12799),0xf988)
