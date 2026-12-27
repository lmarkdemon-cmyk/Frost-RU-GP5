/* DSP section 0x63: XIP flash, vector table at 0x4400 (the 1 KB header occupies 0x4000..0x43FF).
 *
 * RAM use (see gp5_dsp.h):
 *   0x20000000..0x20000DFF  kept free: the tick patcher copies the DSP resident's RAM image here
 *   0x20000E00..0x20005BFF  VARS: initialised and zeroed variables (.data, .bss), 19.5 KB
 *   0x20005C00..0x20006BFF  stack, 4 KB (grows down from 0x20006C00)
 *   0x20006C00..0x20007FFF  platform: receive buffer, patcher context, frame log, status block
 *   0x10000000..0x1001E7FF  LARGE: buffers tagged GP5_LARGE (.large), zeroed at start-up, 122 KB
 *   0x1001E800..0x1001FFFF  platform: audio DMA buffers */
ENTRY(reset_handler)
MEMORY
{
  FLASH (rx)  : ORIGIN = 0x4400,     LENGTH = 0x10348 - 0x4400
  VARS  (rwx) : ORIGIN = 0x20000E00, LENGTH = 0x20005C00 - 0x20000E00
  XFLASH (rx) : ORIGIN = 0x14000,    LENGTH = 0x55028
  LARGE (rw)  : ORIGIN = 0x10000000, LENGTH = 0x1001E800 - 0x10000000
}
SECTIONS
{
  .text : { KEEP(*(.vectors)) *(.text*) *(.frost_quick_cold) *(.rodata*) . = ALIGN(4); } > FLASH
  .data : { __data_start = .; *(.data*) . = ALIGN(4); __data_end = .; } > VARS AT > FLASH
  __data_load = LOADADDR(.data);
  .bss (NOLOAD) : { __bss_start = .; *(.bss*) *(COMMON) . = ALIGN(4); __bss_end = .; } > VARS
  .lcode : { __lcode_start = .; *(.lcode*) . = ALIGN(4); . = MAX(., __lcode_start + 0x7ED0); __lcode_end = .; } > LARGE AT > XFLASH
  __lcode_load = LOADADDR(.lcode);
  .ovl_ts : ALIGN(8) { __ovl_ts_start = .; KEEP(*(.ovl.ts)) . = ALIGN(4); __ovl_ts_end = .; KEEP(*(.ovl_gap.ts)) } > XFLASH
  .ovl_bd2 : ALIGN(8) { __ovl_bd2_start = .; KEEP(*(.ovl.bd2)) . = ALIGN(4); __ovl_bd2_end = .; KEEP(*(.ovl_gap.bd2)) } > XFLASH
  .ovl_klon : ALIGN(8) { __ovl_klon_start = .; KEEP(*(.ovl.klon)) . = ALIGN(4); __ovl_klon_end = .; KEEP(*(.ovl_gap.klon)) } > XFLASH
  .ovl_bb : ALIGN(8) { __ovl_bb_start = .; KEEP(*(.ovl.bb)) . = ALIGN(4); __ovl_bb_end = .; KEEP(*(.ovl_gap.bb)) } > XFLASH
  .ovl_ocd : ALIGN(8) { __ovl_ocd_start = .; KEEP(*(.ovl.ocd)) . = ALIGN(4); __ovl_ocd_end = .; KEEP(*(.ovl_gap.ocd)) } > XFLASH
  .ovl_rat : ALIGN(8) { __ovl_rat_start = .; KEEP(*(.ovl.rat)) . = ALIGN(4); __ovl_rat_end = .; KEEP(*(.ovl_gap.rat)) } > XFLASH
  .ovl_distplus : ALIGN(8) { __ovl_distplus_start = .; KEEP(*(.ovl.distplus)) . = ALIGN(4); __ovl_distplus_end = .; KEEP(*(.ovl_gap.distplus)) } > XFLASH
  .ovl_dynacomp : ALIGN(8) { __ovl_dynacomp_start = .; KEEP(*(.ovl.dynacomp)) . = ALIGN(4); __ovl_dynacomp_end = .; KEEP(*(.ovl_gap.dynacomp)) } > XFLASH
  .ovl_compplus : ALIGN(8) { __ovl_compplus_start = .; KEEP(*(.ovl.compplus)) . = ALIGN(4); __ovl_compplus_end = .; KEEP(*(.ovl_gap.compplus)) } > XFLASH
  .ovl_ge9 : ALIGN(8) { __ovl_ge9_start = .; KEEP(*(.ovl.ge9)) . = ALIGN(4); __ovl_ge9_end = .; KEEP(*(.ovl_gap.ge9)) } > XFLASH
  .ovl_ns2 : ALIGN(8) { __ovl_ns2_start = .; KEEP(*(.ovl.ns2)) . = ALIGN(4); __ovl_ns2_end = .; KEEP(*(.ovl_gap.ns2)) } > XFLASH
  .ovl_phase90 : ALIGN(8) { __ovl_phase90_start = .; KEEP(*(.ovl.phase90)) . = ALIGN(4); __ovl_phase90_end = .; KEEP(*(.ovl_gap.phase90)) } > XFLASH
  .ovl_univibe : ALIGN(8) { __ovl_univibe_start = .; KEEP(*(.ovl.univibe)) . = ALIGN(4); __ovl_univibe_end = .; KEEP(*(.ovl_gap.univibe)) } > XFLASH
  .ovl_tr2 : ALIGN(8) { __ovl_tr2_start = .; KEEP(*(.ovl.tr2)) . = ALIGN(4); __ovl_tr2_end = .; KEEP(*(.ovl_gap.tr2)) } > XFLASH
  .ovl_mistress : ALIGN(8) { __ovl_mistress_start = .; KEEP(*(.ovl.mistress)) . = ALIGN(4); __ovl_mistress_end = .; KEEP(*(.ovl_gap.mistress)) } > XFLASH
  .ovl_m117 : ALIGN(8) { __ovl_m117_start = .; KEEP(*(.ovl.m117)) . = ALIGN(4); __ovl_m117_end = .; KEEP(*(.ovl_gap.m117)) } > XFLASH
  .ovl_vb2 : ALIGN(8) { __ovl_vb2_start = .; KEEP(*(.ovl.vb2)) . = ALIGN(4); __ovl_vb2_end = .; KEEP(*(.ovl_gap.vb2)) } > XFLASH
  .ovl_dd3 : ALIGN(8) { __ovl_dd3_start = .; KEEP(*(.ovl.dd3)) . = ALIGN(4); __ovl_dd3_end = .; KEEP(*(.ovl_gap.dd3)) } > XFLASH
  .ovl_dm2 : ALIGN(8) { __ovl_dm2_start = .; KEEP(*(.ovl.dm2)) . = ALIGN(4); __ovl_dm2_end = .; KEEP(*(.ovl_gap.dm2)) } > XFLASH
  .ovl_pog : ALIGN(8) { __ovl_pog_start = .; KEEP(*(.ovl.pog)) . = ALIGN(4); __ovl_pog_end = .; KEEP(*(.ovl_gap.pog)) } > XFLASH
  .ovl_fcm : ALIGN(8) { __ovl_fcm_start = .; KEEP(*(.ovl.fcm)) . = ALIGN(4); __ovl_fcm_end = .; KEEP(*(.ovl_gap.fcm)) } > XFLASH
  .ovl_drop : ALIGN(8) { __ovl_drop_start = .; KEEP(*(.ovl.drop)) . = ALIGN(4); __ovl_drop_end = .; KEEP(*(.ovl_gap.drop)) } > XFLASH
  .ovl_ns1x : ALIGN(8) { __ovl_ns1x_start = .; KEEP(*(.ovl.ns1x)) . = ALIGN(4); __ovl_ns1x_end = .; KEEP(*(.ovl_gap.ns1x)) } > XFLASH
  .ovl_multiband : ALIGN(8) { __ovl_multiband_start = .; KEEP(*(.ovl.multiband)) . = ALIGN(4); __ovl_multiband_end = .; KEEP(*(.ovl_gap.multiband)) } > XFLASH
  .ovl_hlpf : ALIGN(8) { __ovl_hlpf_start = .; KEEP(*(.ovl.hlpf)) . = ALIGN(4); __ovl_hlpf_end = .; KEEP(*(.ovl_gap.hlpf)) } > XFLASH
  .ovl_autowah : ALIGN(8) { __ovl_autowah_start = .; KEEP(*(.ovl.autowah)) . = ALIGN(4); __ovl_autowah_end = .; KEEP(*(.ovl_gap.autowah)) } > XFLASH
  .ovl_treble_boost : ALIGN(8) { __ovl_treble_boost_start = .; KEEP(*(.ovl.treble_boost)) . = ALIGN(4); __ovl_treble_boost_end = .; KEEP(*(.ovl_gap.treble_boost)) } > XFLASH
  .ovl_foxx : ALIGN(8) { __ovl_foxx_start = .; KEEP(*(.ovl.foxx)) . = ALIGN(4); __ovl_foxx_end = .; KEEP(*(.ovl_gap.foxx)) } > XFLASH
  .ovl_tape : ALIGN(8) { __ovl_tape_start = .; KEEP(*(.ovl.tape)) . = ALIGN(4); __ovl_tape_end = .; KEEP(*(.ovl_gap.tape)) } > XFLASH
  .ovl_vintage_fuzz : ALIGN(8) { __ovl_vintage_fuzz_start = .; KEEP(*(.ovl.vintage_fuzz)) . = ALIGN(4); __ovl_vintage_fuzz_end = .; KEEP(*(.ovl_gap.vintage_fuzz)) } > XFLASH
  .ovl_acoustic : ALIGN(8) { __ovl_acoustic_start = .; KEEP(*(.ovl.acoustic)) . = ALIGN(4); __ovl_acoustic_end = .; KEEP(*(.ovl_gap.acoustic)) } > XFLASH
  .ovl_ampheads : ALIGN(8) { __ovl_ampheads_start = .; KEEP(*(.ovl.ampheads)) . = ALIGN(4); __ovl_ampheads_end = .; KEEP(*(.ovl_gap.ampheads)) } > XFLASH
  .ovl_rotary : ALIGN(8) { __ovl_rotary_start = .; KEEP(*(.ovl.rotary)) . = ALIGN(4); __ovl_rotary_end = .; KEEP(*(.ovl_gap.rotary)) } > XFLASH
  .ovl_ringmod : ALIGN(8) { __ovl_ringmod_start = .; KEEP(*(.ovl.ringmod)) . = ALIGN(4); __ovl_ringmod_end = .; KEEP(*(.ovl_gap.ringmod)) } > XFLASH
  .ovl_crusher : ALIGN(8) { __ovl_crusher_start = .; KEEP(*(.ovl.crusher)) . = ALIGN(4); __ovl_crusher_end = .; KEEP(*(.ovl_gap.crusher)) } > XFLASH
  .ovl_harmtrem : ALIGN(8) { __ovl_harmtrem_start = .; KEEP(*(.ovl.harmtrem)) . = ALIGN(4); __ovl_harmtrem_end = .; KEEP(*(.ovl_gap.harmtrem)) } > XFLASH
  .ovl_muff : ALIGN(8) { __ovl_muff_start = .; KEEP(*(.ovl.muff)) . = ALIGN(4); __ovl_muff_end = .; KEEP(*(.ovl_gap.muff)) } > XFLASH
  .ovl_swell : ALIGN(8) { __ovl_swell_start = .; KEEP(*(.ovl.swell)) . = ALIGN(4); __ovl_swell_end = .; KEEP(*(.ovl_gap.swell)) } > XFLASH
  .ovl_cali_eq : ALIGN(8) { __ovl_cali_eq_start = .; KEEP(*(.ovl.cali_eq)) . = ALIGN(4); __ovl_cali_eq_end = .; KEEP(*(.ovl_gap.cali_eq)) } > XFLASH
  .ovl_pingpong : ALIGN(8) { __ovl_pingpong_start = .; KEEP(*(.ovl.pingpong)) . = ALIGN(4); __ovl_pingpong_end = .; KEEP(*(.ovl_gap.pingpong)) } > XFLASH
  .ovl_sl100 : ALIGN(8) { __ovl_sl100_start = .; KEEP(*(.ovl.sl100)) . = ALIGN(4); __ovl_sl100_end = .; KEEP(*(.ovl_gap.sl100)) } > XFLASH
  .ovl_sd1 : ALIGN(8) { __ovl_sd1_start = .; KEEP(*(.ovl.sd1)) . = ALIGN(4); __ovl_sd1_end = .; KEEP(*(.ovl_gap.sd1)) } > XFLASH
  .ovl_mt2 : ALIGN(8) { __ovl_mt2_start = .; KEEP(*(.ovl.mt2)) . = ALIGN(4); __ovl_mt2_end = .; KEEP(*(.ovl_gap.mt2)) } > XFLASH
  .ovl_hm2 : ALIGN(8) { __ovl_hm2_start = .; KEEP(*(.ovl.hm2)) . = ALIGN(4); __ovl_hm2_end = .; KEEP(*(.ovl_gap.hm2)) } > XFLASH
  .ovl_fz2 : ALIGN(8) { __ovl_fz2_start = .; KEEP(*(.ovl.fz2)) . = ALIGN(4); __ovl_fz2_end = .; KEEP(*(.ovl_gap.fz2)) } > XFLASH
  .ovl_bass : ALIGN(8) { __ovl_bass_start = .; KEEP(*(.ovl.bass)) . = ALIGN(4); __ovl_bass_end = .; KEEP(*(.ovl_gap.bass)) } > XFLASH
  .ovl_wah : ALIGN(8) { __ovl_wah_start = .; KEEP(*(.ovl.wah)) . = ALIGN(4); __ovl_wah_end = .; KEEP(*(.ovl_gap.wah)) } > XFLASH
  .ovl_shimmer : ALIGN(8) { __ovl_shimmer_start = .; KEEP(*(.ovl.shimmer)) . = ALIGN(4); __ovl_shimmer_end = .; KEEP(*(.ovl_gap.shimmer)) } > XFLASH
  .ovl_tapesat : ALIGN(8) { __ovl_tapesat_start = .; KEEP(*(.ovl.tapesat)) . = ALIGN(4); __ovl_tapesat_end = .; KEEP(*(.ovl_gap.tapesat)) } > XFLASH
  .ovl_freeze : ALIGN(8) { __ovl_freeze_start = .; KEEP(*(.ovl.freeze)) . = ALIGN(4); __ovl_freeze_end = .; KEEP(*(.ovl_gap.freeze)) } > XFLASH
  .ovl_reverse : ALIGN(8) { __ovl_reverse_start = .; KEEP(*(.ovl.reverse)) . = ALIGN(4); __ovl_reverse_end = .; KEEP(*(.ovl_gap.reverse)) } > XFLASH
  .ovl_lofi : ALIGN(8) { __ovl_lofi_start = .; KEEP(*(.ovl.lofi)) . = ALIGN(4); __ovl_lofi_end = .; KEEP(*(.ovl_gap.lofi)) } > XFLASH
  .ovl_verbity2 : ALIGN(8) { __ovl_verbity2_start = .; KEEP(*(.ovl.verbity2)) . = ALIGN(4); __ovl_verbity2_end = .; KEEP(*(.ovl_gap.verbity2)) } > XFLASH
  .ovl_duckverb : ALIGN(8) { __ovl_duckverb_start = .; KEEP(*(.ovl.duckverb)) . = ALIGN(4); __ovl_duckverb_end = .; KEEP(*(.ovl_gap.duckverb)) } > XFLASH
  .ovl_clearcoat : ALIGN(8) { __ovl_clearcoat_start = .; KEEP(*(.ovl.clearcoat)) . = ALIGN(4); __ovl_clearcoat_end = .; KEEP(*(.ovl_gap.clearcoat)) } > XFLASH
  .ovl_clipper : ALIGN(8) { __ovl_clipper_start = .; KEEP(*(.ovl.clipper)) . = ALIGN(4); __ovl_clipper_end = .; KEEP(*(.ovl_gap.clipper)) } > XFLASH
  .ovl_doubler : ALIGN(8) { __ovl_doubler_start = .; KEEP(*(.ovl.doubler)) . = ALIGN(4); __ovl_doubler_end = .; KEEP(*(.ovl_gap.doubler)) } > XFLASH
  .ovl_dualecho : ALIGN(8) { __ovl_dualecho_start = .; KEEP(*(.ovl.dualecho)) . = ALIGN(4); __ovl_dualecho_end = .; KEEP(*(.ovl_gap.dualecho)) } > XFLASH
  .ovl_octavia : ALIGN(8) { __ovl_octavia_start = .; KEEP(*(.ovl.octavia)) . = ALIGN(4); __ovl_octavia_end = .; KEEP(*(.ovl_gap.octavia)) } > XFLASH
  .ovl_slicer : ALIGN(8) { __ovl_slicer_start = .; KEEP(*(.ovl.slicer)) . = ALIGN(4); __ovl_slicer_end = .; KEEP(*(.ovl_gap.slicer)) } > XFLASH
  .ovl_opto : ALIGN(8) { __ovl_opto_start = .; KEEP(*(.ovl.opto)) . = ALIGN(4); __ovl_opto_end = .; KEEP(*(.ovl_gap.opto)) } > XFLASH
  .ovl_timmy : ALIGN(8) { __ovl_timmy_start = .; KEEP(*(.ovl.timmy)) . = ALIGN(4); __ovl_timmy_end = .; KEEP(*(.ovl_gap.timmy)) } > XFLASH
  .ovl_deess : ALIGN(8) { __ovl_deess_start = .; KEEP(*(.ovl.deess)) . = ALIGN(4); __ovl_deess_end = .; KEEP(*(.ovl_gap.deess)) } > XFLASH
  .ovl_stutter : ALIGN(8) { __ovl_stutter_start = .; KEEP(*(.ovl.stutter)) . = ALIGN(4); __ovl_stutter_end = .; KEEP(*(.ovl_gap.stutter)) } > XFLASH
  .ovl_tapestop : ALIGN(8) { __ovl_tapestop_start = .; KEEP(*(.ovl.tapestop)) . = ALIGN(4); __ovl_tapestop_end = .; KEEP(*(.ovl_gap.tapestop)) } > XFLASH
  .ovl_glitch : ALIGN(8) { __ovl_glitch_start = .; KEEP(*(.ovl.glitch)) . = ALIGN(4); __ovl_glitch_end = .; KEEP(*(.ovl_gap.glitch)) } > XFLASH
  .ovl_fracture : ALIGN(8) { __ovl_fracture_start = .; KEEP(*(.ovl.fracture)) . = ALIGN(4); __ovl_fracture_end = .; KEEP(*(.ovl_gap.fracture)) } > XFLASH
  .ovl_autopan : ALIGN(8) { __ovl_autopan_start = .; KEEP(*(.ovl.autopan)) . = ALIGN(4); __ovl_autopan_end = .; KEEP(*(.ovl_gap.autopan)) } > XFLASH
  .ovl_pitchdly : ALIGN(8) { __ovl_pitchdly_start = .; KEEP(*(.ovl.pitchdly)) . = ALIGN(4); __ovl_pitchdly_end = .; KEEP(*(.ovl_gap.pitchdly)) } > XFLASH
  .ovl_ricochet : ALIGN(8) { __ovl_ricochet_start = .; KEEP(*(.ovl.ricochet)) . = ALIGN(4); __ovl_ricochet_end = .; KEEP(*(.ovl_gap.ricochet)) } > XFLASH
  .ovl_filtramp : ALIGN(8) { __ovl_filtramp_start = .; KEEP(*(.ovl.filtramp)) . = ALIGN(4); __ovl_filtramp_end = .; KEEP(*(.ovl_gap.filtramp)) } > XFLASH
  .ovl_havoc : ALIGN(8) { __ovl_havoc_start = .; KEEP(*(.ovl.havoc)) . = ALIGN(4); __ovl_havoc_end = .; KEEP(*(.ovl_gap.havoc)) } > XFLASH
  .ovl_bassdrv : ALIGN(8) { __ovl_bassdrv_start = .; KEEP(*(.ovl.bassdrv)) . = ALIGN(4); __ovl_bassdrv_end = .; KEEP(*(.ovl_gap.bassdrv)) } > XFLASH
  .ovl_freqout : ALIGN(8) { __ovl_freqout_start = .; KEEP(*(.ovl.freqout)) . = ALIGN(4); __ovl_freqout_end = .; KEEP(*(.ovl_gap.freqout)) } > XFLASH
  .ovl_point : ALIGN(8) { __ovl_point_start = .; KEEP(*(.ovl.point)) . = ALIGN(4); __ovl_point_end = .; KEEP(*(.ovl_gap.point)) } > XFLASH
  .ovl_gatelope : ALIGN(8) { __ovl_gatelope_start = .; KEEP(*(.ovl.gatelope)) . = ALIGN(4); __ovl_gatelope_end = .; KEEP(*(.ovl_gap.gatelope)) } > XFLASH
  .ovl_powersag : ALIGN(8) { __ovl_powersag_start = .; KEEP(*(.ovl.powersag)) . = ALIGN(4); __ovl_powersag_end = .; KEEP(*(.ovl_gap.powersag)) } > XFLASH
  .ovl_nasty : ALIGN(8) { __ovl_nasty_start = .; KEEP(*(.ovl.nasty)) . = ALIGN(4); __ovl_nasty_end = .; KEEP(*(.ovl_gap.nasty)) } > XFLASH
  .ovl_ensemble : ALIGN(8) { __ovl_ensemble_start = .; KEEP(*(.ovl.ensemble)) . = ALIGN(4); __ovl_ensemble_end = .; KEEP(*(.ovl_gap.ensemble)) } > XFLASH
  .ovl_flutter : ALIGN(8) { __ovl_flutter_start = .; KEEP(*(.ovl.flutter)) . = ALIGN(4); __ovl_flutter_end = .; KEEP(*(.ovl_gap.flutter)) } > XFLASH
  .ovl_formant : ALIGN(8) { __ovl_formant_start = .; KEEP(*(.ovl.formant)) . = ALIGN(4); __ovl_formant_end = .; KEEP(*(.ovl_gap.formant)) } > XFLASH
  .ovl_antdly : ALIGN(8) { __ovl_antdly_start = .; KEEP(*(.ovl.antdly)) . = ALIGN(4); __ovl_antdly_end = .; KEEP(*(.ovl_gap.antdly)) } > XFLASH
  .ovl_bassamp : ALIGN(8) { __ovl_bassamp_start = .; KEEP(*(.ovl.bassamp)) . = ALIGN(4); __ovl_bassamp_end = .; KEEP(*(.ovl_gap.bassamp)) } > XFLASH
  .ovl_suboct : ALIGN(8) { __ovl_suboct_start = .; KEEP(*(.ovl.suboct)) . = ALIGN(4); __ovl_suboct_end = .; KEEP(*(.ovl_gap.suboct)) } > XFLASH
  .ovl_basswah : ALIGN(8) { __ovl_basswah_start = .; KEEP(*(.ovl.basswah)) . = ALIGN(4); __ovl_basswah_end = .; KEEP(*(.ovl_gap.basswah)) } > XFLASH
  .ovl_exciter : ALIGN(8) { __ovl_exciter_start = .; KEEP(*(.ovl.exciter)) . = ALIGN(4); __ovl_exciter_end = .; KEEP(*(.ovl_gap.exciter)) } > XFLASH
  .ovl_ampleads : ALIGN(8) { __ovl_ampleads_start = .; KEEP(*(.ovl.ampleads)) . = ALIGN(4); __ovl_ampleads_end = .; KEEP(*(.ovl_gap.ampleads)) } > XFLASH
  .ovl_steps : ALIGN(8) { __ovl_steps_start = .; KEEP(*(.ovl.steps)) . = ALIGN(4); __ovl_steps_end = .; KEEP(*(.ovl_gap.steps)) } > XFLASH
  .ovl_synth : ALIGN(8) { __ovl_synth_start = .; KEEP(*(.ovl.synth)) . = ALIGN(4); __ovl_synth_end = .; KEEP(*(.ovl_gap.synth)) } > XFLASH
  .ovl_whammy : ALIGN(8) { __ovl_whammy_start = .; KEEP(*(.ovl.whammy)) . = ALIGN(4); __ovl_whammy_end = .; KEEP(*(.ovl_gap.whammy)) } > XFLASH
  .ovl_grain : ALIGN(8) { __ovl_grain_start = .; KEEP(*(.ovl.grain)) . = ALIGN(4); __ovl_grain_end = .; KEEP(*(.ovl_gap.grain)) } > XFLASH
  .ovl_pad : ALIGN(8) { __ovl_pad_start = .; KEEP(*(.ovl.pad)) . = ALIGN(4); __ovl_pad_end = .; KEEP(*(.ovl_gap.pad)) } > XFLASH
  .ovl_harmny : ALIGN(8) { __ovl_harmny_start = .; KEEP(*(.ovl.harmny)) . = ALIGN(4); __ovl_harmny_end = .; KEEP(*(.ovl_gap.harmny)) } > XFLASH
  .ovl_basseq : ALIGN(8) { __ovl_basseq_start = .; KEEP(*(.ovl.basseq)) . = ALIGN(4); __ovl_basseq_end = .; KEEP(*(.ovl_gap.basseq)) } > XFLASH
  .ovl_bpmod : ALIGN(8) { __ovl_bpmod_start = .; KEEP(*(.ovl.bpmod)) . = ALIGN(4); __ovl_bpmod_end = .; KEEP(*(.ovl_gap.bpmod)) } > XFLASH
  .ovl_bptrem : ALIGN(8) { __ovl_bptrem_start = .; KEEP(*(.ovl.bptrem)) . = ALIGN(4); __ovl_bptrem_end = .; KEEP(*(.ovl_gap.bptrem)) } > XFLASH
  .ovl_bpecho : ALIGN(8) { __ovl_bpecho_start = .; KEEP(*(.ovl.bpecho)) . = ALIGN(4); __ovl_bpecho_end = .; KEEP(*(.ovl_gap.bpecho)) } > XFLASH
  .ovl_mz : ALIGN(8) { __ovl_mz_start = .; KEEP(*(.ovl.mz)) KEEP(*(.ovl_data.mz)) . = ALIGN(4); __ovl_mz_end = .; KEEP(*(.ovl_gap.mz)) } > XFLASH
  .ovl_dm2_ring : ALIGN(8) { __ovl_dm2_ring_start = .; KEEP(*(.ovl.dm2_ring)) . = ALIGN(4); __ovl_dm2_ring_end = .; KEEP(*(.ovl_gap.dm2_ring)) } > XFLASH
  .ovl_tape_ring : ALIGN(8) { __ovl_tape_ring_start = .; KEEP(*(.ovl.tape_ring)) . = ALIGN(4); __ovl_tape_ring_end = .; KEEP(*(.ovl_gap.tape_ring)) } > XFLASH
  .ovl_pingpong_ring : ALIGN(8) { __ovl_pingpong_ring_start = .; KEEP(*(.ovl.pingpong_ring)) . = ALIGN(4); __ovl_pingpong_ring_end = .; KEEP(*(.ovl_gap.pingpong_ring)) } > XFLASH
  .ovl_clearcoat_ring : ALIGN(8) { __ovl_clearcoat_ring_start = .; KEEP(*(.ovl.clearcoat_ring)) . = ALIGN(4); __ovl_clearcoat_ring_end = .; KEEP(*(.ovl_gap.clearcoat_ring)) } > XFLASH
  .ovl_verbity2_ring : ALIGN(8) { __ovl_verbity2_ring_start = .; KEEP(*(.ovl.verbity2_ring)) . = ALIGN(4); __ovl_verbity2_ring_end = .; KEEP(*(.ovl_gap.verbity2_ring)) } > XFLASH
  .ovl_duckverb_ring : ALIGN(8) { __ovl_duckverb_ring_start = .; KEEP(*(.ovl.duckverb_ring)) . = ALIGN(4); __ovl_duckverb_ring_end = .; KEEP(*(.ovl_gap.duckverb_ring)) } > XFLASH
  .ovl_shimmer_ring : ALIGN(8) { __ovl_shimmer_ring_start = .; KEEP(*(.ovl.shimmer_ring)) . = ALIGN(4); __ovl_shimmer_ring_end = .; KEEP(*(.ovl_gap.shimmer_ring)) } > XFLASH
  .ovl_reverse_ring : ALIGN(8) { __ovl_reverse_ring_start = .; KEEP(*(.ovl.reverse_ring)) . = ALIGN(4); __ovl_reverse_ring_end = .; KEEP(*(.ovl_gap.reverse_ring)) } > XFLASH
  .frost_global_eq : ALIGN(4) { *(.frost_global_eq) *(.frost_xcode) *(.frost_xdata) KEEP(*(.frost_legacy_reverb_code)) *(.frost_xcode_tail) *(.frost_xcode_tail.*) *(.frost_xrodata) . = ALIGN(4); __lab_bank_start = .; KEEP(*(.lab_bank)) __lab_bank_end = .; } > XFLASH
  .ovl_labarp : ALIGN(8) { __ovl_labarp_start = .; KEEP(*(.ovl.labarp)) KEEP(*(.ovl_data.labarp)) . = ALIGN(8); __ovl_labarp_end = .; } > XFLASH
  .ovl_labfart : ALIGN(8) { __ovl_labfart_start = .; KEEP(*(.ovl.labfart)) KEEP(*(.ovl_data.labfart)) . = ALIGN(8); __ovl_labfart_end = .; } > XFLASH
  .ovl_labsample : ALIGN(8) { __ovl_labsample_start = .; KEEP(*(.ovl.labsample)) KEEP(*(.ovl_data.labsample)) KEEP(*(.lab_step)) . = ALIGN(8); __ovl_labsample_end = .; } > XFLASH
  .large_workspaces (NOLOAD) : { __large_start = .; *(.frost_large_workspaces) *(.frost_large_workspaces.*) } > LARGE
  .large 0x1001BDC4 (NOLOAD) : { *(.large*) *(.frost_ram_tail) *(.frost_ram_tail.*) . = ALIGN(8); __frost_ram_last_start = .; *(.frost_ram_last) *(.frost_ram_last.*) . = ALIGN(4); __large_end = .; } > LARGE
  /DISCARD/ : { *(.ARM.exidx*) *(.comment) *(.ARM.attributes) }
}
ASSERT(__ovl_ts_start % 8 == 0 && __ovl_ts_start / 8 < 65536, "overlay ts: start")
ASSERT(__ovl_ts_end - __ovl_ts_start + 7 < 65536, "overlay ts: size")
ASSERT(frost_ts_sample >= __ovl_ts_start && frost_ts_sample < __ovl_ts_end && frost_ts_sample + 1 - __ovl_ts_start < 65536, "overlay ts: entry")
ASSERT(__ovl_bd2_start % 8 == 0 && __ovl_bd2_start / 8 < 65536, "overlay bd2: start")
ASSERT(__ovl_bd2_end - __ovl_bd2_start + 7 < 65536, "overlay bd2: size")
ASSERT(frost_bd2_sample >= __ovl_bd2_start && frost_bd2_sample < __ovl_bd2_end && frost_bd2_sample + 1 - __ovl_bd2_start < 65536, "overlay bd2: entry")
ASSERT(__ovl_klon_start % 8 == 0 && __ovl_klon_start / 8 < 65536, "overlay klon: start")
ASSERT(__ovl_klon_end - __ovl_klon_start + 7 < 65536, "overlay klon: size")
ASSERT(frost_klon_sample >= __ovl_klon_start && frost_klon_sample < __ovl_klon_end && frost_klon_sample + 1 - __ovl_klon_start < 65536, "overlay klon: entry")
ASSERT(__ovl_bb_start % 8 == 0 && __ovl_bb_start / 8 < 65536, "overlay bb: start")
ASSERT(__ovl_bb_end - __ovl_bb_start + 7 < 65536, "overlay bb: size")
ASSERT(frost_bluesbreaker_sample >= __ovl_bb_start && frost_bluesbreaker_sample < __ovl_bb_end && frost_bluesbreaker_sample + 1 - __ovl_bb_start < 65536, "overlay bb: entry")
ASSERT(__ovl_ocd_start % 8 == 0 && __ovl_ocd_start / 8 < 65536, "overlay ocd: start")
ASSERT(__ovl_ocd_end - __ovl_ocd_start + 7 < 65536, "overlay ocd: size")
ASSERT(frost_ocd_sample >= __ovl_ocd_start && frost_ocd_sample < __ovl_ocd_end && frost_ocd_sample + 1 - __ovl_ocd_start < 65536, "overlay ocd: entry")
ASSERT(__ovl_rat_start % 8 == 0 && __ovl_rat_start / 8 < 65536, "overlay rat: start")
ASSERT(__ovl_rat_end - __ovl_rat_start + 7 < 65536, "overlay rat: size")
ASSERT(frost_rat_sample >= __ovl_rat_start && frost_rat_sample < __ovl_rat_end && frost_rat_sample + 1 - __ovl_rat_start < 65536, "overlay rat: entry")
ASSERT(__ovl_distplus_start % 8 == 0 && __ovl_distplus_start / 8 < 65536, "overlay distplus: start")
ASSERT(__ovl_distplus_end - __ovl_distplus_start + 7 < 65536, "overlay distplus: size")
ASSERT(frost_distplus_sample >= __ovl_distplus_start && frost_distplus_sample < __ovl_distplus_end && frost_distplus_sample + 1 - __ovl_distplus_start < 65536, "overlay distplus: entry")
ASSERT(__ovl_dynacomp_start % 8 == 0 && __ovl_dynacomp_start / 8 < 65536, "overlay dynacomp: start")
ASSERT(__ovl_dynacomp_end - __ovl_dynacomp_start + 7 < 65536, "overlay dynacomp: size")
ASSERT(frost_dynacomp_sample >= __ovl_dynacomp_start && frost_dynacomp_sample < __ovl_dynacomp_end && frost_dynacomp_sample + 1 - __ovl_dynacomp_start < 65536, "overlay dynacomp: entry")
ASSERT(__ovl_compplus_start % 8 == 0 && __ovl_compplus_start / 8 < 65536, "overlay compplus: start")
ASSERT(__ovl_compplus_end - __ovl_compplus_start + 7 < 65536, "overlay compplus: size")
ASSERT(frost_compplus_sample >= __ovl_compplus_start && frost_compplus_sample < __ovl_compplus_end && frost_compplus_sample + 1 - __ovl_compplus_start < 65536, "overlay compplus: entry")
ASSERT(__ovl_ge9_start % 8 == 0 && __ovl_ge9_start / 8 < 65536, "overlay ge9: start")
ASSERT(__ovl_ge9_end - __ovl_ge9_start + 7 < 65536, "overlay ge9: size")
ASSERT(frost_ge9_sample >= __ovl_ge9_start && frost_ge9_sample < __ovl_ge9_end && frost_ge9_sample + 1 - __ovl_ge9_start < 65536, "overlay ge9: entry")
ASSERT(__ovl_ns2_start % 8 == 0 && __ovl_ns2_start / 8 < 65536, "overlay ns2: start")
ASSERT(__ovl_ns2_end - __ovl_ns2_start + 7 < 65536, "overlay ns2: size")
ASSERT(frost_ns2_sample >= __ovl_ns2_start && frost_ns2_sample < __ovl_ns2_end && frost_ns2_sample + 1 - __ovl_ns2_start < 65536, "overlay ns2: entry")
ASSERT(__ovl_phase90_start % 8 == 0 && __ovl_phase90_start / 8 < 65536, "overlay phase90: start")
ASSERT(__ovl_phase90_end - __ovl_phase90_start + 7 < 65536, "overlay phase90: size")
ASSERT(frost_phase90_sample >= __ovl_phase90_start && frost_phase90_sample < __ovl_phase90_end && frost_phase90_sample + 1 - __ovl_phase90_start < 65536, "overlay phase90: entry")
ASSERT(__ovl_univibe_start % 8 == 0 && __ovl_univibe_start / 8 < 65536, "overlay univibe: start")
ASSERT(__ovl_univibe_end - __ovl_univibe_start + 7 < 65536, "overlay univibe: size")
ASSERT(frost_univibe_sample >= __ovl_univibe_start && frost_univibe_sample < __ovl_univibe_end && frost_univibe_sample + 1 - __ovl_univibe_start < 65536, "overlay univibe: entry")
ASSERT(__ovl_tr2_start % 8 == 0 && __ovl_tr2_start / 8 < 65536, "overlay tr2: start")
ASSERT(__ovl_tr2_end - __ovl_tr2_start + 7 < 65536, "overlay tr2: size")
ASSERT(frost_tr2_sample >= __ovl_tr2_start && frost_tr2_sample < __ovl_tr2_end && frost_tr2_sample + 1 - __ovl_tr2_start < 65536, "overlay tr2: entry")
ASSERT(__ovl_mistress_start % 8 == 0 && __ovl_mistress_start / 8 < 65536, "overlay mistress: start")
ASSERT(__ovl_mistress_end - __ovl_mistress_start + 7 < 65536, "overlay mistress: size")
ASSERT(frost_mistress_sample >= __ovl_mistress_start && frost_mistress_sample < __ovl_mistress_end && frost_mistress_sample + 1 - __ovl_mistress_start < 65536, "overlay mistress: entry")
ASSERT(__ovl_m117_start % 8 == 0 && __ovl_m117_start / 8 < 65536, "overlay m117: start")
ASSERT(__ovl_m117_end - __ovl_m117_start + 7 < 65536, "overlay m117: size")
ASSERT(frost_m117_sample >= __ovl_m117_start && frost_m117_sample < __ovl_m117_end && frost_m117_sample + 1 - __ovl_m117_start < 65536, "overlay m117: entry")
ASSERT(__ovl_vb2_start % 8 == 0 && __ovl_vb2_start / 8 < 65536, "overlay vb2: start")
ASSERT(__ovl_vb2_end - __ovl_vb2_start + 7 < 65536, "overlay vb2: size")
ASSERT(frost_vb2_sample >= __ovl_vb2_start && frost_vb2_sample < __ovl_vb2_end && frost_vb2_sample + 1 - __ovl_vb2_start < 65536, "overlay vb2: entry")
ASSERT(__ovl_dd3_start % 8 == 0 && __ovl_dd3_start / 8 < 65536, "overlay dd3: start")
ASSERT(__ovl_dd3_end - __ovl_dd3_start + 7 < 65536, "overlay dd3: size")
ASSERT(frost_dd3_sample >= __ovl_dd3_start && frost_dd3_sample < __ovl_dd3_end && frost_dd3_sample + 1 - __ovl_dd3_start < 65536, "overlay dd3: entry")
ASSERT(__ovl_dm2_start % 8 == 0 && __ovl_dm2_start / 8 < 65536, "overlay dm2: start")
ASSERT(__ovl_dm2_end - __ovl_dm2_start + 7 < 65536, "overlay dm2: size")
ASSERT(frost_dm2_sample >= __ovl_dm2_start && frost_dm2_sample < __ovl_dm2_end && frost_dm2_sample + 1 - __ovl_dm2_start < 65536, "overlay dm2: entry")
ASSERT(__ovl_pog_start % 8 == 0 && __ovl_pog_start / 8 < 65536, "overlay pog: start")
ASSERT(__ovl_pog_end - __ovl_pog_start + 7 < 65536, "overlay pog: size")
ASSERT(frost_octave_sample >= __ovl_pog_start && frost_octave_sample < __ovl_pog_end && frost_octave_sample + 1 - __ovl_pog_start < 65536, "overlay pog: entry")
ASSERT(__ovl_fcm_start % 8 == 0 && __ovl_fcm_start / 8 < 65536, "overlay fcm: start")
ASSERT(__ovl_fcm_end - __ovl_fcm_start + 7 < 65536, "overlay fcm: size")
ASSERT(frost_fcm_sample >= __ovl_fcm_start && frost_fcm_sample < __ovl_fcm_end && frost_fcm_sample + 1 - __ovl_fcm_start < 65536, "overlay fcm: entry")
ASSERT(__ovl_drop_start % 8 == 0 && __ovl_drop_start / 8 < 65536, "overlay drop: start")
ASSERT(__ovl_drop_end - __ovl_drop_start + 7 < 65536, "overlay drop: size")
ASSERT(frost_drop_sample >= __ovl_drop_start && frost_drop_sample < __ovl_drop_end && frost_drop_sample + 1 - __ovl_drop_start < 65536, "overlay drop: entry")
ASSERT(__ovl_ns1x_start % 8 == 0 && __ovl_ns1x_start / 8 < 65536, "overlay ns1x: start")
ASSERT(__ovl_ns1x_end - __ovl_ns1x_start + 7 < 65536, "overlay ns1x: size")
ASSERT(frost_ns1x_sample >= __ovl_ns1x_start && frost_ns1x_sample < __ovl_ns1x_end && frost_ns1x_sample + 1 - __ovl_ns1x_start < 65536, "overlay ns1x: entry")
ASSERT(__ovl_multiband_start % 8 == 0 && __ovl_multiband_start / 8 < 65536, "overlay multiband: start")
ASSERT(__ovl_multiband_end - __ovl_multiband_start + 7 < 65536, "overlay multiband: size")
ASSERT(frost_multiband_sample >= __ovl_multiband_start && frost_multiband_sample < __ovl_multiband_end && frost_multiband_sample + 1 - __ovl_multiband_start < 65536, "overlay multiband: entry")
ASSERT(__ovl_hlpf_start % 8 == 0 && __ovl_hlpf_start / 8 < 65536, "overlay hlpf: start")
ASSERT(__ovl_hlpf_end - __ovl_hlpf_start + 7 < 65536, "overlay hlpf: size")
ASSERT(frost_hlpf_sample >= __ovl_hlpf_start && frost_hlpf_sample < __ovl_hlpf_end && frost_hlpf_sample + 1 - __ovl_hlpf_start < 65536, "overlay hlpf: entry")
ASSERT(__ovl_autowah_start % 8 == 0 && __ovl_autowah_start / 8 < 65536, "overlay autowah: start")
ASSERT(__ovl_autowah_end - __ovl_autowah_start + 7 < 65536, "overlay autowah: size")
ASSERT(frost_autowah_sample >= __ovl_autowah_start && frost_autowah_sample < __ovl_autowah_end && frost_autowah_sample + 1 - __ovl_autowah_start < 65536, "overlay autowah: entry")
ASSERT(__ovl_treble_boost_start % 8 == 0 && __ovl_treble_boost_start / 8 < 65536, "overlay treble_boost: start")
ASSERT(__ovl_treble_boost_end - __ovl_treble_boost_start + 7 < 65536, "overlay treble_boost: size")
ASSERT(frost_treble_boost_sample >= __ovl_treble_boost_start && frost_treble_boost_sample < __ovl_treble_boost_end && frost_treble_boost_sample + 1 - __ovl_treble_boost_start < 65536, "overlay treble_boost: entry")
ASSERT(__ovl_foxx_start % 8 == 0 && __ovl_foxx_start / 8 < 65536, "overlay foxx: start")
ASSERT(__ovl_foxx_end - __ovl_foxx_start + 7 < 65536, "overlay foxx: size")
ASSERT(frost_foxx_sample >= __ovl_foxx_start && frost_foxx_sample < __ovl_foxx_end && frost_foxx_sample + 1 - __ovl_foxx_start < 65536, "overlay foxx: entry")
ASSERT(__ovl_tape_start % 8 == 0 && __ovl_tape_start / 8 < 65536, "overlay tape: start")
ASSERT(__ovl_tape_end - __ovl_tape_start + 7 < 65536, "overlay tape: size")
ASSERT(frost_tape_sample >= __ovl_tape_start && frost_tape_sample < __ovl_tape_end && frost_tape_sample + 1 - __ovl_tape_start < 65536, "overlay tape: entry")
ASSERT(__ovl_vintage_fuzz_start % 8 == 0 && __ovl_vintage_fuzz_start / 8 < 65536, "overlay vintage_fuzz: start")
ASSERT(__ovl_vintage_fuzz_end - __ovl_vintage_fuzz_start + 7 < 65536, "overlay vintage_fuzz: size")
ASSERT(frost_vintage_fuzz_sample >= __ovl_vintage_fuzz_start && frost_vintage_fuzz_sample < __ovl_vintage_fuzz_end && frost_vintage_fuzz_sample + 1 - __ovl_vintage_fuzz_start < 65536, "overlay vintage_fuzz: entry")
ASSERT(__ovl_acoustic_start % 8 == 0 && __ovl_acoustic_start / 8 < 65536, "overlay acoustic: start")
ASSERT(__ovl_acoustic_end - __ovl_acoustic_start + 7 < 65536, "overlay acoustic: size")
ASSERT(frost_acoustic_sample >= __ovl_acoustic_start && frost_acoustic_sample < __ovl_acoustic_end && frost_acoustic_sample + 1 - __ovl_acoustic_start < 65536, "overlay acoustic: entry")
ASSERT(__ovl_ampheads_start % 8 == 0 && __ovl_ampheads_start / 8 < 65536, "overlay ampheads: start")
ASSERT(__ovl_ampheads_end - __ovl_ampheads_start + 7 < 65536, "overlay ampheads: size")
ASSERT(frost_amphead_sample >= __ovl_ampheads_start && frost_amphead_sample < __ovl_ampheads_end && frost_amphead_sample + 1 - __ovl_ampheads_start < 65536, "overlay ampheads: entry")
ASSERT(__ovl_rotary_start % 8 == 0 && __ovl_rotary_start / 8 < 65536, "overlay rotary: start")
ASSERT(__ovl_rotary_end - __ovl_rotary_start + 7 < 65536, "overlay rotary: size")
ASSERT(frost_rotary_sample >= __ovl_rotary_start && frost_rotary_sample < __ovl_rotary_end && frost_rotary_sample + 1 - __ovl_rotary_start < 65536, "overlay rotary: entry")
ASSERT(__ovl_ringmod_start % 8 == 0 && __ovl_ringmod_start / 8 < 65536, "overlay ringmod: start")
ASSERT(__ovl_ringmod_end - __ovl_ringmod_start + 7 < 65536, "overlay ringmod: size")
ASSERT(frost_ringmod_sample >= __ovl_ringmod_start && frost_ringmod_sample < __ovl_ringmod_end && frost_ringmod_sample + 1 - __ovl_ringmod_start < 65536, "overlay ringmod: entry")
ASSERT(__ovl_crusher_start % 8 == 0 && __ovl_crusher_start / 8 < 65536, "overlay crusher: start")
ASSERT(__ovl_crusher_end - __ovl_crusher_start + 7 < 65536, "overlay crusher: size")
ASSERT(frost_crusher_sample >= __ovl_crusher_start && frost_crusher_sample < __ovl_crusher_end && frost_crusher_sample + 1 - __ovl_crusher_start < 65536, "overlay crusher: entry")
ASSERT(__ovl_harmtrem_start % 8 == 0 && __ovl_harmtrem_start / 8 < 65536, "overlay harmtrem: start")
ASSERT(__ovl_harmtrem_end - __ovl_harmtrem_start + 7 < 65536, "overlay harmtrem: size")
ASSERT(frost_harmtrem_sample >= __ovl_harmtrem_start && frost_harmtrem_sample < __ovl_harmtrem_end && frost_harmtrem_sample + 1 - __ovl_harmtrem_start < 65536, "overlay harmtrem: entry")
ASSERT(__ovl_muff_start % 8 == 0 && __ovl_muff_start / 8 < 65536, "overlay muff: start")
ASSERT(__ovl_muff_end - __ovl_muff_start + 7 < 65536, "overlay muff: size")
ASSERT(frost_muff_sample >= __ovl_muff_start && frost_muff_sample < __ovl_muff_end && frost_muff_sample + 1 - __ovl_muff_start < 65536, "overlay muff: entry")
ASSERT(__ovl_swell_start % 8 == 0 && __ovl_swell_start / 8 < 65536, "overlay swell: start")
ASSERT(__ovl_swell_end - __ovl_swell_start + 7 < 65536, "overlay swell: size")
ASSERT(frost_swell_sample >= __ovl_swell_start && frost_swell_sample < __ovl_swell_end && frost_swell_sample + 1 - __ovl_swell_start < 65536, "overlay swell: entry")
ASSERT(__ovl_cali_eq_start % 8 == 0 && __ovl_cali_eq_start / 8 < 65536, "overlay cali_eq: start")
ASSERT(__ovl_cali_eq_end - __ovl_cali_eq_start + 7 < 65536, "overlay cali_eq: size")
ASSERT(frost_cali_eq_sample >= __ovl_cali_eq_start && frost_cali_eq_sample < __ovl_cali_eq_end && frost_cali_eq_sample + 1 - __ovl_cali_eq_start < 65536, "overlay cali_eq: entry")
ASSERT(__ovl_pingpong_start % 8 == 0 && __ovl_pingpong_start / 8 < 65536, "overlay pingpong: start")
ASSERT(__ovl_pingpong_end - __ovl_pingpong_start + 7 < 65536, "overlay pingpong: size")
ASSERT(frost_pingpong_sample >= __ovl_pingpong_start && frost_pingpong_sample < __ovl_pingpong_end && frost_pingpong_sample + 1 - __ovl_pingpong_start < 65536, "overlay pingpong: entry")
ASSERT(__ovl_sl100_start % 8 == 0 && __ovl_sl100_start / 8 < 65536, "overlay sl100: start")
ASSERT(__ovl_sl100_end - __ovl_sl100_start + 7 < 65536, "overlay sl100: size")
ASSERT(frost_sl100_sample >= __ovl_sl100_start && frost_sl100_sample < __ovl_sl100_end && frost_sl100_sample + 1 - __ovl_sl100_start < 65536, "overlay sl100: entry")
ASSERT(__ovl_sd1_start % 8 == 0 && __ovl_sd1_start / 8 < 65536, "overlay sd1: start")
ASSERT(__ovl_sd1_end - __ovl_sd1_start + 7 < 65536, "overlay sd1: size")
ASSERT(frost_sd1_sample >= __ovl_sd1_start && frost_sd1_sample < __ovl_sd1_end && frost_sd1_sample + 1 - __ovl_sd1_start < 65536, "overlay sd1: entry")
ASSERT(__ovl_mt2_start % 8 == 0 && __ovl_mt2_start / 8 < 65536, "overlay mt2: start")
ASSERT(__ovl_mt2_end - __ovl_mt2_start + 7 < 65536, "overlay mt2: size")
ASSERT(frost_mt2_sample >= __ovl_mt2_start && frost_mt2_sample < __ovl_mt2_end && frost_mt2_sample + 1 - __ovl_mt2_start < 65536, "overlay mt2: entry")
ASSERT(__ovl_hm2_start % 8 == 0 && __ovl_hm2_start / 8 < 65536, "overlay hm2: start")
ASSERT(__ovl_hm2_end - __ovl_hm2_start + 7 < 65536, "overlay hm2: size")
ASSERT(frost_hm2_sample >= __ovl_hm2_start && frost_hm2_sample < __ovl_hm2_end && frost_hm2_sample + 1 - __ovl_hm2_start < 65536, "overlay hm2: entry")
ASSERT(__ovl_fz2_start % 8 == 0 && __ovl_fz2_start / 8 < 65536, "overlay fz2: start")
ASSERT(__ovl_fz2_end - __ovl_fz2_start + 7 < 65536, "overlay fz2: size")
ASSERT(frost_fz2_sample >= __ovl_fz2_start && frost_fz2_sample < __ovl_fz2_end && frost_fz2_sample + 1 - __ovl_fz2_start < 65536, "overlay fz2: entry")
ASSERT(__ovl_bass_start % 8 == 0 && __ovl_bass_start / 8 < 65536, "overlay bass: start")
ASSERT(__ovl_bass_end - __ovl_bass_start + 7 < 65536, "overlay bass: size")
ASSERT(frost_bass_sample >= __ovl_bass_start && frost_bass_sample < __ovl_bass_end && frost_bass_sample + 1 - __ovl_bass_start < 65536, "overlay bass: entry")
ASSERT(__ovl_wah_start % 8 == 0 && __ovl_wah_start / 8 < 65536, "overlay wah: start")
ASSERT(__ovl_wah_end - __ovl_wah_start + 7 < 65536, "overlay wah: size")
ASSERT(frost_wah_sample >= __ovl_wah_start && frost_wah_sample < __ovl_wah_end && frost_wah_sample + 1 - __ovl_wah_start < 65536, "overlay wah: entry")
ASSERT(__ovl_shimmer_start % 8 == 0 && __ovl_shimmer_start / 8 < 65536, "overlay shimmer: start")
ASSERT(__ovl_shimmer_end - __ovl_shimmer_start + 7 < 65536, "overlay shimmer: size")
ASSERT(frost_shimmer_sample >= __ovl_shimmer_start && frost_shimmer_sample < __ovl_shimmer_end && frost_shimmer_sample + 1 - __ovl_shimmer_start < 65536, "overlay shimmer: entry")
ASSERT(__ovl_tapesat_start % 8 == 0 && __ovl_tapesat_start / 8 < 65536, "overlay tapesat: start")
ASSERT(__ovl_tapesat_end - __ovl_tapesat_start + 7 < 65536, "overlay tapesat: size")
ASSERT(frost_tapesat_sample >= __ovl_tapesat_start && frost_tapesat_sample < __ovl_tapesat_end && frost_tapesat_sample + 1 - __ovl_tapesat_start < 65536, "overlay tapesat: entry")
ASSERT(__ovl_freeze_start % 8 == 0 && __ovl_freeze_start / 8 < 65536, "overlay freeze: start")
ASSERT(__ovl_freeze_end - __ovl_freeze_start + 7 < 65536, "overlay freeze: size")
ASSERT(frost_freeze_sample >= __ovl_freeze_start && frost_freeze_sample < __ovl_freeze_end && frost_freeze_sample + 1 - __ovl_freeze_start < 65536, "overlay freeze: entry")
ASSERT(__ovl_reverse_start % 8 == 0 && __ovl_reverse_start / 8 < 65536, "overlay reverse: start")
ASSERT(__ovl_reverse_end - __ovl_reverse_start + 7 < 65536, "overlay reverse: size")
ASSERT(frost_reverse_sample >= __ovl_reverse_start && frost_reverse_sample < __ovl_reverse_end && frost_reverse_sample + 1 - __ovl_reverse_start < 65536, "overlay reverse: entry")
ASSERT(__ovl_lofi_start % 8 == 0 && __ovl_lofi_start / 8 < 65536, "overlay lofi: start")
ASSERT(__ovl_lofi_end - __ovl_lofi_start + 7 < 65536, "overlay lofi: size")
ASSERT(frost_lofi_sample >= __ovl_lofi_start && frost_lofi_sample < __ovl_lofi_end && frost_lofi_sample + 1 - __ovl_lofi_start < 65536, "overlay lofi: entry")
ASSERT(__ovl_verbity2_start % 8 == 0 && __ovl_verbity2_start / 8 < 65536, "overlay verbity2: start")
ASSERT(__ovl_verbity2_end - __ovl_verbity2_start + 7 < 65536, "overlay verbity2: size")
ASSERT(frost_verbity2_sample >= __ovl_verbity2_start && frost_verbity2_sample < __ovl_verbity2_end && frost_verbity2_sample + 1 - __ovl_verbity2_start < 65536, "overlay verbity2: entry")
ASSERT(__ovl_duckverb_start % 8 == 0 && __ovl_duckverb_start / 8 < 65536, "overlay duckverb: start")
ASSERT(__ovl_duckverb_end - __ovl_duckverb_start + 7 < 65536, "overlay duckverb: size")
ASSERT(frost_duckverb_sample >= __ovl_duckverb_start && frost_duckverb_sample < __ovl_duckverb_end && frost_duckverb_sample + 1 - __ovl_duckverb_start < 65536, "overlay duckverb: entry")
ASSERT(__ovl_clearcoat_start % 8 == 0 && __ovl_clearcoat_start / 8 < 65536, "overlay clearcoat: start")
ASSERT(__ovl_clearcoat_end - __ovl_clearcoat_start + 7 < 65536, "overlay clearcoat: size")
ASSERT(frost_clearcoat_sample >= __ovl_clearcoat_start && frost_clearcoat_sample < __ovl_clearcoat_end && frost_clearcoat_sample + 1 - __ovl_clearcoat_start < 65536, "overlay clearcoat: entry")
ASSERT(__ovl_clipper_start % 8 == 0 && __ovl_clipper_start / 8 < 65536, "overlay clipper: start")
ASSERT(__ovl_clipper_end - __ovl_clipper_start + 7 < 65536, "overlay clipper: size")
ASSERT(frost_clipper_sample >= __ovl_clipper_start && frost_clipper_sample < __ovl_clipper_end && frost_clipper_sample + 1 - __ovl_clipper_start < 65536, "overlay clipper: entry")
ASSERT(__ovl_doubler_start % 8 == 0 && __ovl_doubler_start / 8 < 65536, "overlay doubler: start")
ASSERT(__ovl_doubler_end - __ovl_doubler_start + 7 < 65536, "overlay doubler: size")
ASSERT(frost_doubler_sample >= __ovl_doubler_start && frost_doubler_sample < __ovl_doubler_end && frost_doubler_sample + 1 - __ovl_doubler_start < 65536, "overlay doubler: entry")
ASSERT(__ovl_dualecho_start % 8 == 0 && __ovl_dualecho_start / 8 < 65536, "overlay dualecho: start")
ASSERT(__ovl_dualecho_end - __ovl_dualecho_start + 7 < 65536, "overlay dualecho: size")
ASSERT(frost_dualecho_sample >= __ovl_dualecho_start && frost_dualecho_sample < __ovl_dualecho_end && frost_dualecho_sample + 1 - __ovl_dualecho_start < 65536, "overlay dualecho: entry")
ASSERT(__ovl_octavia_start % 8 == 0 && __ovl_octavia_start / 8 < 65536, "overlay octavia: start")
ASSERT(__ovl_octavia_end - __ovl_octavia_start + 7 < 65536, "overlay octavia: size")
ASSERT(frost_octavia_sample >= __ovl_octavia_start && frost_octavia_sample < __ovl_octavia_end && frost_octavia_sample + 1 - __ovl_octavia_start < 65536, "overlay octavia: entry")
ASSERT(__ovl_slicer_start % 8 == 0 && __ovl_slicer_start / 8 < 65536, "overlay slicer: start")
ASSERT(__ovl_slicer_end - __ovl_slicer_start + 7 < 65536, "overlay slicer: size")
ASSERT(frost_slicer_sample >= __ovl_slicer_start && frost_slicer_sample < __ovl_slicer_end && frost_slicer_sample + 1 - __ovl_slicer_start < 65536, "overlay slicer: entry")
ASSERT(__ovl_opto_start % 8 == 0 && __ovl_opto_start / 8 < 65536, "overlay opto: start")
ASSERT(__ovl_opto_end - __ovl_opto_start + 7 < 65536, "overlay opto: size")
ASSERT(frost_opto_sample >= __ovl_opto_start && frost_opto_sample < __ovl_opto_end && frost_opto_sample + 1 - __ovl_opto_start < 65536, "overlay opto: entry")
ASSERT(__ovl_timmy_start % 8 == 0 && __ovl_timmy_start / 8 < 65536, "overlay timmy: start")
ASSERT(__ovl_timmy_end - __ovl_timmy_start + 7 < 65536, "overlay timmy: size")
ASSERT(frost_timmy_sample >= __ovl_timmy_start && frost_timmy_sample < __ovl_timmy_end && frost_timmy_sample + 1 - __ovl_timmy_start < 65536, "overlay timmy: entry")
ASSERT(__ovl_deess_start % 8 == 0 && __ovl_deess_start / 8 < 65536, "overlay deess: start")
ASSERT(__ovl_deess_end - __ovl_deess_start + 7 < 65536, "overlay deess: size")
ASSERT(frost_deess_sample >= __ovl_deess_start && frost_deess_sample < __ovl_deess_end && frost_deess_sample + 1 - __ovl_deess_start < 65536, "overlay deess: entry")
ASSERT(__ovl_stutter_start % 8 == 0 && __ovl_stutter_start / 8 < 65536, "overlay stutter: start")
ASSERT(__ovl_stutter_end - __ovl_stutter_start + 7 < 65536, "overlay stutter: size")
ASSERT(frost_stutter_sample >= __ovl_stutter_start && frost_stutter_sample < __ovl_stutter_end && frost_stutter_sample + 1 - __ovl_stutter_start < 65536, "overlay stutter: entry")
ASSERT(__ovl_tapestop_start % 8 == 0 && __ovl_tapestop_start / 8 < 65536, "overlay tapestop: start")
ASSERT(__ovl_tapestop_end - __ovl_tapestop_start + 7 < 65536, "overlay tapestop: size")
ASSERT(frost_tapestop_sample >= __ovl_tapestop_start && frost_tapestop_sample < __ovl_tapestop_end && frost_tapestop_sample + 1 - __ovl_tapestop_start < 65536, "overlay tapestop: entry")
ASSERT(__ovl_glitch_start % 8 == 0 && __ovl_glitch_start / 8 < 65536, "overlay glitch: start")
ASSERT(__ovl_glitch_end - __ovl_glitch_start + 7 < 65536, "overlay glitch: size")
ASSERT(frost_glitch_sample >= __ovl_glitch_start && frost_glitch_sample < __ovl_glitch_end && frost_glitch_sample + 1 - __ovl_glitch_start < 65536, "overlay glitch: entry")
ASSERT(__ovl_fracture_start % 8 == 0 && __ovl_fracture_start / 8 < 65536, "overlay fracture: start")
ASSERT(__ovl_fracture_end - __ovl_fracture_start + 7 < 65536, "overlay fracture: size")
ASSERT(frost_fracture_sample >= __ovl_fracture_start && frost_fracture_sample < __ovl_fracture_end && frost_fracture_sample + 1 - __ovl_fracture_start < 65536, "overlay fracture: entry")
ASSERT(__ovl_autopan_start % 8 == 0 && __ovl_autopan_start / 8 < 65536, "overlay autopan: start")
ASSERT(__ovl_autopan_end - __ovl_autopan_start + 7 < 65536, "overlay autopan: size")
ASSERT(frost_autopan_sample >= __ovl_autopan_start && frost_autopan_sample < __ovl_autopan_end && frost_autopan_sample + 1 - __ovl_autopan_start < 65536, "overlay autopan: entry")
ASSERT(__ovl_pitchdly_start % 8 == 0 && __ovl_pitchdly_start / 8 < 65536, "overlay pitchdly: start")
ASSERT(__ovl_pitchdly_end - __ovl_pitchdly_start + 7 < 65536, "overlay pitchdly: size")
ASSERT(frost_pitchdly_sample >= __ovl_pitchdly_start && frost_pitchdly_sample < __ovl_pitchdly_end && frost_pitchdly_sample + 1 - __ovl_pitchdly_start < 65536, "overlay pitchdly: entry")
ASSERT(__ovl_ricochet_start % 8 == 0 && __ovl_ricochet_start / 8 < 65536, "overlay ricochet: start")
ASSERT(__ovl_ricochet_end - __ovl_ricochet_start + 7 < 65536, "overlay ricochet: size")
ASSERT(frost_ricochet_sample >= __ovl_ricochet_start && frost_ricochet_sample < __ovl_ricochet_end && frost_ricochet_sample + 1 - __ovl_ricochet_start < 65536, "overlay ricochet: entry")
ASSERT(__ovl_filtramp_start % 8 == 0 && __ovl_filtramp_start / 8 < 65536, "overlay filtramp: start")
ASSERT(__ovl_filtramp_end - __ovl_filtramp_start + 7 < 65536, "overlay filtramp: size")
ASSERT(frost_filtramp_sample >= __ovl_filtramp_start && frost_filtramp_sample < __ovl_filtramp_end && frost_filtramp_sample + 1 - __ovl_filtramp_start < 65536, "overlay filtramp: entry")
ASSERT(__ovl_havoc_start % 8 == 0 && __ovl_havoc_start / 8 < 65536, "overlay havoc: start")
ASSERT(__ovl_havoc_end - __ovl_havoc_start + 7 < 65536, "overlay havoc: size")
ASSERT(frost_havoc_sample >= __ovl_havoc_start && frost_havoc_sample < __ovl_havoc_end && frost_havoc_sample + 1 - __ovl_havoc_start < 65536, "overlay havoc: entry")
ASSERT(__ovl_bassdrv_start % 8 == 0 && __ovl_bassdrv_start / 8 < 65536, "overlay bassdrv: start")
ASSERT(__ovl_bassdrv_end - __ovl_bassdrv_start + 7 < 65536, "overlay bassdrv: size")
ASSERT(frost_bassdrv_sample >= __ovl_bassdrv_start && frost_bassdrv_sample < __ovl_bassdrv_end && frost_bassdrv_sample + 1 - __ovl_bassdrv_start < 65536, "overlay bassdrv: entry")
ASSERT(__ovl_freqout_start % 8 == 0 && __ovl_freqout_start / 8 < 65536, "overlay freqout: start")
ASSERT(__ovl_freqout_end - __ovl_freqout_start + 7 < 65536, "overlay freqout: size")
ASSERT(frost_freqout_sample >= __ovl_freqout_start && frost_freqout_sample < __ovl_freqout_end && frost_freqout_sample + 1 - __ovl_freqout_start < 65536, "overlay freqout: entry")
ASSERT(__ovl_point_start % 8 == 0 && __ovl_point_start / 8 < 65536, "overlay point: start")
ASSERT(__ovl_point_end - __ovl_point_start + 7 < 65536, "overlay point: size")
ASSERT(frost_point_sample >= __ovl_point_start && frost_point_sample < __ovl_point_end && frost_point_sample + 1 - __ovl_point_start < 65536, "overlay point: entry")
ASSERT(__ovl_gatelope_start % 8 == 0 && __ovl_gatelope_start / 8 < 65536, "overlay gatelope: start")
ASSERT(__ovl_gatelope_end - __ovl_gatelope_start + 7 < 65536, "overlay gatelope: size")
ASSERT(frost_gatelope_sample >= __ovl_gatelope_start && frost_gatelope_sample < __ovl_gatelope_end && frost_gatelope_sample + 1 - __ovl_gatelope_start < 65536, "overlay gatelope: entry")
ASSERT(__ovl_powersag_start % 8 == 0 && __ovl_powersag_start / 8 < 65536, "overlay powersag: start")
ASSERT(__ovl_powersag_end - __ovl_powersag_start + 7 < 65536, "overlay powersag: size")
ASSERT(frost_powersag_sample >= __ovl_powersag_start && frost_powersag_sample < __ovl_powersag_end && frost_powersag_sample + 1 - __ovl_powersag_start < 65536, "overlay powersag: entry")
ASSERT(__ovl_nasty_start % 8 == 0 && __ovl_nasty_start / 8 < 65536, "overlay nasty: start")
ASSERT(__ovl_nasty_end - __ovl_nasty_start + 7 < 65536, "overlay nasty: size")
ASSERT(frost_nasty_sample >= __ovl_nasty_start && frost_nasty_sample < __ovl_nasty_end && frost_nasty_sample + 1 - __ovl_nasty_start < 65536, "overlay nasty: entry")
ASSERT(__ovl_ensemble_start % 8 == 0 && __ovl_ensemble_start / 8 < 65536, "overlay ensemble: start")
ASSERT(__ovl_ensemble_end - __ovl_ensemble_start + 7 < 65536, "overlay ensemble: size")
ASSERT(frost_ensemble_sample >= __ovl_ensemble_start && frost_ensemble_sample < __ovl_ensemble_end && frost_ensemble_sample + 1 - __ovl_ensemble_start < 65536, "overlay ensemble: entry")
ASSERT(__ovl_flutter_start % 8 == 0 && __ovl_flutter_start / 8 < 65536, "overlay flutter: start")
ASSERT(__ovl_flutter_end - __ovl_flutter_start + 7 < 65536, "overlay flutter: size")
ASSERT(frost_flutter_sample >= __ovl_flutter_start && frost_flutter_sample < __ovl_flutter_end && frost_flutter_sample + 1 - __ovl_flutter_start < 65536, "overlay flutter: entry")
ASSERT(__ovl_formant_start % 8 == 0 && __ovl_formant_start / 8 < 65536, "overlay formant: start")
ASSERT(__ovl_formant_end - __ovl_formant_start + 7 < 65536, "overlay formant: size")
ASSERT(frost_formant_sample >= __ovl_formant_start && frost_formant_sample < __ovl_formant_end && frost_formant_sample + 1 - __ovl_formant_start < 65536, "overlay formant: entry")
ASSERT(__ovl_antdly_start % 8 == 0 && __ovl_antdly_start / 8 < 65536, "overlay antdly: start")
ASSERT(__ovl_antdly_end - __ovl_antdly_start + 7 < 65536, "overlay antdly: size")
ASSERT(frost_antdly_sample >= __ovl_antdly_start && frost_antdly_sample < __ovl_antdly_end && frost_antdly_sample + 1 - __ovl_antdly_start < 65536, "overlay antdly: entry")
ASSERT(__ovl_bassamp_start % 8 == 0 && __ovl_bassamp_start / 8 < 65536, "overlay bassamp: start")
ASSERT(__ovl_bassamp_end - __ovl_bassamp_start + 7 < 65536, "overlay bassamp: size")
ASSERT(frost_bassamp_sample >= __ovl_bassamp_start && frost_bassamp_sample < __ovl_bassamp_end && frost_bassamp_sample + 1 - __ovl_bassamp_start < 65536, "overlay bassamp: entry")
ASSERT(__ovl_suboct_start % 8 == 0 && __ovl_suboct_start / 8 < 65536, "overlay suboct: start")
ASSERT(__ovl_suboct_end - __ovl_suboct_start + 7 < 65536, "overlay suboct: size")
ASSERT(frost_suboct_sample >= __ovl_suboct_start && frost_suboct_sample < __ovl_suboct_end && frost_suboct_sample + 1 - __ovl_suboct_start < 65536, "overlay suboct: entry")
ASSERT(__ovl_basswah_start % 8 == 0 && __ovl_basswah_start / 8 < 65536, "overlay basswah: start")
ASSERT(__ovl_basswah_end - __ovl_basswah_start + 7 < 65536, "overlay basswah: size")
ASSERT(frost_basswah_sample >= __ovl_basswah_start && frost_basswah_sample < __ovl_basswah_end && frost_basswah_sample + 1 - __ovl_basswah_start < 65536, "overlay basswah: entry")
ASSERT(__ovl_exciter_start % 8 == 0 && __ovl_exciter_start / 8 < 65536, "overlay exciter: start")
ASSERT(__ovl_exciter_end - __ovl_exciter_start + 7 < 65536, "overlay exciter: size")
ASSERT(frost_exciter_sample >= __ovl_exciter_start && frost_exciter_sample < __ovl_exciter_end && frost_exciter_sample + 1 - __ovl_exciter_start < 65536, "overlay exciter: entry")
ASSERT(__ovl_ampleads_start % 8 == 0 && __ovl_ampleads_start / 8 < 65536, "overlay ampleads: start")
ASSERT(__ovl_ampleads_end - __ovl_ampleads_start + 7 < 65536, "overlay ampleads: size")
ASSERT(frost_amplead_sample >= __ovl_ampleads_start && frost_amplead_sample < __ovl_ampleads_end && frost_amplead_sample + 1 - __ovl_ampleads_start < 65536, "overlay ampleads: entry")
ASSERT(__ovl_steps_start % 8 == 0 && __ovl_steps_start / 8 < 65536, "overlay steps: start")
ASSERT(__ovl_steps_end - __ovl_steps_start + 7 < 65536, "overlay steps: size")
ASSERT(frost_steps_sample >= __ovl_steps_start && frost_steps_sample < __ovl_steps_end && frost_steps_sample + 1 - __ovl_steps_start < 65536, "overlay steps: entry")
ASSERT(__ovl_synth_start % 8 == 0 && __ovl_synth_start / 8 < 65536, "overlay synth: start")
ASSERT(__ovl_synth_end - __ovl_synth_start + 7 < 65536, "overlay synth: size")
ASSERT(frost_synth_sample >= __ovl_synth_start && frost_synth_sample < __ovl_synth_end && frost_synth_sample + 1 - __ovl_synth_start < 65536, "overlay synth: entry")
ASSERT(__ovl_whammy_start % 8 == 0 && __ovl_whammy_start / 8 < 65536, "overlay whammy: start")
ASSERT(__ovl_whammy_end - __ovl_whammy_start + 7 < 65536, "overlay whammy: size")
ASSERT(frost_whammy_sample >= __ovl_whammy_start && frost_whammy_sample < __ovl_whammy_end && frost_whammy_sample + 1 - __ovl_whammy_start < 65536, "overlay whammy: entry")
ASSERT(__ovl_grain_start % 8 == 0 && __ovl_grain_start / 8 < 65536, "overlay grain: start")
ASSERT(__ovl_grain_end - __ovl_grain_start + 7 < 65536, "overlay grain: size")
ASSERT(frost_grain_sample >= __ovl_grain_start && frost_grain_sample < __ovl_grain_end && frost_grain_sample + 1 - __ovl_grain_start < 65536, "overlay grain: entry")
ASSERT(__ovl_pad_start % 8 == 0 && __ovl_pad_start / 8 < 65536, "overlay pad: start")
ASSERT(__ovl_pad_end - __ovl_pad_start + 7 < 65536, "overlay pad: size")
ASSERT(frost_pad_sample >= __ovl_pad_start && frost_pad_sample < __ovl_pad_end && frost_pad_sample + 1 - __ovl_pad_start < 65536, "overlay pad: entry")
ASSERT(__ovl_harmny_start % 8 == 0 && __ovl_harmny_start / 8 < 65536, "overlay harmny: start")
ASSERT(__ovl_harmny_end - __ovl_harmny_start + 7 < 65536, "overlay harmny: size")
ASSERT(frost_harmny_sample >= __ovl_harmny_start && frost_harmny_sample < __ovl_harmny_end && frost_harmny_sample + 1 - __ovl_harmny_start < 65536, "overlay harmny: entry")
ASSERT(__ovl_basseq_start % 8 == 0 && __ovl_basseq_start / 8 < 65536, "overlay basseq: start")
ASSERT(__ovl_basseq_end - __ovl_basseq_start + 7 < 65536, "overlay basseq: size")
ASSERT(frost_basseq_sample >= __ovl_basseq_start && frost_basseq_sample < __ovl_basseq_end && frost_basseq_sample + 1 - __ovl_basseq_start < 65536, "overlay basseq: entry")
ASSERT(__ovl_bpmod_start % 8 == 0 && __ovl_bpmod_start / 8 < 65536, "overlay bpmod: start")
ASSERT(__ovl_bpmod_end - __ovl_bpmod_start + 7 < 65536, "overlay bpmod: size")
ASSERT(bp_mod_sample >= __ovl_bpmod_start && bp_mod_sample < __ovl_bpmod_end && bp_mod_sample + 1 - __ovl_bpmod_start < 65536, "overlay bpmod: entry")
ASSERT(__ovl_bptrem_start % 8 == 0 && __ovl_bptrem_start / 8 < 65536, "overlay bptrem: start")
ASSERT(__ovl_bptrem_end - __ovl_bptrem_start + 7 < 65536, "overlay bptrem: size")
ASSERT(bp_trem_sample >= __ovl_bptrem_start && bp_trem_sample < __ovl_bptrem_end && bp_trem_sample + 1 - __ovl_bptrem_start < 65536, "overlay bptrem: entry")
ASSERT(__ovl_bpecho_start % 8 == 0 && __ovl_bpecho_start / 8 < 65536, "overlay bpecho: start")
ASSERT(__ovl_bpecho_end - __ovl_bpecho_start + 7 < 65536, "overlay bpecho: size")
ASSERT(bp_echo_sample >= __ovl_bpecho_start && bp_echo_sample < __ovl_bpecho_end && bp_echo_sample + 1 - __ovl_bpecho_start < 65536, "overlay bpecho: entry")
ASSERT(__ovl_mz_start % 8 == 0 && __ovl_mz_start / 8 < 65536, "overlay mz: start")
ASSERT(__ovl_mz_end - __ovl_mz_start + 7 < 65536, "overlay mz: size")
ASSERT(frost_mz_sample >= __ovl_mz_start && frost_mz_sample < __ovl_mz_end && frost_mz_sample + 1 - __ovl_mz_start < 65536, "overlay mz: entry")
ASSERT(__ovl_dm2_ring_start % 8 == 0 && __ovl_dm2_ring_start / 8 < 65536, "overlay dm2_ring: start")
ASSERT(__ovl_dm2_ring_end - __ovl_dm2_ring_start + 7 < 65536, "overlay dm2_ring: size")
ASSERT(frost_dm2_ring_sample >= __ovl_dm2_ring_start && frost_dm2_ring_sample < __ovl_dm2_ring_end && frost_dm2_ring_sample + 1 - __ovl_dm2_ring_start < 65536, "overlay dm2_ring: entry")
ASSERT(__ovl_tape_ring_start % 8 == 0 && __ovl_tape_ring_start / 8 < 65536, "overlay tape_ring: start")
ASSERT(__ovl_tape_ring_end - __ovl_tape_ring_start + 7 < 65536, "overlay tape_ring: size")
ASSERT(frost_tape_ring_sample >= __ovl_tape_ring_start && frost_tape_ring_sample < __ovl_tape_ring_end && frost_tape_ring_sample + 1 - __ovl_tape_ring_start < 65536, "overlay tape_ring: entry")
ASSERT(__ovl_pingpong_ring_start % 8 == 0 && __ovl_pingpong_ring_start / 8 < 65536, "overlay pingpong_ring: start")
ASSERT(__ovl_pingpong_ring_end - __ovl_pingpong_ring_start + 7 < 65536, "overlay pingpong_ring: size")
ASSERT(frost_pingpong_ring_sample >= __ovl_pingpong_ring_start && frost_pingpong_ring_sample < __ovl_pingpong_ring_end && frost_pingpong_ring_sample + 1 - __ovl_pingpong_ring_start < 65536, "overlay pingpong_ring: entry")
ASSERT(__ovl_clearcoat_ring_start % 8 == 0 && __ovl_clearcoat_ring_start / 8 < 65536, "overlay clearcoat_ring: start")
ASSERT(__ovl_clearcoat_ring_end - __ovl_clearcoat_ring_start + 7 < 65536, "overlay clearcoat_ring: size")
ASSERT(frost_clearcoat_ring_sample >= __ovl_clearcoat_ring_start && frost_clearcoat_ring_sample < __ovl_clearcoat_ring_end && frost_clearcoat_ring_sample + 1 - __ovl_clearcoat_ring_start < 65536, "overlay clearcoat_ring: entry")
ASSERT(__ovl_verbity2_ring_start % 8 == 0 && __ovl_verbity2_ring_start / 8 < 65536, "overlay verbity2_ring: start")
ASSERT(__ovl_verbity2_ring_end - __ovl_verbity2_ring_start + 7 < 65536, "overlay verbity2_ring: size")
ASSERT(frost_verbity2_ring_sample >= __ovl_verbity2_ring_start && frost_verbity2_ring_sample < __ovl_verbity2_ring_end && frost_verbity2_ring_sample + 1 - __ovl_verbity2_ring_start < 65536, "overlay verbity2_ring: entry")
ASSERT(__ovl_duckverb_ring_start % 8 == 0 && __ovl_duckverb_ring_start / 8 < 65536, "overlay duckverb_ring: start")
ASSERT(__ovl_duckverb_ring_end - __ovl_duckverb_ring_start + 7 < 65536, "overlay duckverb_ring: size")
ASSERT(frost_duckverb_ring_sample >= __ovl_duckverb_ring_start && frost_duckverb_ring_sample < __ovl_duckverb_ring_end && frost_duckverb_ring_sample + 1 - __ovl_duckverb_ring_start < 65536, "overlay duckverb_ring: entry")
ASSERT(__ovl_shimmer_ring_start % 8 == 0 && __ovl_shimmer_ring_start / 8 < 65536, "overlay shimmer_ring: start")
ASSERT(__ovl_shimmer_ring_end - __ovl_shimmer_ring_start + 7 < 65536, "overlay shimmer_ring: size")
ASSERT(frost_shimmer_ring_sample >= __ovl_shimmer_ring_start && frost_shimmer_ring_sample < __ovl_shimmer_ring_end && frost_shimmer_ring_sample + 1 - __ovl_shimmer_ring_start < 65536, "overlay shimmer_ring: entry")
ASSERT(__ovl_reverse_ring_start % 8 == 0 && __ovl_reverse_ring_start / 8 < 65536, "overlay reverse_ring: start")
ASSERT(__ovl_reverse_ring_end - __ovl_reverse_ring_start + 7 < 65536, "overlay reverse_ring: size")
ASSERT(frost_reverse_ring_sample >= __ovl_reverse_ring_start && frost_reverse_ring_sample < __ovl_reverse_ring_end && frost_reverse_ring_sample + 1 - __ovl_reverse_ring_start < 65536, "overlay reverse_ring: entry")
ASSERT(__frost_ram_last_start == 0x1001CC80, "frost_ovl_pool2 moved: FrostOvlPlanCache (1252 bytes) has no room left")

ASSERT(__ovl_labarp_start % 8 == 0 && __ovl_labarp_start / 8 < 65536, "overlay labarp: start")
ASSERT(__ovl_labarp_end - __ovl_labarp_start + 7 < 65536, "overlay labarp: size")
ASSERT(frost_lab_arp_sample >= __ovl_labarp_start && frost_lab_arp_sample < __ovl_labarp_end && frost_lab_arp_sample + 1 - __ovl_labarp_start < 65536, "overlay labarp: entry")
ASSERT(frost_lab_arp_block >= __ovl_labarp_start && frost_lab_arp_block < __ovl_labarp_end, "overlay labarp: block")

ASSERT(__ovl_labfart_start % 8 == 0 && __ovl_labfart_start / 8 < 65536, "overlay labfart: start")
ASSERT(__ovl_labfart_end - __ovl_labfart_start + 7 < 65536, "overlay labfart: size")
ASSERT(frost_lab_fart_sample >= __ovl_labfart_start && frost_lab_fart_sample < __ovl_labfart_end && frost_lab_fart_sample + 1 - __ovl_labfart_start < 65536, "overlay labfart: entry")
ASSERT(frost_lab_fart_block >= __ovl_labfart_start && frost_lab_fart_block < __ovl_labfart_end, "overlay labfart: block")

ASSERT(__ovl_labsample_start % 8 == 0 && __ovl_labsample_start / 8 < 65536, "overlay labsample: start")
ASSERT(__ovl_labsample_end - __ovl_labsample_start + 7 < 65536, "overlay labsample: size")
ASSERT(frost_lab_sampler_sample >= __ovl_labsample_start && frost_lab_sampler_sample < __ovl_labsample_end && frost_lab_sampler_sample + 1 - __ovl_labsample_start < 65536, "overlay labsample: entry")
ASSERT(frost_lab_sampler_block >= __ovl_labsample_start && frost_lab_sampler_block < __ovl_labsample_end, "overlay labsample: block")

ASSERT(__lab_bank_end - __lab_bank_start == 39820, "FX134 sample bank size")
