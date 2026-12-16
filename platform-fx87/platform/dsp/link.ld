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
  .text : { KEEP(*(.vectors)) *(.text*) KEEP(*(.frost_legacy_reverb)) *(.frost_quick_cold) *(.rodata*) . = ALIGN(4); } > FLASH
  .data : { __data_start = .; *(.data*) . = ALIGN(4); __data_end = .; } > VARS AT > FLASH
  __data_load = LOADADDR(.data);
  .bss (NOLOAD) : { __bss_start = .; *(.bss*) *(COMMON) . = ALIGN(4); __bss_end = .; } > VARS
  .lcode : { __lcode_start = .; *(.lcode*) . = ALIGN(4); __lcode_end = .; } > LARGE AT > XFLASH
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
  .ovl_ge7 : ALIGN(8) { __ovl_ge7_start = .; KEEP(*(.ovl.ge7)) . = ALIGN(4); __ovl_ge7_end = .; KEEP(*(.ovl_gap.ge7)) } > XFLASH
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
  .ovl_highpass : ALIGN(8) { __ovl_highpass_start = .; KEEP(*(.ovl.highpass)) . = ALIGN(4); __ovl_highpass_end = .; KEEP(*(.ovl_gap.highpass)) } > XFLASH
  .ovl_lowpass : ALIGN(8) { __ovl_lowpass_start = .; KEEP(*(.ovl.lowpass)) . = ALIGN(4); __ovl_lowpass_end = .; KEEP(*(.ovl_gap.lowpass)) } > XFLASH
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
  .ovl_boost : ALIGN(8) { __ovl_boost_start = .; KEEP(*(.ovl.boost)) . = ALIGN(4); __ovl_boost_end = .; KEEP(*(.ovl_gap.boost)) } > XFLASH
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
  .ovl_bpmod : ALIGN(8) { __ovl_bpmod_start = .; KEEP(*(.ovl.bpmod)) . = ALIGN(4); __ovl_bpmod_end = .; KEEP(*(.ovl_gap.bpmod)) } > XFLASH
  .ovl_bptrem : ALIGN(8) { __ovl_bptrem_start = .; KEEP(*(.ovl.bptrem)) . = ALIGN(4); __ovl_bptrem_end = .; KEEP(*(.ovl_gap.bptrem)) } > XFLASH
  .ovl_bpecho : ALIGN(8) { __ovl_bpecho_start = .; KEEP(*(.ovl.bpecho)) . = ALIGN(4); __ovl_bpecho_end = .; KEEP(*(.ovl_gap.bpecho)) } > XFLASH
  .frost_global_eq : ALIGN(4) { *(.frost_global_eq) *(.frost_xcode) *(.frost_xdata) *(.frost_legacy_reverb_code) *(.frost_xcode_tail) *(.frost_xcode_tail.*) } > XFLASH
  .large (NOLOAD) : { __large_start = .; *(.large*) *(.frost_ram_tail) *(.frost_ram_tail.*) . = ALIGN(4); __large_end = .; } > LARGE
  /DISCARD/ : { *(.ARM.exidx*) *(.comment) *(.ARM.attributes) }
}
