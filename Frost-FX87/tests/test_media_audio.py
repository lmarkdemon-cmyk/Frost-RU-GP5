"""Native media routing tests. No USB/radio timing or physical qualification."""
import ctypes as ct
import os
from pathlib import Path
import subprocess
import sys
import unittest
ROOT=Path(__file__).resolve().parents[1]
sys.path[:0]=[str(ROOT/'tools'),str(ROOT/'tests')]
from host import build
import test_ir_link as ir_tests

class MediaIrLinkTests(ir_tests.IrLinkTests):
    test_silent_commit_block_starts_exchange_before_route_commit=ir_tests.RequiredRemoteTests.test_silent_commit_block_starts_exchange_before_route_commit
    test_upload_scratch_never_changes_mirrored_coefficients=ir_tests.RequiredRemoteTests.test_upload_scratch_never_changes_mirrored_coefficients
    test_bypassed_ir_upload_starts_exchange_before_chain_processing=ir_tests.RequiredRemoteTests.test_bypassed_ir_upload_starts_exchange_before_chain_processing
    test_active_ir_still_waits_for_current_block_input=ir_tests.RequiredRemoteTests.test_active_ir_still_waits_for_current_block_input
    test_empty_chain_also_starts_exchange_early=ir_tests.RequiredRemoteTests.test_empty_chain_also_starts_exchange_early
    @classmethod
    def setUpClass(cls):
        try:
            c=cls.c=ct.CDLL(str(build(ROOT/('build/media_ir'+('.dll' if os.name=='nt' else '.so')),
                ROOT/'tests/ir_link_host.c',includes=[ROOT/'tests/stubs'],
                flags=['-DFROST_USB_AUDIO=1','-DFROST_IR_FFT_PARTS=8u','-DFROST_IR_FFT_SPLIT_SPECTRUM=1'])))
        except subprocess.CalledProcessError as exc:raise RuntimeError(exc.stderr) from exc
        c.ln_level.restype=c.ln_scale.restype=ct.c_float

    def test_latched_dma_error_clears_without_restarting_the_link(self):
        c=self.setup();self.run_blocks([],blocks=700);before=c.ln_media_blocks();lost=c.ln_stat(15);controls=c.ln_flash_state(3)
        c.ln_media_dma_error();self.run_blocks([],blocks=60)
        self.assertGreater(c.ln_media_blocks(),before+20)
        self.assertEqual(c.ln_stat(15),lost)
        self.assertEqual(c.ln_flash_state(3),controls)
    def test_peak_pairs_cross_real_media_frames_with_usb_and_ir(self):
        c=self.setup();self.run_blocks([],blocks=700)
        c.ln_media_play(0x44445555)
        c.ln_media_level_pair(16384,32768)
        self.run_blocks([],blocks=25)
        self.assertEqual(c.ln_media_levels(35),(1<<16)|(120<<8)|108)
        self.assertEqual(c.ln_media_received(63),0x44445555)
        c.ln_media_level_pair(3277,0)
        self.run_blocks([],blocks=25)
        self.assertEqual(c.ln_media_levels(35),(1<<16)|80)
        self.assertEqual(c.ln_media_levels(300),0)
    def test_usb_payload_crosses_shared_frame_in_order_and_bad_frame_is_silent(self):
        c=self.setup();c.ln_media_play(0xc0002000);c.ln_media_record.restype=ct.c_uint;c.ln_media_received.restype=ct.c_uint
        self.run_blocks([],blocks=700)
        self.assertGreater(c.ln_media_blocks(),400)
        block=c.ln_stat(4)
        self.assertEqual([c.ln_media_record(i) for i in range(64)],[(block<<16)|i for i in range(64)])
        self.assertEqual(c.ln_media_received(63),0xc0002000)
        c.ln_media_overwrite_rx();self.assertEqual(c.ln_media_received(63),0xc0002000)
        self.assertEqual(c.ln_media_legacy_peer(),0)
        c.ln_set(0,0,0);self.run_blocks([],blocks=6);self.assertEqual(c.ln_media_received(63),0)

class MediaOutputTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        try:
            cls.c=ct.CDLL(str(build(ROOT/('build/media_output'+('.dll' if os.name=='nt' else '.so')),
                ROOT/'tests/media_audio_host.c',includes=[ROOT/'tests/stubs'])))
        except subprocess.CalledProcessError as exc:raise RuntimeError(exc.stderr) from exc
        cls.c.media_render.argtypes=[ct.c_float,ct.c_float,ct.c_uint,ct.c_uint,ct.c_uint,ct.c_uint]
        cls.c.media_recorded.restype=ct.c_uint
        cls.c.media_probe_block.argtypes=[ct.c_int32,ct.c_float,ct.c_uint]
        cls.c.media_sent_flags.restype=cls.c.media_sent_versions.restype=ct.c_uint
        cls.c.media_input_peak.restype=ct.c_uint
        cls.c.media_output_peak.restype=ct.c_float
        cls.c.media_sent_side.restype=ct.c_uint
        cls.c.media_clip_stereo.argtypes=[ct.c_float,ct.c_float]
    def test_post_slot_clips_reordered_last_frame_and_cabinet_override(self):
        c=self.c
        self.assertEqual(c.media_clip_route(),1)
        def block(sample,bypass=0):
            c.media_clip_block(sample,bypass)
            word=c.media_sent_side()
            self.assertEqual((word>>25)&63,0x2d)
            self.assertEqual(c.line_value(1),0)
            return (word>>16)&511
        self.assertEqual(block(1<<29),0)  # previous completed block, not current
        self.assertEqual(block(-(1<<30)),1<<8)
        self.assertEqual(block((1<<29)-64),(1<<8)|(1<<6))
        self.assertEqual(block(-(1<<29)),0)
        self.assertEqual(block(1<<30,1),1<<8)
        self.assertEqual(block(0),0)
        self.assertEqual(block(0),0)
    def test_stereo_slot_checks_either_channel(self):
        c=self.c
        self.assertEqual(c.media_clip_route(),1)
        for m,s in ((.5,.5),(.5,-.5),(-.5,.5),(-.5,-.5),(0.,-1.1)):
            self.assertEqual(c.media_clip_stereo(m,s),1<<8)
        self.assertEqual(c.media_clip_stereo(-.49,.5),0)
    def setUp(self):self.c.line_init()
    def render(self,l=.25,r=-.5,play=0,off=0,valid=1,volume=65536,n=1):
        for _ in range(n):self.c.media_render(l,r,play,off,valid,volume)
    def levels(self):
        return self.c.media_sent_flags()>>16,self.c.media_sent_versions()>>16
    def test_levels_pair_the_same_completed_block_without_resetting_diagnostics(self):
        c=self.c;c.media_probe_init(32768)
        c.media_probe_block(-2**31,.5,32768)
        self.assertEqual(self.levels(),(0,0))
        self.assertEqual(c.media_sent_flags()&0xffff,0xb5)  # marked, remote, no IR streams
        self.assertEqual(c.media_sent_versions()&0xffff,0x0101)
        self.assertEqual(c.line_sample(31),-7*2**27)
        c.media_probe_block(2**29,.5,32768)
        self.assertEqual(self.levels(),(28672,14336))  # smoothed input gain .875, VOL .5
        c.media_probe_block(0,.5,32768)
        self.assertEqual(self.levels(),(6400,3200))   # smoothed gain .78125
        c.media_probe_block(0,.5,32768)
        self.assertEqual(self.levels(),(0,0))
        self.assertEqual(c.media_input_peak(),2**31)   # lifetime raw Q31
        self.assertEqual(c.media_output_peak(),.4375)
    def test_levels_include_playback_louder_channel_and_actual_volume_ramp(self):
        c=self.c;c.media_probe_init(32768)
        self.render(l=.25,r=-.5,play=0xe0000000,volume=32768)
        c.media_probe_block(0,1,32768)
        self.assertEqual(self.levels(),(0,12288))  # R: (-.5 - .25) * .5
        self.render(l=.75,r=-.25,play=0x2000,volume=32768)
        c.media_probe_block(0,1,32768)
        self.assertEqual(self.levels(),(0,16384))  # L: (.75 + .25) * .5
        c.media_probe_init(0)
        self.render(l=.25,r=-.5,volume=65536)
        c.media_probe_block(0,1,65536)
        self.assertEqual(self.levels(),(0,64))     # final VOL only 256/65536
    def test_levels_saturate_at_unity_and_clear_on_mute_and_fault(self):
        c=self.c;c.media_probe_init(0)
        c.media_probe_block(2**31-1,3,0)
        c.media_probe_block(0,1,0)
        self.assertEqual(self.levels(),(32768,0))
        c.media_probe_init(65536)
        self.render(l=-4,r=.25)
        c.media_probe_block(0,1,65536)
        self.assertEqual(self.levels(),(0,32768))
        self.assertEqual(c.media_output_peak(),4)
        self.assertGreater(c.line_value(4),0)  # rails retained in diagnostics
        self.render(l=float('nan'),play=0x7fff)
        c.media_probe_block(0,1,65536)
        self.assertNotEqual(c.line_value(1),0)
        self.assertEqual(self.levels(),(0,0))
    def test_recording_does_not_modify_an_inflight_dma_frame(self):
        self.c.media_dma_word.restype=ct.c_uint
        self.c.media_dma_sentinel();self.render()
        self.assertTrue(all(self.c.media_dma_word(i)==0xdeadbeef for i in range(240)))
        self.assertEqual(self.c.media_recorded(63),0xc0002000)
    def test_recording_is_stereo_before_master_and_excludes_usb_playback(self):
        self.render(play=0x20004000,volume=0)
        self.assertEqual(self.c.media_recorded(0),0xc0002000)
        self.assertEqual(self.c.media_recorded(63),0xc0002000)
        self.assertEqual(self.c.line_sample(63),0)
        self.render(play=0x20004000,n=260)
        self.assertAlmostEqual(self.c.line_sample(63)/2**31,.75,places=6)
        self.assertAlmostEqual(self.c.media_right(63)/2**31,-.25,places=6)
        self.assertEqual(self.c.media_recorded(63),0xc0002000)
    def test_direct_off_keeps_recording_and_playback_and_invalid_frame_restores_direct(self):
        self.render(off=1,play=0x20004000,n=260)
        self.assertAlmostEqual(self.c.line_sample(63)/2**31,.5,places=6)
        self.assertEqual(self.c.media_recorded(63),0xc0002000)
        self.render(off=1,play=0x20004000,valid=0)
        self.assertAlmostEqual(self.c.line_sample(63)/2**31,.25,places=6)
    def test_valid_chain_headroom_plus_playback_does_not_latch(self):
        self.render(l=16,r=-16,play=0x80007fff,volume=0)
        self.assertEqual(self.c.line_value(1),0)
    def test_recording_saturates_headroom_without_invalid_conversions(self):
        self.render(l=4,r=-4)
        self.assertEqual(self.c.media_recorded(63),0x80007fff)
        self.assertEqual(self.c.line_value(1),0)
        self.render(l=float('nan'))
        self.assertNotEqual(self.c.line_value(1),0)
        self.assertTrue(all(self.c.media_recorded(i)==0 and self.c.line_sample(i)==0 for i in range(64)))

if __name__=='__main__':unittest.main()
