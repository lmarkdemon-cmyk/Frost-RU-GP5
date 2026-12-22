"""R16 on a simulated 160x80 LCD. Only SPI feed, view state and pixels."""
import ctypes as ct
import os
import unittest
import test_levels
from host import build

class LcdClips(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        root=test_levels.ROOT
        dll=root/'build'/('lcd_clips.dll' if os.name=='nt' else 'lcd_clips.so')
        cls.lib=ct.CDLL(str(build(dll,root/'tests/levels_host.c',includes=[root/'tests/stubs'],
                        flags=['-DFROST_DSP_USAGE=1',str(root/'firmware/controller/dsp_usage.c')])))
    def setUp(self):
        self.env=test_levels.LevelTests()
        self.env.lib=self.lib
        self.env.setUp()
        self.c=c=self.lib
        for i,typ in enumerate([30,132,3,20,30,132,3,20,30]):
            c.lv_slot(i,typ,1)
        c.ge_set_ctl_mask(2)
        c.lv_layout(1,3)
        self.red=0xe085
        self.pulse(0)
    def pulse(self,mask,ms=33):
        self.c.lv_clip(mask,1)
        self.env.advance(ms)
        return self.c.lv_lcd_mask()
    def sample(self,x,y):
        return self.c.ge_pixel(160*y+x)
    def region(self,x,y,w,h):
        return tuple(self.sample(i,j) for j in range(y,y+h) for i in range(x,x+w))
    def footer(self):
        return self.region(3,71,138,7)
    def badge(self,x,y):
        return self.sample(x+2,y)==self.red
    def test_independent_timer_and_stable_levels(self):
        for view in (0,12):
            self.c.lv_view(view)
            self.pulse(0)
            clean=self.env.pixels()
            self.assertEqual(self.pulse(2),2)
            hot=self.env.pixels()
            self.assertIn(self.red,self.footer())
            self.assertEqual(clean[:160*11],hot[:160*11])
            self.assertEqual(clean[-160:],hot[-160:])
            self.assertEqual([self.sample(x,78) for x in (128,144)],[65535]*2)
            if view==12:self.assertEqual(hot[:160*70],clean[:160*70])
            self.assertEqual(self.c.lv_draw_one(),0)
            self.assertEqual(self.pulse(0,867),2)
            self.assertEqual(self.env.pixels(),hot)
            self.assertEqual(self.pulse(0,33),0)
            self.assertEqual(self.env.pixels(),clean)
    def test_all_positions_and_page_dots(self):
        c=self.c
        for size,ys,w in ((0,(15,34,53),9),(1,(16,46),6)):
            for sel in range(9):
                c.lv_layout(size,sel)
                self.pulse(0)
                dots=self.region(143,73,14,5)
                start=sel//w*w
                for pos in range(start,min(start+w,9)):
                    c.lv_reset_time(1000,0)
                    self.assertEqual(self.pulse(1<<pos),1<<pos)
                    for i in range(start,min(start+w,9)):
                        row,col=divmod(i-start,3)
                        x=(45,99,153)[2-col if row%2 else col]
                        self.assertEqual(self.badge(x,ys[row]),pos==i,(size,sel,pos,i))
                    self.assertEqual(self.region(143,73,14,5),dots)
                    self.assertIn(self.red,self.footer())
        for sel in range(9):
            c.lv_layout(2,sel)
            self.assertEqual(self.pulse(511),511)
            self.assertTrue(self.badge(116,16))
            self.assertEqual(self.badge(29,23),sel>0)
            self.assertEqual(self.badge(153,23),sel<8)
    def test_all_grid_labels_unchanged_under_badges(self):
        for size,rows in ((0,[19,38,57]),(1,[23,53])):
            self.c.lv_layout(size,1)
            self.pulse(0,900)
            labels=[self.region(3,y,154,7) for y in rows]
            self.pulse(511)
            self.assertEqual(labels,[self.region(3,y,154,7) for y in rows])
    def test_first_in_signal_order_off_page_and_duplicates(self):
        c=self.c
        c.lv_layout(1,8)
        self.pulse(2)
        second=self.footer()
        self.pulse(0,900)
        self.pulse(1<<5)
        self.assertNotEqual(second,self.footer())
        self.pulse(0,900)
        c.lv_swap(1,5)
        self.env.advance()
        self.assertEqual(self.pulse(0x120),0x120)
        self.assertTrue(self.badge(153,16))
        self.assertEqual(second,self.footer())
        self.assertEqual(self.env.reply(4)[10:12],[32,1])
        self.assertEqual(self.pulse(0x100,900),256)
        self.assertNotEqual(self.footer(),second)
    def test_hide_and_expire(self):
        c=self.c
        c.lv_slot(5,83,0);c.lv_slot(6,255,1)
        c.lv_override(1);self.env.advance()
        self.assertEqual(self.pulse(255),155)
        self.assertEqual(self.env.reply(4)[10:12],[155,0])
        c.lv_busy(1);self.assertEqual(self.pulse(255),0)
        self.assertNotIn(self.red,self.footer())
        c.lv_busy(0);self.assertEqual(self.pulse(0),155)
        self.env.advance(250)
        self.assertEqual(c.lv_lcd_mask(),0)
        self.assertNotIn(self.red,self.footer())
        for view in (9,13,14,15,0,12):
            c.lv_view(view);self.env.advance()
            mask=self.pulse(2)
            self.assertEqual(mask,2 if view in (0,12) else 0)
        c.lv_bypass(1);self.assertEqual(self.pulse(2),0)
        c.lv_bypass(0);self.assertEqual(self.pulse(0),0)
        self.assertEqual(self.pulse(2),2)
        c.lv_pair(1000,1000);self.env.advance()
        self.assertEqual(c.lv_lcd_mask(),0)
    def test_no_restart_during_scan(self):
        c=self.c
        for i in range(10):
            c.lv_clip(1<<min(i,8),1)
            c.ge_advance(33)
            self.assertEqual(c.lv_draw_one(),int(i!=9))
        self.assertIn(self.red,self.footer())
        self.assertEqual(c.ge_paint(),0)
        self.assertEqual(c.lv_lcd_mask(),511)
        self.assertEqual(c.lv_draw_one(),0)
if __name__=='__main__':unittest.main()
