package com.sixthos.app.data

import java.time.LocalDate

object Seed {
    val PLAN_START_DATE: LocalDate = LocalDate.of(2026, 12, 4)
    val MID_YEAR_EXAM_DATE: LocalDate = LocalDate.of(2027, 1, 21)
    val EXAM_WEEK_START: LocalDate = LocalDate.of(2027, 1, 16)

    const val STUDY_MULTIPLIER_TIP: String =
        "ساعة الفيديو في الرياضيات والفيزياء والكيمياء = 1.8 ساعة دراسة فعلية. المشاهدة بالعين وحدها بدون حل يدوي لا تُحتسب إنجازاً."

    val STREAK_PILLARS: List<String> = listOf(
        "استيقاظ 5:00 ونوم بوقته",
        "صفر ريلز وإنستغرام",
        "صفر كافيين متأخر",
        "صفاء وعفة نفسية",
    )

    // Anti-Fragile Core Stations ONLY (Zero meal/shower/micro-routine clutter, generous shock-absorber buffers!)
    val WORKDAY_TASKS: List<TaskDef> = listOf(
        TaskDef(
            id = "w2",
            startMin = 330, // 05:30 - 07:00 (35m free buffer before school)
            endMin = 420,
            title = "الكتلة الدراسية ١: علميات ثقيلة (رياضيات / فيزياء / كيمياء)",
            category = TaskCategory.STUDY,
            requiresPaperCheck = true,
            isFixedTime = false,
            isRewardLocked = false,
            hint = "أعلى صفاء ذهني في اليوم؛ حل مسائل بالورقة والقلم",
        ),
        TaskDef(
            id = "w4",
            startMin = 455, // 07:35 - 12:15 (1h 45m free buffer after for lunch & nap!)
            endMin = 735,
            title = "دوام المدرسة",
            category = TaskCategory.SCHOOL,
            requiresPaperCheck = false,
            isFixedTime = true,
            isRewardLocked = false,
            hint = "موعد ثابت؛ اضغط «إهمال» لتخطّيه فوراً في أيام الإجازة",
        ),
        TaskDef(
            id = "w6",
            startMin = 840, // 14:00 - 15:30 (30m free buffer after)
            endMin = 930,
            title = "الكتلة الدراسية ٢: المادة العلمية الثانية / الفصل الجديد",
            category = TaskCategory.STUDY,
            requiresPaperCheck = true,
            isFixedTime = false,
            isRewardLocked = false,
            hint = "محطة الظهيرة الأساسية بعد الراحة والغداء",
        ),
        TaskDef(
            id = "w8",
            startMin = 960, // 16:00 - 16:50 (40m free buffer after for shower & meal!)
            endMin = 1010,
            title = "التمرين الرياضي",
            category = TaskCategory.WORKOUT,
            requiresPaperCheck = false,
            isFixedTime = false,
            isRewardLocked = false,
            hint = "أنجز تمرينك في تطبيقك المخصص ثم خذ راحتك",
        ),
        TaskDef(
            id = "w10",
            startMin = 1050, // 17:30 - 19:00 (60m free buffer after for dinner & family!)
            endMin = 1140,
            title = "الكتلة الدراسية ٣: مواد الحفظ واللغات (أحياء / عربي / إنكليزي / إسلامية)",
            category = TaskCategory.STUDY,
            requiresPaperCheck = false,
            isFixedTime = false,
            isRewardLocked = false,
            hint = "قواعد، رسوم أحياء، أدب، يونتات الإنكليزي",
        ),
        TaskDef(
            id = "w14",
            startMin = 1200, // 20:00 - 20:50
            endMin = 1250,
            title = "قراءة هادئة أو أمن سيبراني",
            category = TaskCategory.READING,
            requiresPaperCheck = false,
            isFixedTime = false,
            isRewardLocked = false,
            hint = "ختام اليوم بهدوء ومكافأة ذهنية قبل النوم",
        ),
    )

    val WEEKEND_TASKS: List<TaskDef> = listOf(
        TaskDef(
            id = "h2",
            startMin = 360, // 06:00 - 07:30 (90m free breakfast & rest buffer!)
            endMin = 450,
            title = "الكتلة الدراسية ١: رياضيات / مسائل بالورقة والقلم",
            category = TaskCategory.STUDY,
            requiresPaperCheck = true,
            isFixedTime = false,
            isRewardLocked = false,
            hint = "بداية هادئة بتركيز عميق",
        ),
        TaskDef(
            id = "h4",
            startMin = 540, // 09:00 - 10:30 (3.5h free midday buffer for rest, lunch & nap!)
            endMin = 630,
            title = "الكتلة الدراسية ٢: فيزياء أو كيمياء",
            category = TaskCategory.STUDY,
            requiresPaperCheck = true,
            isFixedTime = false,
            isRewardLocked = false,
            hint = "حل المسائل باليد قبل رؤية الحل",
        ),
        TaskDef(
            id = "h6",
            startMin = 840, // 14:00 - 15:30 (45m free buffer after)
            endMin = 930,
            title = "الكتلة الدراسية ٣: عربي / أحياء / إنكليزي / إسلامية",
            category = TaskCategory.STUDY,
            requiresPaperCheck = false,
            isRewardLocked = false,
            hint = "مواد الحفظ واللغات والمراجعة",
        ),
        TaskDef(
            id = "h9",
            startMin = 975, // 16:15 - 17:05 (2h+ free evening buffer for shower & dinner!)
            endMin = 1025,
            title = "التمرين الرياضي",
            category = TaskCategory.WORKOUT,
            requiresPaperCheck = false,
            isFixedTime = false,
            isRewardLocked = false,
            hint = "أنجز تمرينك في تطبيقك المخصص",
        ),
        TaskDef(
            id = "h13",
            startMin = 1160, // 19:20 - 20:20
            endMin = 1220,
            title = "قراءة هادئة أو أمن سيبراني",
            category = TaskCategory.READING,
            requiresPaperCheck = false,
            isFixedTime = false,
            isRewardLocked = false,
            hint = "ختام اليوم بهدوء قبل النوم",
        ),
    )

    val SUBJECTS: List<SubjectDef> = listOf(
        SubjectDef(
            id = "math",
            name = "الرياضيات",
            teacher = "أ. رعد ابراهيم حسين",
            playlistUrl = "https://www.youtube.com/playlist?list=PLmmgs7fj1Yxp7dk7Dz6ni3Dbdl261bR4l",
            colorHex = 0xff3b82f6L,
            multiplier = 1.8,
            confirmLabel = "حللت التمارين باليد",
            lectures = listOf(
                LectureDef("math_1", "مراجعة شاملة / الفصل الأول (الأعداد المركبة)", 380, optional = false),
                LectureDef("math_2", "مراجعة مركزة وشاملة / الفصل الثاني (القطوع المخروطية)", 365, optional = false),
                LectureDef("math_3", "مراجعة شاملة / الفصل الثالث (التفاضل) - الجزء الأول", 468, optional = false),
                LectureDef("math_4", "مراجعة شاملة / الفصل الثالث (التفاضل) - الجزء الثاني", 422, optional = false),
            ),
        ),
        SubjectDef(
            id = "chem",
            name = "الكيمياء",
            teacher = "أ. حسين الهاشمي",
            playlistUrl = "https://www.youtube.com/playlist?list=PLrcSDRANYgIlj79fjdDvnSiOxDnJGYcHo",
            colorHex = 0xff06b6d4L,
            multiplier = 1.8,
            confirmLabel = "حللت التمارين باليد",
            lectures = listOf(
                LectureDef("chem_1", "المراجعة المركزة - الفصل الأول (الثرموداينمك) وحل الوزاريات", 415, optional = false),
                LectureDef("chem_2", "المراجعة المركزة - الفصل الثاني (الاتزان الكيميائي) وحل الوزاريات", 390, optional = false),
                LectureDef("chem_3", "المراجعة المركزة - الفصل الثالث (الاتزان الأيوني) - الجزء 1", 291, optional = false),
                LectureDef("chem_4", "المراجعة المركزة - الفصل الثالث (الاتزان الأيوني) - الجزء 2", 257, optional = false),
                LectureDef("chem_5", "المراجعة المركزة - الفصل الثالث (الاتزان الأيوني) - الجزء 3", 251, optional = false),
            ),
        ),
        SubjectDef(
            id = "phys",
            name = "الفيزياء",
            teacher = "أ. حسين محمد",
            playlistUrl = "https://www.youtube.com/playlist?list=PLTGUP-aD9V7R1mIPytwxvPlbW-44AoLk4",
            colorHex = 0xff8b5cf6L,
            multiplier = 1.8,
            confirmLabel = "حللت التمارين باليد",
            lectures = listOf(
                LectureDef("phys_1", "الفصل الأول (المتسعات) - جميع الكلاميات", 254, optional = false),
                LectureDef("phys_2", "الفصل الأول (المتسعات) - جميع المسائل", 269, optional = false),
                LectureDef("phys_3", "الفصل الأول (المتسعات) - مراجعة الربط المختلط", 82, optional = false),
                LectureDef("phys_4", "الفصل الثاني (الحث الكهرومغناطيسي) - جميع الكلاميات", 358, optional = false),
                LectureDef("phys_5", "الفصل الثاني (الحث الكهرومغناطيسي) - جميع المسائل", 190, optional = false),
                LectureDef("phys_6", "الفصل الثالث (التيار المتناوب) - جميع الكلاميات", 244, optional = false),
                LectureDef("phys_7", "الفصل الثالث (التيار المتناوب) - جميع المسائل", 345, optional = false),
                LectureDef("phys_8", "الفصل الرابع (الموجات الكهرومغناطيسية) - جميع الكلاميات", 210, optional = false),
                LectureDef("phys_9", "الفصل الرابع (الموجات الكهرومغناطيسية) - جميع المسائل", 38, optional = false),
            ),
        ),
        SubjectDef(
            id = "bio",
            name = "الأحياء",
            teacher = "أ. سالم آل منصور",
            playlistUrl = "https://www.youtube.com/playlist?list=PLMi5-AOffpsUJJIsLZHJdB8F3jrc3Q9X0",
            colorHex = 0xff22c55eL,
            multiplier = 1.0,
            confirmLabel = "حفظت وراجعت",
            lectures = listOf(
                LectureDef("bio_1", "الفصل الأول (الخلية) - محاضرة 1", 101, optional = false),
                LectureDef("bio_2", "الفصل الأول (الخلية) - محاضرة 2", 75, optional = false),
                LectureDef("bio_3", "الفصل الأول (الخلية) - محاضرة 3", 75, optional = false),
                LectureDef("bio_4", "الفصل الأول (الخلية) - محاضرة 4", 76, optional = false),
                LectureDef("bio_5", "الفصل الأول (الخلية) - محاضرة 5 والأخيرة", 131, optional = false),
                LectureDef("bio_6", "الفصل الثاني (الأنسجة) - محاضرة 1", 79, optional = false),
                LectureDef("bio_7", "الفصل الثاني (الأنسجة) - محاضرة 2", 78, optional = false),
                LectureDef("bio_8", "الفصل الثاني (الأنسجة) - محاضرة 3", 71, optional = false),
                LectureDef("bio_9", "الفصل الثاني (الأنسجة) - محاضرة 4 والأخيرة", 66, optional = false),
                LectureDef("bio_10", "الفصل الثالث (التكاثر) - محاضرة 1", 111, optional = false),
                LectureDef("bio_11", "الفصل الثالث (التكاثر) - محاضرة 2", 76, optional = false),
                LectureDef("bio_12", "الفصل الثالث (التكاثر) - محاضرة 3", 71, optional = false),
                LectureDef("bio_13", "الفصل الثالث (التكاثر) - محاضرة 4", 76, optional = false),
                LectureDef("bio_14", "الفصل الثالث (التكاثر) - محاضرة 5", 98, optional = false),
                LectureDef("bio_15", "الفصل الثالث (التكاثر) - محاضرة 6", 87, optional = false),
                LectureDef("bio_16", "الفصل الثالث (التكاثر) - محاضرة 7 والأخيرة", 123, optional = false),
            ),
        ),
        SubjectDef(
            id = "ar",
            name = "اللغة العربية",
            teacher = "أ. رفل الزبيدي (الجزء الأول فقط)",
            playlistUrl = "https://youtube.com/playlist?list=PLF_Y_oOzrbrE&si=h56c5EfKy-nY9EHt",
            colorHex = 0xfff59e0bL,
            multiplier = 1.0,
            confirmLabel = "حفظت وراجعت",
            lectures = listOf(
                LectureDef("ar_1", "مراجعة أسلوب الاستفهام (بحلقة واحدة)", 176, optional = false),
                LectureDef("ar_2", "مراجعة أسلوب النفي (بحلقة واحدة)", 162, optional = false),
                LectureDef("ar_3", "مراجعة أسلوب التقديم والتأخير (بحلقة واحدة)", 63, optional = false),
                LectureDef("ar_4", "مراجعة أسلوب التوكيد (اختياري حسب المدرسة)", 79, optional = true),
                LectureDef("ar_5", "مراجعة أسلوب النداء (اختياري حسب المدرسة)", 41, optional = true),
                LectureDef("ar_11", "الأدب والنصوص — الجزء الأول (النصف الأول)", 360, optional = false),
                LectureDef("ar_12", "الأدب والنصوص — الجزء الأول (النصف الثاني والوزاريات)", 360, optional = false),
            ),
        ),
        SubjectDef(
            id = "en",
            name = "اللغة الإنكليزية",
            teacher = "أ. محمد حسين (Units 1–4)",
            playlistUrl = "https://www.youtube.com/playlist?list=PLSqa8b1Z8rD50jGJDJxGcIortA459C417",
            colorHex = 0xffec4899L,
            multiplier = 1.0,
            confirmLabel = "حفظت وراجعت",
            lectures = listOf(
                LectureDef("en_1", "قواعد اليونتات 1–4 (التي لا تحتاج الأزمنة)", 90, optional = false),
                LectureDef("en_2", "قواعد اليونتات 1–4 (التي تحتاج الأزمنة + If الشرطية)", 135, optional = false),
                LectureDef("en_3", "القطع الاستيعابية لليونتات 1–4", 70, optional = false),
                LectureDef("en_4", "الأدب (الجزء الداخل في نصف السنة)", 45, optional = false),
                LectureDef("en_5", "الإسقاطات والإملاء والتوصيلات (Units 1–4)", 80, optional = false),
                LectureDef("en_6", "حفظ وكتابة إنشاءات اليونتات 1–4 بالورقة والقلم", 300, optional = false),
            ),
        ),
        SubjectDef(
            id = "isl",
            name = "التربية الإسلامية",
            teacher = "الكتاب / الملزمة (أول ٣ وحدات)",
            playlistUrl = null,
            colorHex = 0xff14b8a6L,
            multiplier = 1.0,
            confirmLabel = "حفظت وراجعت",
            lectures = listOf(
                LectureDef("isl_1", "الوحدة الأولى (آيات الحفظ والمعاني + التفسير + الحديث + الأبحاث)", 280, optional = false),
                LectureDef("isl_2", "الوحدة الثانية (آيات الحفظ والمعاني + التفسير + الحديث + الأبحاث)", 280, optional = false),
                LectureDef("isl_3", "الوحدة الثالثة (آيات الحفظ والمعاني + التفسير + الحديث + الأبحاث)", 280, optional = false),
            ),
        ),
    )

    val WEEKLY_PLAN: List<WeekPlan> = listOf(
        WeekPlan(
            index = 1,
            from = "2026-12-04",
            to = "2026-12-13",
            title = "الأسبوع 1: حسم الشهر الثاني",
            bullets = listOf(
                "الجمعة 4/12 والسبت 5/12: عربي (النفي — رفل الزبيدي) لامتحان الأحد 6/12",
                "الأحد 6/12 والاثنين 7/12: إسلامية (الوحدة الثانية) لامتحان الثلاثاء 8/12",
                "الثلاثاء 8/12 والأربعاء 9/12: أحياء (الفصل الثاني الأنسجة: 4 محاضرات) لامتحان الخميس 10/12",
                "الجمعة 11/12 والسبت 12/12: الإنكليزي المؤجل (Unit 2 + حالات If من Unit 3 + الإنشاء والقطع) + بدء رياضيات ف3 صباحاً"
            ),
            morning = "",
            afternoon = "",
            evening = "",
            note = "",
        ),
        WeekPlan(
            index = 2,
            from = "2026-12-14",
            to = "2026-12-20",
            title = "الأسبوع 2",
            bullets = emptyList(),
            morning = "إعادة ضبط رياضيات ف1 + ف2 كاملة باليد لسد ثغرات الشهرين",
            afternoon = "كيمياء ف3 (الاتزان الأيوني – الجزء 1 و 2: 9 ساعات)",
            evening = "عربي: وزاريات الاستفهام + نصف أدب الجزء الأول | إسلامية: الوحدة 1",
            note = "",
        ),
        WeekPlan(
            index = 3,
            from = "2026-12-21",
            to = "2026-12-27",
            title = "الأسبوع 3",
            bullets = emptyList(),
            morning = "إعادة ضبط فيزياء ف1 + ف2 (مسائل وكلاميات)",
            afternoon = "رياضيات ف3 ج1 (7h 48m) + كيمياء ف3 ج3 (بفر والذوبانية)",
            evening = "أحياء ف3 التكاثر محاضرات 1–4 | إنكليزي: Unit 3 + Unit 1",
            note = "",
        ),
        WeekPlan(
            index = 4,
            from = "2026-12-28",
            to = "2027-01-03",
            title = "الأسبوع 4",
            bullets = emptyList(),
            morning = "رياضيات ف3 ج2 (المعدلات الزمنية، النهايات، التقريب: 7h 02m)",
            afternoon = "فيزياء ف3 التيار المتناوب – مسائل وكلاميات (9h 49m)",
            evening = "أحياء ف3 محاضرات 5–7 | عربي: التقديم والتأخير + تكملة الأدب",
            note = "",
        ),
        WeekPlan(
            index = 5,
            from = "2027-01-04",
            to = "2027-01-10",
            title = "الأسبوع 5",
            bullets = emptyList(),
            morning = "إعادة ضبط كيمياء ف1 + ف2 باليد (مسعر، هيس، كبس، لوشاتليه)",
            afternoon = "فيزياء ف4 الموجات (4h 08m) + تثبيت مسائل فيزياء ف3",
            evening = "أحياء ف1 مراجعة الخلية | إسلامية: الوحدة 3 | إنكليزي: Unit 4 + الإنشاءات",
            note = "",
        ),
        WeekPlan(
            index = 6,
            from = "2027-01-11",
            to = "2027-01-15",
            title = "الأسبوع 6",
            bullets = emptyList(),
            morning = "امتحانات تجريبية ذاتية بوقت محدد في الرياضيات والكيمياء (ف1–3)",
            afternoon = "سد أي محاضرة متبقية + مراجعة بنك الأخطاء في الفيزياء (ف1–4)",
            evening = "عربي: التوكيد والنداء (إن دخلا بمدرستكم) + مراجعة شاملة للأدب",
            note = "",
        ),
        WeekPlan(
            index = 7,
            from = "2027-01-16",
            to = "2027-01-20",
            title = "الأسبوع 7: المراجعة النهائية",
            bullets = emptyList(),
            morning = "",
            afternoon = "",
            evening = "",
            note = "أسبوع المراجعة النهائية الشاملة وحل أسئلة نصف السنة لسنوات سابقة. يتوقف الأمن السيبراني مؤقتاً، ويُخصَّص يوما 19–20 كانون الثاني لمادة اليوم الأول.",
        ),
    )

    val WORKOUT_PLANS: List<WorkoutPlan> = listOf(
        WorkoutPlan(
            index = 0,
            title = "تمرين علوي (Upper Body)",
            exercises = listOf(
                "ضغط عادي 4×أقصى عدد",
                "ضغط ماسي 3×10",
                "Pike Push-ups 3×8",
                "Dips على كرسي 3×12",
                "بلانك 3×45ث"
            ),
        ),
        WorkoutPlan(
            index = 1,
            title = "تمرين سفلي (Lower Body)",
            exercises = listOf(
                "سكوات 4×20",
                "لانجز 3×12 لكل رجل",
                "Glute Bridge 3×15",
                "رفع السمانة 4×20",
                "Wall Sit 3×45ث"
            ),
        ),
        WorkoutPlan(
            index = 2,
            title = "راحة واستشفاء نشط (Rest / Mobility)",
            exercises = listOf(
                "إطالة كاملة 15د",
                "مشي خفيف 20د",
                "تمارين مرونة الورك والكتف 15د"
            ),
        ),
    )

    fun defaultMonthExams(): List<MonthExam> = listOf(
        MonthExam(
            id = "me_isl",
            date = "2026-12-08",
            dateLabel = "الثلاثاء 8 كانون الأول",
            subject = "التربية الإسلامية",
            scope = "امتحان الشهر (بعد غد)",
            done = false,
        ),
        MonthExam(
            id = "me_bio",
            date = "2026-12-10",
            dateLabel = "الخميس 10 كانون الأول",
            subject = "الأحياء",
            scope = "امتحان الشهر",
            done = false,
        ),
        MonthExam(
            id = "me_eng",
            date = "2026-12-13",
            dateLabel = "الأحد 13 كانون الأول",
            subject = "اللغة الإنكليزية",
            scope = "امتحان الشهر",
            done = false,
        ),
    )

    fun findLecture(lectureId: String): Pair<SubjectDef, LectureDef>? {
        for (subject in SUBJECTS) {
            val lec = subject.lectures.firstOrNull { it.id == lectureId }
            if (lec != null) return subject to lec
        }
        return null
    }
}
