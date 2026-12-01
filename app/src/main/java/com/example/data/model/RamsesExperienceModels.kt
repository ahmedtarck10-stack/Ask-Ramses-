package com.example.data.model

import androidx.compose.ui.graphics.Color
import org.json.JSONArray
import org.json.JSONObject

enum class GlassThemeMode(val storageKey: String) {
    DARK_PHARAONIC("dark_pharaonic"),
    CRYSTAL_LIGHT("crystal_light");

    companion object {
        fun fromStorageKey(key: String?): GlassThemeMode {
            return entries.firstOrNull { it.storageKey == key } ?: DARK_PHARAONIC
        }
    }
}

enum class SceneEnvironmentTheme(
    val storageKey: String,
    val titleAr: String,
    val titleEn: String,
    val badgeEmoji: String,
    val primaryGlow: Color,
    val secondaryGlow: Color,
    val skyboxRgba: FloatArray
) {
    MIDNIGHT_OBSIDIAN(
        storageKey = "midnight_obsidian",
        titleAr = "الأسود الزجاجي",
        titleEn = "Obsidian Glass",
        badgeEmoji = "🖤",
        primaryGlow = Color(0xFFF3F4F6),
        secondaryGlow = Color(0xFFA1A1AA),
        skyboxRgba = floatArrayOf(0f, 0f, 0f, 1f)
    ),
    ABU_SIMBEL_SUN(
        storageKey = "abu_simbel_sun",
        titleAr = "شمبانيا دافئ",
        titleEn = "Warm Pearl",
        badgeEmoji = "✨",
        primaryGlow = Color(0xFFF3E5AB),
        secondaryGlow = Color(0xFFD4AF37),
        skyboxRgba = floatArrayOf(0.04f, 0.03f, 0.01f, 1f)
    ),
    CYBER_NEON(
        storageKey = "cyber_neon",
        titleAr = "فروست سيمي وايت",
        titleEn = "Semi-White Frost",
        badgeEmoji = "🤍",
        primaryGlow = Color(0xFFFFFFFF),
        secondaryGlow = Color(0xFFD4D4D8),
        skyboxRgba = floatArrayOf(0.03f, 0.03f, 0.04f, 1f)
    ),
    LAPIS_TEMPLE(
        storageKey = "lapis_temple",
        titleAr = "سموكد بلاتينيوم",
        titleEn = "Smoked Platinum",
        badgeEmoji = "🏛️",
        primaryGlow = Color(0xFFE5E7EB),
        secondaryGlow = Color(0xFF71717A),
        skyboxRgba = floatArrayOf(0.02f, 0.02f, 0.025f, 1f)
    );

    companion object {
        fun fromStorageKey(key: String?): SceneEnvironmentTheme {
            return entries.firstOrNull { it.storageKey == key } ?: MIDNIGHT_OBSIDIAN
        }
    }
}

data class PharaonicQuizQuestion(
    val id: String,
    val categoryAr: String,
    val categoryEn: String,
    val questionAr: String,
    val questionEn: String,
    val optionsAr: List<String>,
    val optionsEn: List<String>,
    val correctIndex: Int,
    val explanationAr: String,
    val explanationEn: String
)

object PharaonicQuizBank {

    val curatedQuestions: List<PharaonicQuizQuestion> = listOf(
        PharaonicQuizQuestion(
            id = "q_abu_simbel_sun",
            categoryAr = "العمارة والفلك",
            categoryEn = "Architecture & Astronomy",
            questionAr = "في أي يومين من كل عام تتعامد أشعة الشمس على وجه الملك رمسيس الثاني في معبد أبو سمبل؟",
            questionEn = "On which two dates each year does the sun illuminate King Rameses II's face inside Abu Simbel?",
            optionsAr = listOf(
                "22 فبراير و22 أكتوبر",
                "1 يناير و1 يوليو",
                "21 مارس و23 سبتمبر",
                "15 مايو و15 نوفمبر"
            ),
            optionsEn = listOf(
                "February 22 & October 22",
                "January 1 & July 1",
                "March 21 & September 23",
                "May 15 & November 15"
            ),
            correctIndex = 0,
            explanationAr = "تتعامد الشمس على قدس أقداس أبو سمبل يوم 22 فبراير و22 أكتوبر (مرتبطتين بموسمي الزراعة والفيضان، أو التتويج والميلاد).",
            explanationEn = "Sunlight aligns with the inner sanctuary on February 22 and October 22, marking Egypt's royal and agricultural cycles."
        ),
        PharaonicQuizQuestion(
            id = "q_kadesh_treaty",
            categoryAr = "الدبلوماسية والتاريخ",
            categoryEn = "Diplomacy & History",
            questionAr = "مع أي مملكة أبرم الملك رمسيس الثاني أول معاهدة سلام مكتوبة في التاريخ البشري؟",
            questionEn = "With which empire did King Rameses II sign humanity's oldest recorded peace treaty?",
            optionsAr = listOf(
                "مملكة الحيثيين (خاتوسيلي الثالث)",
                "مملكة بابل",
                "الإمبراطورية الآشورية",
                "مملكة ليديا"
            ),
            optionsEn = listOf(
                "The Hittite Empire (Hattusili III)",
                "The Babylonian Kingdom",
                "The Assyrian Empire",
                "The Kingdom of Lydia"
            ),
            correctIndex = 0,
            explanationAr = "بعد معركة قادش، وُقّعت المعاهدة المصرية الحيثية عام 1259 ق.م ونُقشت بالهيروغليفية والأكادية المسمارية.",
            explanationEn = "Following the Battle of Kadesh, Rameses II and Hittite King Hattusili III signed the 1259 BCE treaty preserved in hieroglyphs and cuneiform."
        ),
        PharaonicQuizQuestion(
            id = "q_pi_ramesses",
            categoryAr = "المدن والعواصم",
            categoryEn = "Royal Capitals",
            questionAr = "ما اسم العاصمة الملكية التي أسسها رمسيس الثاني في شرق دلتا مصر؟",
            questionEn = "What was the name of the grand Nile Delta capital founded by Rameses II?",
            optionsAr = listOf(
                "بر-رعمسيس",
                "أخيتاتون",
                "منف",
                "نخب"
            ),
            optionsEn = listOf(
                "Pi-Ramesses",
                "Akhetaten",
                "Memphis",
                "Nekheb"
            ),
            correctIndex = 0,
            explanationAr = "بر-رعمسيس (بيت رمسيس) في قنتير بالشرقية كانت عاصمة إدارية وعسكرية مزدهرة بالقصور ومسابك البرونز.",
            explanationEn = "Pi-Ramesses ('House of Rameses') in the eastern Delta served as his radiant administrative, diplomatic, and military capital."
        ),
        PharaonicQuizQuestion(
            id = "q_nefertari",
            categoryAr = "العائلة الملكية",
            categoryEn = "Royal Court",
            questionAr = "من هي الملكة العظيمة التي خصّص لها رمسيس الثاني المعبد الصغير في أبو سمبل؟",
            questionEn = "Which Great Royal Wife did Rameses II honor with her own rock-cut temple at Abu Simbel?",
            optionsAr = listOf(
                "الملكة نفرتاري",
                "الملكة حتشبسوت",
                "الملكة تيي",
                "الملكة نفرتيتي"
            ),
            optionsEn = listOf(
                "Queen Nefertari",
                "Queen Hatshepsut",
                "Queen Tiye",
                "Queen Nefertiti"
            ),
            correctIndex = 0,
            explanationAr = "بنى رمسيس معبداً مستقلاً لنفرتاري وكتب على واجهته: «التي تشرق الشمس من أجلها».",
            explanationEn = "Rameses II dedicated the Small Temple at Abu Simbel to Nefertari, inscribed 'for whom the sun shines'."
        ),
        PharaonicQuizQuestion(
            id = "q_reign_length",
            categoryAr = "التسلسل الزمني",
            categoryEn = "Chronology",
            questionAr = "كم عاماً استمر حكم الملك رمسيس الثاني لمصر تقريباً؟",
            questionEn = "Approximately how many years did King Rameses II rule Egypt?",
            optionsAr = listOf(
                "66 عاماً",
                "18 عاماً",
                "33 عاماً",
                "90 عاماً"
            ),
            optionsEn = listOf(
                "66 years",
                "18 years",
                "33 years",
                "90 years"
            ),
            correctIndex = 0,
            explanationAr = "حكم رمسيس الثاني نحو 66 عاماً (1279–1213 ق.م)، واحتفل بأربعة عشر عيداً لـ«حب-سد» لتجديد حيويته الملكية.",
            explanationEn = "Rameses II reigned for about 66 years (1279–1213 BCE), celebrating an extraordinary 14 Sed festivals."
        ),
        PharaonicQuizQuestion(
            id = "q_karnak_hypostyle",
            categoryAr = "المعابد والآثار",
            categoryEn = "Temples & Monuments",
            questionAr = "كم عموداً شاهقاً تضم بهو الأعمدة الكبرى في معبد الكرنك الذي أتمّ رمسيس الثاني نقوشه؟",
            questionEn = "How many colossal columns fill the Great Hypostyle Hall at Karnak completed by Rameses II?",
            optionsAr = listOf(
                "134 عموداً",
                "42 عموداً",
                "70 عموداً",
                "200 عمود"
            ),
            optionsEn = listOf(
                "134 columns",
                "42 columns",
                "70 columns",
                "200 columns"
            ),
            correctIndex = 0,
            explanationAr = "يحتوي البهو الشهير بالكرنك على 134 عموداً حجرياً عملاقاً على هيئة نبات البردي، أتم رمسيس الثاني معظم نقوشه.",
            explanationEn = "Karnak's Great Hypostyle Hall houses 134 towering papyrus-shaped stone columns adorned with Rameses II's reliefs."
        ),
        PharaonicQuizQuestion(
            id = "q_ramessuem",
            categoryAr = "العمارة الجنائزية",
            categoryEn = "Mortuary Architecture",
            questionAr = "ما اسم المعبد الجنائزي العظيم لرمسيس الثاني في البر الغربي للأقصر؟",
            questionEn = "What is the name of Rameses II's monumental mortuary temple on Luxor's West Bank?",
            optionsAr = listOf(
                "معبد الرامسيوم",
                "الدير البحري",
                "معبد هابو",
                "معبد دندرة"
            ),
            optionsEn = listOf(
                "The Ramesseum",
                "Deir el-Bahari",
                "Medinet Habu",
                "Dendera Temple"
            ),
            correctIndex = 0,
            explanationAr = "الرامسيوم هو المعبد الجنائزي لرمسيس الثاني ويضم بقايا تمثاله الجرانيتي الهائل الذي ألهم قصيدة أوزيماندياس.",
            explanationEn = "The Ramesseum is Rameses II's mortuary complex, famous for its fallen granite colossus that inspired 'Ozymandias'."
        ),
        PharaonicQuizQuestion(
            id = "q_dynasty",
            categoryAr = "التاريخ الملكي",
            categoryEn = "Royal Dynasties",
            questionAr = "إلى أي أسرة فرعونية ينتمي الملك رمسيس الثاني؟",
            questionEn = "Which ancient Egyptian dynasty did King Rameses II belong to?",
            optionsAr = listOf(
                "الأسرة التاسعة عشرة",
                "الأسرة الرابعة",
                "الأسرة الثامنة عشرة",
                "الأسرة السادسة والعشرون"
            ),
            optionsEn = listOf(
                "The Nineteenth Dynasty",
                "The Fourth Dynasty",
                "The Eighteenth Dynasty",
                "The Twenty-Sixth Dynasty"
            ),
            correctIndex = 0,
            explanationAr = "رمسيس الثاني هو ثالث ملوك الأسرة التاسعة عشرة في عصر الدولة الحديثة، وابن الملك سيتي الأول.",
            explanationEn = "Rameses II was the third pharaoh of the 19th Dynasty during the New Kingdom, succeeding his father Seti I."
        ),
        PharaonicQuizQuestion(
            id = "q_hieroglyph_gardiner",
            categoryAr = "اللغة المصرية القديمة",
            categoryEn = "Ancient Language",
            questionAr = "ماذا يرمز رمز «العنخ» (☥) في الكتابة الهيروغليفية؟",
            questionEn = "What does the Ankh (☥) hieroglyph symbolize in ancient Egyptian culture?",
            optionsAr = listOf(
                "الحياة والخلود",
                "الحرب والنصر",
                "الفيضان فقط",
                "الذهب الملكي"
            ),
            optionsEn = listOf(
                "Life and Eternal Vitality",
                "War and Conquest",
                "Annual Flood Only",
                "Royal Gold Reserves"
            ),
            correctIndex = 0,
            explanationAr = "العنخ هو مفتاح الحياة، ويظهر في أيدي الملوك والآلهة رمزاً للنفس والحياة المتجددة.",
            explanationEn = "The Ankh ('Key of Life') represents breath, vitality, and eternal life in royal iconography."
        ),
        PharaonicQuizQuestion(
            id = "q_scarab_symbol",
            categoryAr = "الرموز والأختام",
            categoryEn = "Sacred Symbols",
            questionAr = "بماذا ارتبط «الجعران المقدس» (خبري) في الفكر المصري القديم؟",
            questionEn = "What cosmic concept was symbolized by the Sacred Scarab (Khepri)?",
            optionsAr = listOf(
                "شروق الشمس والتجدد والبعث",
                "رسم الخرائط البحرية",
                "قياس ارتفاع الأهرامات",
                "تجارة التوابل"
            ),
            optionsEn = listOf(
                "Sunrise, Renewal, and Rebirth",
                "Maritime Navigation",
                "Measuring Pyramid Angles",
                "Spice Trade Routes"
            ),
            correctIndex = 0,
            explanationAr = "ارتبط خبري بدفع قرص الشمس في السماء صباحاً وبالتجدد والحماية، فكان من أشهر التمائم الملكية.",
            explanationEn = "Khepri represented the rising sun rolling across the sky, making the scarab a cherished emblem of renewal and protection."
        )
    )

    fun royalRankTitle(score: Int, total: Int, isArabic: Boolean): String {
        val ratio = if (total > 0) score.toFloat() / total.toFloat() else 0f
        return when {
            ratio >= 0.85f -> if (isArabic) "👑 حارس أسرار رمسيس العظيم" else "👑 Guardian of Ramses' Secrets"
            ratio >= 0.65f -> if (isArabic) "🏛️ مستشار المعبد الملكي" else "🏛️ Royal Temple Counselor"
            ratio >= 0.40f -> if (isArabic) "📜 كاهن البردي والخطوط" else "📜 Scribe of Sacred Papyri"
            else -> if (isArabic) "🌅 مستكشف وادي الملوك" else "🌅 Explorer of the Valley of Kings"
        }
    }

    fun parseGeminiQuestionsJson(rawJson: String): List<PharaonicQuizQuestion> {
        val cleaned = rawJson.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val arrayStart = cleaned.indexOf('[')
        val arrayEnd = cleaned.lastIndexOf(']')
        if (arrayStart < 0 || arrayEnd <= arrayStart) return emptyList()
        val slice = cleaned.substring(arrayStart, arrayEnd + 1)
        val arr = JSONArray(slice)
        val parsed = mutableListOf<PharaonicQuizQuestion>()
        for (i in 0 until arr.length()) {
            val obj: JSONObject = arr.optJSONObject(i) ?: continue
            val qAr = obj.optString("questionAr").trim()
            val qEn = obj.optString("questionEn").trim().ifBlank { qAr }
            val optsArArr = obj.optJSONArray("optionsAr") ?: continue
            val optsEnArr = obj.optJSONArray("optionsEn") ?: optsArArr
            if (optsArArr.length() < 4 || qAr.isBlank()) continue
            val optsAr = (0 until 4).map { idx -> optsArArr.optString(idx, "").trim() }
            val optsEn = (0 until 4).map { idx -> optsEnArr.optString(idx, optsAr[idx]).trim().ifBlank { optsAr[idx] } }
            if (optsAr.any { it.isBlank() }) continue
            val correctIdx = obj.optInt("correctIndex", 0).coerceIn(0, 3)
            parsed += PharaonicQuizQuestion(
                id = "ai_q_${System.currentTimeMillis()}_$i",
                categoryAr = obj.optString("categoryAr", "تحدي الذكاء الملكي").ifBlank { "تحدي الذكاء الملكي" },
                categoryEn = obj.optString("categoryEn", "AI Royal Challenge").ifBlank { "AI Royal Challenge" },
                questionAr = qAr,
                questionEn = qEn,
                optionsAr = optsAr,
                optionsEn = optsEn,
                correctIndex = correctIdx,
                explanationAr = obj.optString("explanationAr", "معلومة موثقة من سجلات الحضارة المصرية.").ifBlank { "معلومة موثقة من سجلات الحضارة المصرية." },
                explanationEn = obj.optString("explanationEn", "Verified from ancient Egyptian historical records.").ifBlank { "Verified from ancient Egyptian historical records." }
            )
        }
        return parsed
    }
}
