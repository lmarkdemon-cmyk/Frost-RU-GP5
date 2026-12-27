#ifndef GP5_ARP_CHIP_H
#define GP5_ARP_CHIP_H

/* Pulse + slightly sharp octave + a brief two-octave glint. The phases and
 * contour come from the host voice; no extra state or oscillator tables.
 * color runs from 0 (rounded pulse) to 1 (bright arcade lead). */
ARP_INLINE float arp_chip(float a,float b,float inc,float brightness,
                          float clock01,unsigned index,float color)
{
    /* A four-step sweep runs through note boundaries. Move both edges by
     * the same distance so pulse-width modulation leaves pitch centred. */
    float sweep=arp_wave(((float)(index&3u)+clock01)*0.25f);
    float width=0.420f+0.053f*sweep-0.044f*color-0.070f*brightness;
    float distance=a<0.25f?0.25f-a:a<0.75f?a-0.25f:1.25f-a;
    /* Smoothstep edges widen as pitch rises. Their full width stays
     * below the narrowest pulse. Subtract the duty to cancel DC. */
    float k=arp_clip(1.0f-9.0f*inc,1.0f);
    float u,pulse,root,octave,spark,hit,blend;
    k*=k;k*=k;k*=k;
    k=4.1f+k*(1.5f+31.0f*color*color);
    u=arp_clip(0.5f+k*(0.5f*width-distance),1.0f);
    pulse=2.0f*(u*u*(3.0f-2.0f*u)-width);
    blend=arp_clip(22.0f*inc-1.1f,1.0f);
    root=(0.614f-0.030f*color)*pulse;
    root+=blend*(0.745f*arp_wave(a)-root);

    /* Short, alternating accents over a slower beating partial. Roll the
     * high register back to two simple waves before the top octave folds. */
    octave=arp_wave(b);
    octave+=0.56f*color*(k-4.1f)*(1.0f/32.5f)*octave*(1.0f-octave*octave);
    hit=brightness*brightness*((index&1u)?0.68f:1.0f);
    spark=arp_wave(b<0.5f?b+b:b+b-1.0f)*arp_clip(2.3f-20.0f*inc,1.0f);
    return root+(0.15f+(0.08f+0.10f*color)*brightness)*octave
               +(0.035f+0.145f*color)*hit*spark;
}

#endif
