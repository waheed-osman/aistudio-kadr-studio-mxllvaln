package app.kadr.studio.model

enum class StudioStage(val title: String, val shortLabel: String) {
    AUTHORING("١ · التأليف", "التأليف"),
    DIRECTING("٢ · الإخراج", "الإخراج"),
    PRODUCTION("٣ · الإنتاج", "الإنتاج"),
    MOVIE("٤ · الفيلم النهائي", "الفيلم")
}

enum class AuthoringSubTab(val label: String) {
    IDEA("الفكرة"),
    CHARACTERS("الشخصيات"),
    CHAPTERS("الفصول"),
    STRUCTURE("الهيكل والأدوات")
}

enum class DialogueLanguage(val id: String, val shortLabel: String, val hint: String) {
    EGYPTIAN("egyptian", "عامية مصري (افتراضي)", "حوار مصري طبيعي قريب للقلب"),
    MSA("msa", "العربية الفصحى", "فصحى سينمائية بليغة ومضبوطة"),
    GULF("gulf", "عامية خليجي", "لهجة خليجية دافئة وواضحة"),
    LEVANTINE("levantine", "عامية شامي", "لهجة شامية معبّرة"),
    ENGLISH("english", "English", "سيناريو وحوار بالإنجليزية"),
    CUSTOM("custom", "اختياري / مخصص", "اكتب اللهجة أو اللغة اللي تناسبك")
}

enum class CinemaVoiceName(val voiceId: String, val arabicLabel: String) {
    CHARON("Charon", "Charon · رجولي عميق"),
    FENRIR("Fenrir", "Fenrir · درامي جهوري"),
    KORE("Kore", "Kore · نسائي رصين"),
    ZEPHYR("Zephyr", "Zephyr · نسائي دافئ"),
    PUCK("Puck", "Puck · شاب حيوي")
}

enum class VideoExportFormat(val ext: String, val title: String, val note: String) {
    MP4("mp4", "MP4 (H.264 + AAC)", "الأفضل للهواتف واليوتيوب"),
    MOV("mov", "MOV (QuickTime)", "لبرامج المونتاج الاحترافية"),
    WEBM("webm", "WebM (VP8)", "خفيف وسريع للمشاركة"),
    GIF("gif", "GIF متحرك", "للمشاركة الفورية بدون صوت")
}

enum class VideoAspectRatio(val label: String, val width: Int, val height: Int) {
    CINEMA_16_9("16:9 Cinema", 1280, 720),
    MOBILE_9_16("9:16 Mobile", 720, 1280),
    SCOPE_21_9("21:9 Scope", 1280, 544)
}

data class ModelConfig(
    val apiKey: String = "",
    val textModel: String = "",
    val visualModel: String = "",
    val ttsModel: String = "",
    val serverUrl: String = ""
)

data class CharacterProfile(
    val name: String,
    val role: String,
    val visualAnchorEn: String,
    val voiceProfile: String,
    val defaultVoice: CinemaVoiceName = CinemaVoiceName.CHARON,
    val referenceImageDataUrl: String? = null
)

data class UploadedCharacterPhoto(
    val id: String,
    val name: String,
    val role: String,
    val dataUrl: String,
    val source: String = "upload"
)

data class VideoReferenceData(
    val fileName: String,
    val uriString: String,
    val durationSeconds: Double,
    val mode: String = "edit", // "edit" | "reference"
    val editInstruction: String = "",
    val keyframesBase64: List<String> = emptyList()
)

data class ProductionScene(
    val sceneNumber: Int,
    val title: String,
    val slugline: String,
    val timecode: String,
    val durationSeconds: Int,
    val dramaticDescription: String,
    val shotType: String,
    val cameraMovement: String,
    val angle: String,
    val lensAndFraming: String,
    val motionDirection: String,
    val masterPromptEn: String,
    val lightingAndPalette: String,
    val hasDialogue: Boolean,
    val speaker: String,
    val deliveryType: String,
    val arabicScript: String,
    val vocalToneAndEmotion: String,
    val ambientSfx: String,
    val musicMoodAndGenre: String,
    val vfxAndPost: String,
    val colorGrade: String = "teal-amber",
    val atmosphereEffect: String = "mist",
    val previewSvgOrDataUrl: String? = null,
    val generatedWavPath: String? = null,
    val selectedVoice: CinemaVoiceName = CinemaVoiceName.CHARON
)

data class ProductionPlan(
    val id: String,
    val projectTitle: String,
    val projectTitleEn: String,
    val logline: String,
    val fullStoryNarrative: String,
    val animationStyle: String,
    val genre: String,
    val tone: String,
    val narratorPerspective: String,
    val dialogueLanguage: DialogueLanguage,
    val customLanguage: String,
    val theme: String,
    val settingWorld: String,
    val directorWelcomeNote: String,
    val storyInput: String,
    val visualStyleEn: String,
    val colorPaletteSummary: String,
    val cameraPackage: String,
    val audioSignature: String,
    val characters: List<CharacterProfile>,
    val scenes: List<ProductionScene>,
    val characterPhotos: List<UploadedCharacterPhoto> = emptyList(),
    val sourceMode: String = "text"
)

data class StoryStarter(
    val id: String,
    val label: String,
    val story: String,
    val genre: String,
    val tone: String,
    val theme: String,
    val settingWorld: String
)

object StudioCatalog {
    val genres = listOf(
        "دراما", "غموض", "خيال علمي", "مغامرة",
        "عائلي / أطفال", "كوميدي", "فانتازيا", "تشويق"
    )

    val tones = listOf(
        "دافئة وإنسانية", "مشوقة وغامضة", "ملحمية",
        "خفيفة ومرحة", "درامية عميقة", "شاعرية"
    )

    val perspectives = listOf(
        "راوي عليم (ضمير الغائب)",
        "المتكلم (بطل القصة)",
        "حوار تمثيلي مباشر"
    )

    val animationStyles = listOf(
        "رسوم متحركة ثلاثية الأبعاد (Pixar 3D)",
        "أنمي سينمائي (Ghibli / Makoto Shinkai)",
        "فيلم حي واقعي (Live Action Cinema)",
        "رسم رقمي زيتي متحرك (Arcane Style)",
        "ستوب موشن وصلصال (Claymation 3D)"
    )

    val visualStyles = listOf(
        "إضاءة ذهبية دافئة مع ضباب سينمائي",
        "نيون ليلي وأمطار مع تباين أزرق وعنبر",
        "نوار كلاسيكي بظلال عميقة وتباين حاد",
        "ألوان طبيعية مشرقة بعمق ميدان ناعم"
    )

    val starters = listOf(
        StoryStarter(
            id = "sami-cat",
            label = "سامي والقطة",
            story = "كان سامي ماشي في طريقه للمدرسة الصبح بدري لما سمع صوت مواء خافت طالع من زقاق ضيق بين البيوت القديمة، ولما قرب لقى قطة صغيرة خايفة مستخبية في الضلمة فقرر يساعدها.",
            genre = "عائلي / أطفال",
            tone = "دافئة وإنسانية",
            theme = "الرحمة والشجاعة في المواقف الصغيرة",
            settingWorld = "حارة مصرية هادئة وقت الشروق"
        ),
        StoryStarter(
            id = "cairo-lantern",
            label = "سر الفانوس القديم",
            story = "ميكانيكي سيارات في وسط البلد بيكتشف إن فانوس نحاس قديم سابه جده بيفتح بوابة لذكريات القاهرة من مية سنة، ولازم يرجّع قطعة مفقودة قبل ما الشمس تغيب.",
            genre = "غموض",
            tone = "مشوقة وغامضة",
            theme = "الارتباط بالجذور واكتشاف الذات",
            settingWorld = "وسط البلد وخان الخليلي وقت الغروب"
        ),
        StoryStarter(
            id = "nile-drone",
            label = "ساعي النيل",
            story = "في القاهرة سنة 2045، شابة بتشتغل في توصيل الطلبات بدرون صغير بتلاقي رسالة ورقية حقيقية جوة طرد منسي وبتحاول توصلها لصاحبها قبل فوات الأوان.",
            genre = "خيال علمي",
            tone = "شاعرية",
            theme = "الأمل والتواصل الإنساني وسط التكنولوجيا",
            settingWorld = "كورنيش النيل المستقبلي ليلاً"
        )
    )

    fun createSamplePlan(): ProductionPlan {
        val s1 = ProductionScene(
            sceneNumber = 1,
            title = "النداء الخافت",
            slugline = "EXT. OLD ALLEYWAY - DAWN",
            timecode = "00:00 – 00:06",
            durationSeconds = 6,
            dramaticDescription = "كان سامي ماشي في طريقه للمدرسة لما سمع صوت مواء ضعيف جاي من زاوية مضلمة جنب الحيطة القديمة.",
            shotType = "Medium Tracking Shot",
            cameraMovement = "Slow Push-In",
            angle = "Eye-level",
            lensAndFraming = "35mm · 16:9",
            motionDirection = "push-in",
            masterPromptEn = "Warm 3D animated boy in school uniform walking through golden morning alley hearing a faint meow from a shadowed corner",
            lightingAndPalette = "إضاءة شروق دافئة مع ظل أزرق ناعم",
            hasDialogue = true,
            speaker = "سامي",
            deliveryType = "همس متسائل",
            arabicScript = "إيه الصوت ده؟ في حد هنا ولا إيه؟",
            vocalToneAndEmotion = "فضول لطيف وحذر",
            ambientSfx = "خطوات هادئة على الرصيف مع مواء خافت",
            musicMoodAndGenre = "موسيقى بيانو ناعمة وبداية دافئة",
            vfxAndPost = "أشعة شمس ذهبية خفيفة وغبار صباحي",
            colorGrade = "warm-kodak",
            atmosphereEffect = "mist",
            selectedVoice = CinemaVoiceName.PUCK
        )
        val s2 = ProductionScene(
            sceneNumber = 2,
            title = "القطة المستخبية",
            slugline = "EXT. SHADOWED CORNER - DAWN",
            timecode = "00:06 – 00:12",
            durationSeconds = 6,
            dramaticDescription = "سامي وطّى بهدوء جنب كرتونة مبلولة ولقى قطة بيضا صغيرة بترتعش من البرد.",
            shotType = "Close-Up",
            cameraMovement = "Tilt Down",
            angle = "Low Angle",
            lensAndFraming = "50mm · 16:9",
            motionDirection = "tilt-down",
            masterPromptEn = "Close-up 3D animation of small frightened white kitten peeking from behind cardboard box as warm sunlight touches its fur",
            lightingAndPalette = "تباين لطيف بين الضل وضوء الشمس الدافي",
            hasDialogue = true,
            speaker = "سامي",
            deliveryType = "نبرة حنونة",
            arabicScript = "ما تخافيش يا صغننة، أنا هنا مش هأذيكي خالص.",
            vocalToneAndEmotion = "حنان وطمأنينة",
            ambientSfx = "مواء ناعم وصوت ورق كرتون",
            musicMoodAndGenre = "وتر تشيلو حنين ولطيف",
            vfxAndPost = "بوكيه دافي في الخلفية",
            colorGrade = "teal-amber",
            atmosphereEffect = "mist",
            selectedVoice = CinemaVoiceName.PUCK
        )
        val s3 = ProductionScene(
            sceneNumber = 3,
            title = "صديق جديد",
            slugline = "EXT. SUNLIT STREET - MORNING",
            timecode = "00:12 – 00:18",
            durationSeconds = 6,
            dramaticDescription = "القطة نطّت في إيد سامي بأمان وابتسم وهو شايلها في طريق جديد مليان شمس وأمل.",
            shotType = "Wide Shot",
            cameraMovement = "Pull-Out Crane",
            angle = "High Wide",
            lensAndFraming = "24mm · 16:9",
            motionDirection = "pull-out",
            masterPromptEn = "3D animated boy smiling warmly cradling white kitten in sunlit charming alley walking toward glowing morning street",
            lightingAndPalette = "ألوان مشرقة ذهبية وسما زرقا صافية",
            hasDialogue = true,
            speaker = "الراوي",
            deliveryType = "سرد دافئ",
            arabicScript = "وفي اللحظة دي عرف سامي إن أجمل حاجة في اليوم مش المدرسة.. لكن القلب اللي قرر يساعد.",
            vocalToneAndEmotion = "دفء وحكمة بسيطة",
            ambientSfx = "زقزقة عصافير الصباح وضحكة خفيفة",
            musicMoodAndGenre = "موسيقى أوركسترالية خفيفة مبهجة",
            vfxAndPost = "توهج شمس صباحي دافئ",
            colorGrade = "warm-kodak",
            atmosphereEffect = "none",
            selectedVoice = CinemaVoiceName.CHARON
        )
        return ProductionPlan(
            id = "sample_sami_cat",
            projectTitle = "سامي والقطة في الطريق للمدرسة",
            projectTitleEn = "Sami and the Alley Kitten",
            logline = "في طريقه الصباحي للمدرسة، يلتقي سامي بقطة تائهة في زقاق قديم ويقرر إنقاذها ليكتشف معنى الرحمة.",
            fullStoryNarrative = "كان سامي ماشي بدري في طريقه للمدرسة وسط شوارع الحي الهادية، وفجأة سمع مواء ضعيف جاي من زقاق ضيق. لما قرّب لقى قطة بيضا صغيرة مرعوبة من البرد. قعد جنبها بهدوء وطمنها لحد ما قربت منه وحطت راسها على إيده، وبقت بداية صداقة دافية غيّرت يومه كله.",
            animationStyle = animationStyles[0],
            genre = "عائلي / أطفال",
            tone = "دافئة وإنسانية",
            narratorPerspective = perspectives[0],
            dialogueLanguage = DialogueLanguage.EGYPTIAN,
            customLanguage = "",
            theme = "الرحمة والشجاعة في المواقف البسيطة",
            settingWorld = "حارة مصرية هادئة وقت الشروق",
            directorWelcomeNote = "خطة جاهزة بالعامية المصرية — تقدر ترسم المشاهد وتولّد الأصوات وتصدر الفيلم MP4 مباشرة.",
            storyInput = starters[0].story,
            visualStyleEn = "3D Pixar-inspired storybook animation, warm volumetric morning sunlight, expressive characters, 16:9 cinema",
            colorPaletteSummary = "ذهبي شروق دافئ مع أزرق ظلال ناعم",
            cameraPackage = "ARRI Alexa Mini LF · 35mm Anamorphic",
            audioSignature = "عامية مصرية دافئة مع بيانو وأوتار هادئة",
            characters = listOf(
                CharacterProfile(
                    name = "سامي",
                    role = "البطل · تلميذ طيب القلب",
                    visualAnchorEn = "10-year-old Egyptian boy with curly dark hair, warm amber eyes, navy school sweater and tan backpack",
                    voiceProfile = "صوت طفولي/شاب حيوي ودافئ",
                    defaultVoice = CinemaVoiceName.PUCK
                ),
                CharacterProfile(
                    name = "لوزة (القطة)",
                    role = "القطة الصغيرة التائهة",
                    visualAnchorEn = "Tiny fluffy white kitten with bright green eyes and a small smudge on one ear",
                    voiceProfile = "مؤثرات صوتية ناعمة",
                    defaultVoice = CinemaVoiceName.ZEPHYR
                )
            ),
            scenes = listOf(s1, s2, s3)
        )
    }
}
