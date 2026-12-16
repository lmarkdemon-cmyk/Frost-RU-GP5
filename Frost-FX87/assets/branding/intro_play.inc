    draw_intro(0);
    gp5_stage=6;
    gp5_reg_bits_set(GP5_GPIO_A_OUT, GP5_PIN(15));
    backlight(100);
    gp5_stage=7;
    __nds32__mtsr(0, NDS32_SR_INT_MASK2);        /* nothing enabled but what we enable below, whatever the loader left */
    gp5_tick_setup();                            /* timer 1, 1 ms (hal/tick.c) */
    GIE_ENABLE();
    NVIC_EnableIRQ(0);                           /* the timer-1 interrupt line */
    /* Preserve GIF timestamps. Limit waiting even if the clock stalls. */
    {
        uint32_t start=gp5_ms();
        for(unsigned frame=1;frame<=78;frame++){
            unsigned guard=0;
            while((uint32_t)(gp5_ms()-start)<40u*frame && guard++<45u)delay_ms(1);
            if(frame<78)draw_intro(frame);
        }
    }
