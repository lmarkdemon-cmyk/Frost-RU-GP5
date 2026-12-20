package ru.frost.remote;

/** One bar per pattern. BPM always counts quarter notes. */
final class DrumStyles {
    final String name, genre;
    final int bpm, swing, meter;
    final int[] normal = new int[8], accent = new int[8];

    private static final int FOUR_FOUR = 0, THREE_FOUR = 1, SIX_EIGHT = 2,
            TWELVE_EIGHT = 3, SEVEN_EIGHT = 4;
    private static final int KICK = 0, SNARE = 1, HAT = 2, OPEN = 3,
            LOW_TOM = 4, HIGH_TOM = 5, CRASH = 6, RIDE = 7;

    private DrumStyles(String genre, String name, int bpm, int swing, int meter) {
        this.genre = genre;
        this.meter = meter;
        this.name = name;
        this.bpm = bpm;
        this.swing = swing;
    }

    // Each character covers one sixteenth. Spaces separate beats or beat groups.
    // X is accented, x is soft. Read left to right, starting at bit 0.
    private DrumStyles line(int track, String steps) {
        int n = 0;
        for (int i = 0; i < steps.length(); i++) {
            char c = steps.charAt(i);
            if (c == ' ') continue;
            if (c == 'x' || c == 'X') normal[track] |= 1 << n;
            else if (c != '.') throw new IllegalArgumentException(name + " / " + steps);
            if (c == 'X') accent[track] |= 1 << n;
            n++;
        }
        if (n != DrumBeat.LENGTH[meter]) throw new IllegalArgumentException(name + " / " + steps);
        return this;
    }

    static final DrumStyles[] ALL = {
        // Preserve indices 0..15 for existing arrangements.
        new DrumStyles("Рок", "Рок", 100, 50, FOUR_FOUR)
            .line(KICK,  "X... .... X.x. ....")
            .line(SNARE, ".... X... .... X...")
            .line(HAT,   "X.x. X.x. X.x. X.x."),

        new DrumStyles("Поп", "Поп", 112, 50, FOUR_FOUR)
            .line(KICK,  "X... ..x. X... ...x")
            .line(SNARE, ".... X... .... X...")
            .line(HAT,   "x.X. x.xx x.X. x...")
            .line(OPEN,  ".... .... .... ..x."),

        new DrumStyles("Блюз", "Блюз-шаффл", 92, 66, FOUR_FOUR)
            .line(KICK,  "X... x... X... x...")
            .line(SNARE, ".... X... .... X...")
            .line(RIDE,  "X.x. X.x. X.x. X.x."),

        new DrumStyles("Фанк и соул", "Фанк", 104, 50, FOUR_FOUR)
            .line(KICK,  "X..x ..X. .xX. ...x")
            .line(SNARE, ".... X..x .... X...")
            .line(HAT,   "Xxxx .xXx Xxx. .xXx")
            .line(OPEN,  ".... .... ...x ...."),

        new DrumStyles("Электроника", "Диско", 122, 50, FOUR_FOUR)
            .line(KICK,  "X... X... X... X...")
            .line(SNARE, ".... X... .... X...")
            .line(HAT,   "x... x... x... x...")
            .line(OPEN,  "..X. ..X. ..X. ..X."),

        // One drop. Leave beat one free for the bass and guitar.
        new DrumStyles("Регги и ска", "Регги", 78, 56, FOUR_FOUR)
            .line(KICK,  ".... .... X... ....")
            .line(SNARE, ".... .... X... ....")
            .line(HAT,   "x.X. x.X. x.X. x...")
            .line(OPEN,  ".... .... .... ..x."),

        new DrumStyles("Регги и ска", "Ска", 152, 50, FOUR_FOUR)
            .line(KICK,  "X... .... X... ....")
            .line(SNARE, ".... X... .... X...")
            .line(HAT,   "..X. ..X. ..X. ..X."),

        new DrumStyles("Панк", "Панк", 184, 50, FOUR_FOUR)
            .line(KICK,  "X.x. ..x. X... ..x.")
            .line(SNARE, ".... X... .... X...")
            .line(HAT,   "X.x. X.x. X.x. X...")
            .line(OPEN,  ".... .... .... ..X."),

        new DrumStyles("Металл", "Металл", 146, 50, FOUR_FOUR)
            .line(KICK,  "Xxxx ..xx XxXx ..xx")
            .line(SNARE, ".... X... .... X...")
            .line(RIDE,  "X... x... X... x..."),

        new DrumStyles("Поп", "Баллада", 68, 50, FOUR_FOUR)
            .line(KICK,  "X... ..x. X... ....")
            .line(SNARE, ".... x... .... x...")
            .line(RIDE,  "X.x. x.x. X.x. x.x."),

        new DrumStyles("Джаз", "Свинг", 144, 66, FOUR_FOUR)
            .line(KICK,  "x... .... x... ....")
            .line(SNARE, ".... ..x. .... ....")
            .line(HAT,   ".... x... .... x...")
            .line(RIDE,  "x... X.x. x... X.x."),

        // Train beat. Alternate hands on the snare and accent the upbeats.
        new DrumStyles("Кантри", "Кантри", 120, 50, FOUR_FOUR)
            .line(KICK,  "X... x... X... x...")
            .line(SNARE, "xxXx xxXx xxXx xxXx"),

        new DrumStyles("Латина", "Боса-нова", 84, 50, FOUR_FOUR)
            .line(KICK,  "X..x X..x X..x X..x")
            .line(SNARE, "x..x ..X. ..x. .X..")
            .line(HAT,   "x.X. x.X. x.X. x.X."),

        new DrumStyles("Хип-хоп", "Хип-хоп", 88, 54, FOUR_FOUR)
            .line(KICK,  "X... .x.. ..X. ...x")
            .line(SNARE, ".... .... X... ....")
            .line(HAT,   "X.x. x.xx X.x. xxxx"),

        new DrumStyles("Рок", "Томы", 110, 50, FOUR_FOUR)
            .line(KICK,     "X... ..x. X... ..x.")
            .line(SNARE,    ".... X... .... X...")
            .line(LOW_TOM,  "X.x. ..x. X.x. ...x")
            .line(HIGH_TOM, ".... ...x .... ..X.")
            .line(CRASH,    "X... .... .... ...."),

        new DrumStyles("Практика", "Клик", 100, 50, FOUR_FOUR)
            .line(HAT, "X... x... x... x..."),

        // 4/4 • Rock and guitar riffs
        new DrumStyles("Рок", "Рок на четвертях", 108, 50, FOUR_FOUR)
            .line(KICK,  "X.x. .... X... ....")
            .line(SNARE, ".... X... .... X...")
            .line(HAT,   "X... x... X... x..."),

        new DrumStyles("Рок", "Рок на восьмых", 126, 50, FOUR_FOUR)
            .line(KICK,  "X... ..x. X... ..x.")
            .line(SNARE, ".... X... .... X...")
            .line(HAT,   "X.x. X.x. X.x. X.x."),

        new DrumStyles("Рок", "Гаражный рок", 134, 50, FOUR_FOUR)
            .line(KICK,  "X... .... X.x. ..x.")
            .line(SNARE, ".... X..x .... X...")
            .line(HAT,   "X.x. x... X.x. x...")
            .line(OPEN,  ".... ..X. .... ..X."),

        new DrumStyles("Рок", "Хард-рок", 116, 50, FOUR_FOUR)
            .line(KICK,  "X.xx .... X.x. ...x")
            .line(SNARE, ".... X... .... X...")
            .line(RIDE,  "X.x. x.x. X.x. x.x."),

        new DrumStyles("Рок", "Стадионный рок", 82, 50, FOUR_FOUR)
            .line(KICK,    "X.x. .... .... ..x.")
            .line(SNARE,   ".... .... X... ....")
            .line(LOW_TOM, "X.x. .... .... ..x.")
            .line(CRASH,   ".... .... X... ...."),

        new DrumStyles("Рок", "Инди-рок", 124, 50, FOUR_FOUR)
            .line(KICK,  "X... X... ..x. X...")
            .line(SNARE, ".... X... .... X...")
            .line(HAT,   "x.X. x.X. x.X. x...")
            .line(OPEN,  ".... .... .... ..X."),

        new DrumStyles("Рок", "Сёрф-рок", 158, 50, FOUR_FOUR)
            .line(KICK,    "X... ..x. X... ....")
            .line(SNARE,   ".... X... .... XxxX")
            .line(LOW_TOM, ".... .... ...x ....")
            .line(RIDE,    "X.x. x.x. X.x. ...."),

        new DrumStyles("Рок", "Прог-рок 3+3+2", 103, 50, FOUR_FOUR)
            .line(KICK,     "X... ..X. .... X...")
            .line(SNARE,    ".... X... .... X...")
            .line(LOW_TOM,  ".... .... ..x. ....")
            .line(HIGH_TOM, ".... .... x... ....")
            .line(RIDE,     "X.x. x.X. x.x. X.x."),

        // 4/4 • Punk and metal
        new DrumStyles("Панк", "Поп-панк", 168, 50, FOUR_FOUR)
            .line(KICK,  "X... ..xx X.x. ....")
            .line(SNARE, ".... X... .... X...")
            .line(HAT,   "X.x. X.x. X.x. X.x."),

        new DrumStyles("Панк", "Скейт-панк", 194, 50, FOUR_FOUR)
            .line(KICK,  "X..x ..x. X..x ..x.")
            .line(SNARE, ".... X... .... X...")
            .line(RIDE,  "X... X... X... X..."),

        new DrumStyles("Панк", "Ди-бит", 172, 50, FOUR_FOUR)
            .line(KICK,  "X... ..x. X... ..x.")
            .line(SNARE, ".... X... ..X. ....")
            .line(HAT,   "X.x. X.x. X.x. X.x."),

        new DrumStyles("Панк", "Панк на томах", 162, 50, FOUR_FOUR)
            .line(KICK,     "X... .... X... ..x.")
            .line(SNARE,    ".... X... .... X...")
            .line(LOW_TOM,  "X.x. ..x. X.x. ..x.")
            .line(HIGH_TOM, ".... .... ..x. ....")
            .line(CRASH,    "X... .... .... ...."),

        new DrumStyles("Металл", "Галоп", 140, 50, FOUR_FOUR)
            .line(KICK,  "X.xx X.xx X.xx X.xx")
            .line(SNARE, ".... X... .... X...")
            .line(RIDE,  "X... x... X... x..."),

        new DrumStyles("Металл", "Обратный галоп", 135, 50, FOUR_FOUR)
            .line(KICK,  "Xxx. Xxx. Xxx. Xxx.")
            .line(SNARE, ".... X... .... X...")
            .line(RIDE,  "X.x. X.x. X.x. X.x."),

        new DrumStyles("Металл", "Трэш", 184, 50, FOUR_FOUR)
            .line(KICK,  "X... X... X... X.xx")
            .line(SNARE, "..X. ..X. ..X. ..X.")
            .line(RIDE,  "X.x. X.x. X.x. X.x."),

        new DrumStyles("Металл", "Брейкдаун", 90, 50, FOUR_FOUR)
            .line(KICK,    "X..x ..X. ...x X.X.")
            .line(SNARE,   ".... .... X... ....")
            .line(HAT,     ".... .... .... ..x.")
            .line(OPEN,    ".... .... X... ....")
            .line(LOW_TOM, "...x ..X. ...x X...")
            .line(CRASH,   "X... .... .... ...."),

        // 4/4 • Blues, country and swing
        new DrumStyles("Блюз", "Техасский шаффл", 112, 66, FOUR_FOUR)
            .line(KICK,  "X... x... X... x...")
            .line(SNARE, "..x. X.x. ..x. X.x.")
            .line(HAT,   "X... x... X... x..."),

        new DrumStyles("Блюз", "Чикагский блюз", 88, 64, FOUR_FOUR)
            .line(KICK,  "X... ..x. X... ..x.")
            .line(SNARE, ".... X... .... X...")
            .line(RIDE,  "X.x. X.x. X.x. X.x."),

        new DrumStyles("Блюз", "Буги-вуги", 154, 65, FOUR_FOUR)
            .line(KICK,  "X... x... X... x...")
            .line(SNARE, ".... X... ..x. X...")
            .line(HAT,   "X.x. X.x. X.x. X.x."),

        new DrumStyles("Блюз", "Блюз на томах", 102, 66, FOUR_FOUR)
            .line(KICK,     "X... .... X... ....")
            .line(SNARE,    ".... X... .... X...")
            .line(LOW_TOM,  "X.x. ..x. X... ..x.")
            .line(HIGH_TOM, ".... .... ..X. ....")
            .line(RIDE,     "X... X... X... X..."),

        new DrumStyles("Кантри", "Кантри в два", 138, 56, FOUR_FOUR)
            .line(KICK,  "X... .... X... ....")
            .line(SNARE, ".... X... .... X..x")
            .line(HAT,   "X.x. x.x. X.x. x.x."),

        new DrumStyles("Кантри", "Рокабилли", 176, 63, FOUR_FOUR)
            .line(KICK,  "X... ..x. X... ....")
            .line(SNARE, ".... X... .... X.x.")
            .line(RIDE,  "X... X.x. X... X.x."),

        new DrumStyles("Джаз", "Малый свинг", 128, 66, FOUR_FOUR)
            .line(KICK,  "X... .... .... ..x.")
            .line(SNARE, "..x. .... x... ....")
            .line(HAT,   ".... x... .... x...")
            .line(RIDE,  "X... X.x. X... X.x."),

        new DrumStyles("Джаз", "Бибоп", 202, 61, FOUR_FOUR)
            .line(KICK,  ".... ..x. .... ....")
            .line(SNARE, "..x. .... ..x. ....")
            .line(HAT,   ".... x... .... x...")
            .line(RIDE,  "X... X.x. X... X.x."),

        // 4/4 • Funk and soul
        new DrumStyles("Фанк и соул", "Фанк на восьмых", 96, 50, FOUR_FOUR)
            .line(KICK,  "X..x ..x. X..x .x..")
            .line(SNARE, ".... X..x .... X...")
            .line(HAT,   "X.x. x.X. X.x. x.X."),

        new DrumStyles("Фанк и соул", "Фанк с открытием", 112, 50, FOUR_FOUR)
            .line(KICK,  "X... ..xx ..X. ....")
            .line(SNARE, "...x X... .x.. X..x")
            .line(HAT,   "Xx.. Xxxx Xx.. Xxxx")
            .line(OPEN,  "..X. .... ..X. ...."),

        new DrumStyles("Фанк и соул", "Линейный фанк", 98, 50, FOUR_FOUR)
            .line(KICK,  "X... ..x. X..x .x..")
            .line(SNARE, "...x X... ..x. X...")
            .line(HAT,   ".xx. .x.x .x.. ..x.")
            .line(OPEN,  ".... .... .... ...x"),

        new DrumStyles("Фанк и соул", "Новый Орлеан", 102, 58, FOUR_FOUR)
            .line(KICK,  "X..x ..X. .... X...")
            .line(SNARE, ".... X..x .x.. X.x.")
            .line(HAT,   "X.x. x.x. X.x. x.x."),

        new DrumStyles("Фанк и соул", "Мотаун", 116, 50, FOUR_FOUR)
            .line(KICK,  "X... ..x. X.x. ....")
            .line(SNARE, "X... X... X... X...")
            .line(HAT,   "x.x. x.X. x.x. x.X."),

        new DrumStyles("Фанк и соул", "Южный соул", 76, 55, FOUR_FOUR)
            .line(KICK,  "X... .... ..X. ...x")
            .line(SNARE, ".... X... ...x X...")
            .line(RIDE,  "X.x. x.x. X.x. x.x."),

        new DrumStyles("Фанк и соул", "Неосоул", 82, 59, FOUR_FOUR)
            .line(KICK,  "X..x .... .xX. ..x.")
            .line(SNARE, ".... X... ...x X...")
            .line(HAT,   "X.x. x.xx X.x. x...")
            .line(OPEN,  ".... .... .... ..x."),

        new DrumStyles("Джаз", "Фьюжн", 118, 50, FOUR_FOUR)
            .line(KICK,     "X..x ..x. .... X..x")
            .line(SNARE,    ".... X... .x.. ..X.")
            .line(LOW_TOM,  ".... .... ...x ....")
            .line(HIGH_TOM, ".... .... X... ....")
            .line(RIDE,     "X.x. x..X ..x. X.x."),

        // 4/4 • Pop and dance
        new DrumStyles("Поп", "Акустический поп", 90, 50, FOUR_FOUR)
            .line(KICK,  "X... .... X... ....")
            .line(SNARE, ".... x... .... x...")
            .line(HAT,   "x.x. x.x. x.x. x.x."),

        new DrumStyles("Поп", "Синти-поп", 120, 50, FOUR_FOUR)
            .line(KICK,  "X... X... X... X...")
            .line(SNARE, ".... X... .... X...")
            .line(HAT,   "XxXx xxXx XxXx xxXx"),

        new DrumStyles("Поп", "Поп-рок", 128, 50, FOUR_FOUR)
            .line(KICK,  "X.x. .... ..X. ..x.")
            .line(SNARE, ".... X... .... X...")
            .line(HAT,   "X.x. X.x. X.x. X...")
            .line(OPEN,  ".... .... .... ..X."),

        new DrumStyles("Поп", "Дрим-поп", 80, 50, FOUR_FOUR)
            .line(KICK,  "X... .... ...x ....")
            .line(SNARE, ".... .... X... ....")
            .line(RIDE,  "X... ..x. x... ..x."),

        new DrumStyles("Электроника", "Хаус", 125, 50, FOUR_FOUR)
            .line(KICK,  "X... X... X... X...")
            .line(SNARE, ".... X... .... X...")
            .line(HAT,   ".x.. .x.x .x.. .x.x")
            .line(OPEN,  "..X. ..X. ..X. ..X."),

        new DrumStyles("Электроника", "Техно", 134, 50, FOUR_FOUR)
            .line(KICK,     "X... X... X... X...")
            .line(HAT,      "xxXx xxxx xxXx xxxx")
            .line(LOW_TOM,  "...x .... ..X. ....")
            .line(HIGH_TOM, ".... ..x. .... ...x"),

        new DrumStyles("Электроника", "Брейкбит", 130, 50, FOUR_FOUR)
            .line(KICK,  "X... ..X. ..x. ....")
            .line(SNARE, ".... X..x .x.. X...")
            .line(HAT,   "X.x. x.x. X.x. x.xx"),

        new DrumStyles("Электроника", "Драм-н-бейс", 174, 50, FOUR_FOUR)
            .line(KICK,  "X... .... ..X. ....")
            .line(SNARE, ".... X..x .... X...")
            .line(HAT,   "X.x. x.x. X.x. x.x."),

        // 4/4 • Reggae and Latin
        new DrumStyles("Регги и ска", "Рутс-регги", 74, 58, FOUR_FOUR)
            .line(KICK,  ".... .... X... ....")
            .line(SNARE, ".... ..x. X... ....")
            .line(HAT,   "x.X. x.X. x.X. x.X."),

        new DrumStyles("Регги и ска", "Степперс", 82, 55, FOUR_FOUR)
            .line(KICK,  "X... x... X... x...")
            .line(SNARE, ".... .... X... ....")
            .line(HAT,   "..X. ..X. ..X. ..X."),

        new DrumStyles("Регги и ска", "Рокерс", 88, 54, FOUR_FOUR)
            .line(KICK,  "X... .... X... ..x.")
            .line(SNARE, ".... .... X... ....")
            .line(HAT,   "x.X. x.X. x.X. x.X."),

        new DrumStyles("Регги и ска", "Ска-панк", 172, 50, FOUR_FOUR)
            .line(KICK,  "X.x. .... X.x. ....")
            .line(SNARE, ".... X... .... X.x.")
            .line(HAT,   ".... x... .... x...")
            .line(OPEN,  "..X. ..X. ..X. ..X."),

        new DrumStyles("Латина", "Самба", 104, 50, FOUR_FOUR)
            .line(KICK,  "x..X x..X x..X x..X")
            .line(SNARE, "..X. X..x ..X. .x..")
            .line(HAT,   "Xxxx xxXx Xxxx xxXx"),

        new DrumStyles("Латина", "Тумбао", 96, 50, FOUR_FOUR)
            .line(KICK,  "...x ..X. ...x ..X.")
            .line(SNARE, "X..x ..X. ..x. X...")
            .line(RIDE,  "X.x. X.x. X.x. X.x."),

        new DrumStyles("Латина", "Ча-ча-ча", 124, 50, FOUR_FOUR)
            .line(KICK,  "X... .... X... ..x.")
            .line(SNARE, ".... X... .... X.x.")
            .line(RIDE,  "X... X... X... X.x."),

        new DrumStyles("Латина", "Реггетон", 94, 50, FOUR_FOUR)
            .line(KICK,  "X... X... X... X...")
            .line(SNARE, "...X ..X. ...X ..X.")
            .line(HAT,   "X.x. x.x. X.x. x.x."),

        // 4/4 • Hip-hop and timing exercises
        new DrumStyles("Хип-хоп", "Бум-бэп", 92, 55, FOUR_FOUR)
            .line(KICK,  "X.x. .... .xX. ....")
            .line(SNARE, ".... X... .... X...")
            .line(HAT,   "x.x. X.x. x.x. X.x."),

        new DrumStyles("Хип-хоп", "Лоу-фай", 74, 60, FOUR_FOUR)
            .line(KICK,  "X... ...x X... ..x.")
            .line(SNARE, ".... x... ...x X...")
            .line(HAT,   "X.x. x.x. x.X. x.xx"),

        new DrumStyles("Хип-хоп", "Трэп", 144, 50, FOUR_FOUR)
            .line(KICK,  "X... ...x .... .X..")
            .line(SNARE, ".... .... X... ....")
            .line(HAT,   "X.x. x.xx X.x. xxxx"),

        new DrumStyles("Хип-хоп", "Медленный бит", 68, 53, FOUR_FOUR)
            .line(KICK,  "X... ..x. ...x ..X.")
            .line(SNARE, ".... X... .... X...")
            .line(HAT,   "X.xx x.x. X.xx x.x."),

        new DrumStyles("Практика", "Только 2 и 4", 112, 50, FOUR_FOUR)
            .line(SNARE, ".... X... .... X..."),

        new DrumStyles("Практика", "Восьмые", 96, 50, FOUR_FOUR)
            .line(HAT, "X.x. X.x. X.x. X.x."),

        new DrumStyles("Практика", "Шестнадцатые", 84, 50, FOUR_FOUR)
            .line(HAT, "Xxxx Xxxx Xxxx Xxxx"),

        new DrumStyles("Практика", "Акцент 3+3+2", 110, 50, FOUR_FOUR)
            .line(KICK, "X... ..X. .... X...")
            .line(HAT,  "X.x. x.X. x.x. X.x."),

        // 3/4 • Three quarter notes
        new DrumStyles("Фолк", "Вальс", 148, 50, THREE_FOUR)
            .line(KICK,  "X... .... ....")
            .line(SNARE, ".... x... x...")
            .line(HAT,   "X... x... x..."),

        new DrumStyles("Фолк", "Медленный вальс", 84, 50, THREE_FOUR)
            .line(KICK,  "X... .... ....")
            .line(SNARE, ".... x... x...")
            .line(RIDE,  "X.x. x.x. x.x."),

        new DrumStyles("Фолк", "Мазурка", 130, 50, THREE_FOUR)
            .line(KICK,  "X..x .... ....")
            .line(SNARE, ".... X... x...")
            .line(HAT,   "X.x. X... x..."),

        new DrumStyles("Кантри", "Кантри-вальс", 106, 53, THREE_FOUR)
            .line(KICK,  "X... .... ..x.")
            .line(SNARE, ".... x... X...")
            .line(HAT,   "X.x. x.x. x.x."),

        new DrumStyles("Джаз", "Джаз-вальс", 136, 66, THREE_FOUR)
            .line(KICK,  "X... .... ....")
            .line(SNARE, ".... ..x. ....")
            .line(HAT,   ".... x... x...")
            .line(RIDE,  "X... X.x. x.x."),

        new DrumStyles("Джаз", "Три доли свинга", 164, 62, THREE_FOUR)
            .line(KICK,  "X... ..x. ....")
            .line(SNARE, "..x. .... ....")
            .line(HAT,   ".... x... ....")
            .line(RIDE,  "X.x. X... X.x."),

        new DrumStyles("Рок", "Вальс на томах", 112, 50, THREE_FOUR)
            .line(KICK,     "X... .... x...")
            .line(SNARE,    ".... X... ....")
            .line(LOW_TOM,  "X.x. .... ..x.")
            .line(HIGH_TOM, ".... ..x. X..."),

        new DrumStyles("Рок", "Рок-вальс", 132, 50, THREE_FOUR)
            .line(KICK,  "X... ..x. ....")
            .line(SNARE, ".... X... ....")
            .line(HAT,   "X.x. X.x. x...")
            .line(OPEN,  ".... .... ..X."),

        new DrumStyles("Поп", "Вальс-баллада", 72, 50, THREE_FOUR)
            .line(KICK,  "X... .... ...x")
            .line(SNARE, ".... .... X...")
            .line(RIDE,  "X.x. x.x. X.x."),

        new DrumStyles("Латина", "Боса в три", 90, 50, THREE_FOUR)
            .line(KICK,  "X..x X... ...x")
            .line(SNARE, "..x. .x.. X...")
            .line(HAT,   "x.X. x.X. x.X."),

        new DrumStyles("Фанк и соул", "Фанк-вальс", 98, 50, THREE_FOUR)
            .line(KICK,  "X..x ..X. .x..")
            .line(SNARE, ".... X... ...x")
            .line(HAT,   "Xxxx .xXx X.x."),

        new DrumStyles("Практика", "Три четверти", 105, 50, THREE_FOUR)
            .line(HAT, "X... x... x..."),

        // 6/8 • Two dotted quarters
        new DrumStyles("Поп", "Баллада в 6/8", 72, 50, SIX_EIGHT)
            .line(KICK,  "X..... ......")
            .line(SNARE, "...... X.....")
            .line(HAT,   "X.x.x. X.x.x."),

        new DrumStyles("Фолк", "Джига", 164, 50, SIX_EIGHT)
            .line(KICK,  "X..... X.....")
            .line(SNARE, "....x. ....x.")
            .line(HAT,   "X.x.x. X.x.x."),

        new DrumStyles("Фолк", "Танец в 6/8", 132, 50, SIX_EIGHT)
            .line(KICK,     "X...x. X.....")
            .line(LOW_TOM,  "X.x... X.x...")
            .line(HIGH_TOM, "....x. ....X."),

        new DrumStyles("Рок", "Кельтский рок", 142, 50, SIX_EIGHT)
            .line(KICK,  "X...x. ..x...")
            .line(SNARE, "...... X.....")
            .line(RIDE,  "X.x.x. X.x.x."),

        new DrumStyles("Рок", "Тяжёлые шесть", 114, 50, SIX_EIGHT)
            .line(KICK,     "X.x... ...xX.")
            .line(SNARE,    "...... X.....")
            .line(LOW_TOM,  "X...x. ......")
            .line(HIGH_TOM, "...... ..x...")
            .line(CRASH,    "X..... ......"),

        new DrumStyles("Блюз", "Медленный блюз", 64, 50, SIX_EIGHT)
            .line(KICK,  "X...x. ....x.")
            .line(SNARE, "...... X.....")
            .line(RIDE,  "X.x.x. X.x.x."),

        new DrumStyles("Фанк и соул", "Соул в 6/8", 88, 50, SIX_EIGHT)
            .line(KICK,  "X..... ..x.x.")
            .line(SNARE, ".....x X.....")
            .line(HAT,   "X.x.x. X.x...")
            .line(OPEN,  "...... ....x."),

        new DrumStyles("Джаз", "Афро-джаз", 128, 50, SIX_EIGHT)
            .line(KICK,    "X..... ..X...")
            .line(SNARE,   "....x. X.....")
            .line(LOW_TOM, "...... ....x.")
            .line(RIDE,    "X.x.x. ..x.X."),

        new DrumStyles("Латина", "Афро-кубинский", 146, 50, SIX_EIGHT)
            .line(KICK,     "X..... X.....")
            .line(SNARE,    "..x... ....X.")
            .line(LOW_TOM,  "....x. ..x...")
            .line(HIGH_TOM, "...... X.....")
            .line(RIDE,     "X.x... X.x..."),

        new DrumStyles("Металл", "Галоп в 6/8", 132, 50, SIX_EIGHT)
            .line(KICK,  "X.xxxx ..XxXx")
            .line(SNARE, "...... X.....")
            .line(RIDE,  "X.x.x. X.x.x."),

        new DrumStyles("Рок", "Триплетный рифф", 118, 50, SIX_EIGHT)
            .line(KICK,    "X.x.x. X...x.")
            .line(SNARE,   "...... X.....")
            .line(HAT,     "X..... X.....")
            .line(LOW_TOM, "..x.x. ....x."),

        new DrumStyles("Практика", "Две тройки", 96, 50, SIX_EIGHT)
            .line(HAT, "X.x.x. X.x.x."),

        // 12/8 • Four dotted quarters
        new DrumStyles("Блюз", "Блюз в 12/8", 90, 50, TWELVE_EIGHT)
            .line(KICK,  "X..... ...... X..... ......")
            .line(SNARE, "...... X..... ...... X.....")
            .line(RIDE,  "X.x.x. X.x.x. X.x.x. X.x.x."),

        new DrumStyles("Блюз", "Тяжёлый шаффл", 112, 50, TWELVE_EIGHT)
            .line(KICK,  "X...x. ...... X...x. ......")
            .line(SNARE, "...... X..... ...... X.....")
            .line(HAT,   "X...x. X...x. X...x. X...x."),

        new DrumStyles("Блюз", "Блюз с подхватом", 100, 50, TWELVE_EIGHT)
            .line(KICK,  "X..... ....x. X..... ....x.")
            .line(SNARE, "....x. X..... ....x. X.....")
            .line(RIDE,  "X..... X.x.x. X..... X.x.x."),

        new DrumStyles("Фанк и соул", "Мемфис", 86, 50, TWELVE_EIGHT)
            .line(KICK,  "X...x. ..x... X..... ....x.")
            .line(SNARE, "...... X..... .....x X.....")
            .line(HAT,   "X.x.x. X.x.x. X.x.x. X.x...")
            .line(OPEN,  "...... ...... ...... ....x."),

        new DrumStyles("Фанк и соул", "Госпел", 124, 50, TWELVE_EIGHT)
            .line(KICK,  "X..... ....x. X.x.x. ......")
            .line(SNARE, "...... X..... ...... X...x.")
            .line(RIDE,  "X.x.x. X.x.x. X.x.x. X...x."),

        new DrumStyles("Поп", "Медляк в 12/8", 76, 50, TWELVE_EIGHT)
            .line(KICK,  "X..... ...... X...x. ......")
            .line(SNARE, "...... x..... ...... x.....")
            .line(HAT,   "X.x.x. x.x.x. X.x.x. x.x.x."),

        new DrumStyles("Рок", "Рок в 12/8", 138, 50, TWELVE_EIGHT)
            .line(KICK,  "X.x.x. ...... X.x... ....x.")
            .line(SNARE, "...... X..... ...... X.....")
            .line(RIDE,  "X..... X..... X..... X....."),

        new DrumStyles("Рок", "Томовый шаффл", 108, 50, TWELVE_EIGHT)
            .line(KICK,     "X..... ....x. X..... ......")
            .line(SNARE,    "...... X..... ...... X.....")
            .line(LOW_TOM,  "X...x. ..x... X...x. ....x.")
            .line(HIGH_TOM, "...... ....x. ..x... ..x...")
            .line(CRASH,    "X..... ...... ...... ......"),

        new DrumStyles("Металл", "Двойная бочка", 128, 50, TWELVE_EIGHT)
            .line(KICK,  "XxXxXx XxXxXx XxXxXx XxXxXx")
            .line(SNARE, "...... X..... ...... X.....")
            .line(RIDE,  "X.x.x. X.x.x. X.x.x. X.x.x."),

        new DrumStyles("Джаз", "Свинг в 12/8", 172, 50, TWELVE_EIGHT)
            .line(KICK,  "X..... ...... x..... ......")
            .line(SNARE, "....x. ...... ..x... ......")
            .line(HAT,   "...... x..... ...... x.....")
            .line(RIDE,  "X..... X...x. X..... X...x."),

        new DrumStyles("Латина", "Гемиола", 116, 50, TWELVE_EIGHT)
            .line(KICK,  "X..... X..... X..... X.....")
            .line(SNARE, "....x. ..x... ....x. ..x...")
            .line(RIDE,  "X.x.x. X.x.x. X.x.x. X.x.x."),

        new DrumStyles("Практика", "Четыре тройки", 108, 50, TWELVE_EIGHT)
            .line(HAT, "X.x.x. X.x.x. X.x.x. X.x.x."),

        // 7/8 • Spaces show the groups in the time signature
        new DrumStyles("Рок", "Семь • 2+2+3", 112, 50, SEVEN_EIGHT)
            .line(KICK,  "X... .... X...x.")
            .line(SNARE, ".... X... ......")
            .line(HAT,   "X.x. X.x. X.x.x."),

        new DrumStyles("Рок", "Семь • 3+2+2", 120, 50, SEVEN_EIGHT)
            .line(KICK,  "X...x. .... X...")
            .line(SNARE, "...... X... ....")
            .line(RIDE,  "X.x.x. X.x. X.x."),

        new DrumStyles("Рок", "Семь • 2+3+2", 102, 50, SEVEN_EIGHT)
            .line(KICK,  "X... ..x.x. ....")
            .line(SNARE, ".... X..... X...")
            .line(HAT,   "X.x. X.x.x. X.x."),

        new DrumStyles("Фолк", "Балканы • 2+2+3", 146, 50, SEVEN_EIGHT)
            .line(KICK,     "X... X... X.....")
            .line(LOW_TOM,  "X... .... X...x.")
            .line(HIGH_TOM, "..x. X... ..x..."),

        new DrumStyles("Фолк", "Рученица • 2+2+3", 164, 50, SEVEN_EIGHT)
            .line(KICK,  "X... .... X.....")
            .line(SNARE, "..x. X.x. ....x.")
            .line(RIDE,  "X... X... X.x..."),

        new DrumStyles("Джаз", "Фьюжн • 3+2+2", 126, 50, SEVEN_EIGHT)
            .line(KICK,  "X..... ..x. X...")
            .line(SNARE, "....x. X... ..x.")
            .line(RIDE,  "X..x.. X.x. X.x."),

        new DrumStyles("Металл", "Рифф • 2+2+3", 134, 50, SEVEN_EIGHT)
            .line(KICK,  "X.xx X.xx X.xxxx")
            .line(SNARE, ".... X... ..X...")
            .line(RIDE,  "X... X... X.x.x."),

        new DrumStyles("Металл", "Рифф • 3+2+2", 144, 50, SEVEN_EIGHT)
            .line(KICK,  "XxXxXx ..X. Xxx.")
            .line(SNARE, "...... X... ....")
            .line(RIDE,  "X.x.x. X.x. X.x."),

        new DrumStyles("Фанк и соул", "Фанк • 2+3+2", 98, 50, SEVEN_EIGHT)
            .line(KICK,  "X..x ..x.X. .x..")
            .line(SNARE, ".... X....x X...")
            .line(HAT,   "XxXx .xXxxx .x..")
            .line(OPEN,  ".... ...... ..X."),

        new DrumStyles("Практика", "Клик • 2+2+3", 110, 50, SEVEN_EIGHT)
            .line(KICK, "x... .... ......")
            .line(RIDE, "X... X... X....."),

        new DrumStyles("Практика", "Клик • 3+2+2", 110, 50, SEVEN_EIGHT)
            .line(KICK, "x..... .... ....")
            .line(RIDE, "X..... X... X..."),

        new DrumStyles("Практика", "Клик • 2+3+2", 110, 50, SEVEN_EIGHT)
            .line(KICK, "x... ...... ....")
            .line(RIDE, "X... X..... X...")
    };
}
