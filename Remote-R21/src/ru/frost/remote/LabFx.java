package ru.frost.remote;

/** FX134 codes 133–135. Parameter zero is a transient foot gesture. */
final class LabFx {
    static final int ARP=133,FART=134,SAMPLE=135;
    static boolean isLab(int id){return id>=ARP&&id<=SAMPLE;}
    static String name(int id){
        switch(id){
            case ARP:return "ARP HOLD · синтезатор и арпеджиатор";
            case FART:return "FART · синтезированный звук";
            case SAMPLE:return "SAMPLE · шесть сэмплов";
            default:throw new IllegalArgumentException("FX134");
        }
    }
    static String search(int id){
        switch(id){
            case ARP:return "арп арпеджио арпеджиатор синт 8 бит 8bit удержание";
            case FART:return "пердёж пук пердеть синтез";
            case SAMPLE:return "пердёж пук сэмпл семпл запись";
            default:return "";
        }
    }
    static boolean canPulse(int id,int[] values){
        return isLab(id)&&values[0]==0&&(id!=ARP||values[5]==1);
    }
    static String hint(int id,int[] values){
        if(id==ARP){
            if(values[5]==0)return "Сыграй одну ноту и держи CTL на GP‑5. На Chocolate первое нажатие запускает арпеджио, второе останавливает.";
            if(values[5]==1)return "Извлеки одну ноту. Нажатие запускает восемь шагов арпеджио поверх гитары.";
            return "Сыграй одну ноту. Нажми CTL для запуска арпеджио, нажми снова для остановки.";
        }
        if(id==FART)return "Нажми CTL для одного запуска. Выбери характер звука и настрой его длительность.";
        return values[1]==6?"Каждое нажатие CTL выбирает следующий из шести сэмплов.":"Нажми CTL, чтобы воспроизвести выбранный сэмпл.";
    }
    // SOFT, WET, BASS and several other words also describe unrelated
    // controls on older pedals. Only override their meaning on these blocks.
    static String title(int id,String raw,String fallback){
        if(id==ARP){
            if(raw.equals("SOFT"))return "Мягкий";
            if(raw.equals("DRY"))return "Гитара";
            if(raw.equals("CTL"))return "Режим CTL";
            if(raw.equals("8 BIT"))return "8 бит";
        }else if(id==FART){
            if(raw.equals("WET"))return "Влажный";
            if(raw.equals("VOICE"))return "Характер";
        }else if(id==SAMPLE){
            if(raw.equals("BASS"))return "Басовый";
            if(raw.equals("PITCH"))return "Высота";
        }
        return fallback;
    }
    static String dial(int id,String raw,int value,String fallback){
        if(id==SAMPLE&&raw.equals("PITCH")){
            int n=Math.abs(value);
            return (value>0?"+":"")+value+(n==1?" полутон":n>=2&&n<=4?" полутона":" полутонов");
        }
        if((id==ARP&&(raw.equals("SYNTH")||raw.equals("DRY")||raw.equals("SPARKLE")))
            ||(isLab(id)&&raw.equals("LEVEL")))return value+" %";
        return fallback;
    }
}
