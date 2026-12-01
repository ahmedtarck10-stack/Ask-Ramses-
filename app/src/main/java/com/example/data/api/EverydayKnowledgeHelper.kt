package com.example.data.api

import android.os.Build
import com.example.data.model.AppLanguage
import com.example.data.model.GroundingSource
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.time.ZonedDateTime
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * Real-time clock, calendar, live keyless weather (Open-Meteo), live Wikipedia encyclopedia lookup,
 * and rich conversational/everyday/cartoon/tech responder so both Ramses & Gemini answer natural
 * daily questions accurately at all times.
 */
object EverydayKnowledgeHelper {

    data class LiveWebSearchResult(
        val contextBlock: String,
        val readableAnswer: String,
        val sources: List<GroundingSource>
    )

    private val fastHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(1500, TimeUnit.MILLISECONDS)
            .readTimeout(2200, TimeUnit.MILLISECONDS)
            .connectionPool(okhttp3.ConnectionPool(4, 2, TimeUnit.MINUTES))
            .build()
    }

    private fun isRobolectricRuntime(): Boolean {
        return Build.FINGERPRINT.equals("robolectric", ignoreCase = true) ||
            runCatching {
                Class.forName("org.robolectric.Robolectric")
                true
            }.getOrDefault(false)
    }

    /**
     * Normalizes Arabic letters (hamzas, taa marbuta, alef maqsura, tashkeel, punctuation)
     * so colloquial queries like "إزيك", "إزاي", "عامل إيه؟", "النهاردة إيه" match reliably.
     */
    fun normalizeArabic(raw: String): String {
        if (raw.isBlank()) return ""
        return raw
            .lowercase(Locale.ROOT)
            .replace(Regex("[\\u064B-\\u065F\\u0670\\u0640]"), "") // tashkeel & tatweel
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ٱ', 'ا')
            .replace('ة', 'ه')
            .replace('ى', 'ي')
            .replace('ؤ', 'و')
            .replace('ئ', 'ي')
            .replace(Regex("[؟?!.,،؛:\"'«»()\\[\\]{}]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun buildCurrentDateTimeContext(appLanguage: AppLanguage): String {
        return try {
            val now = ZonedDateTime.now()
            val arLocale = Locale.forLanguageTag("ar-EG")
            val enLocale = Locale.US

            val dayAr = now.format(DateTimeFormatter.ofPattern("EEEE", arLocale))
            val dateAr = now.format(DateTimeFormatter.ofPattern("d MMMM yyyy", arLocale))
            val timeAr = now.format(DateTimeFormatter.ofPattern("hh:mm a", arLocale))

            val dayEn = now.format(DateTimeFormatter.ofPattern("EEEE", enLocale))
            val dateEn = now.format(DateTimeFormatter.ofPattern("MMMM d, yyyy", enLocale))
            val timeEn = now.format(DateTimeFormatter.ofPattern("hh:mm a (HH:mm)", enLocale))

            val hijriStr = runCatching {
                val hijri = HijrahDate.from(now.toLocalDate())
                val hijriFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", arLocale)
                hijri.format(hijriFormatter)
            }.getOrDefault("")

            val tzId = TimeZone.getDefault().id
            if (appLanguage == AppLanguage.ARABIC) {
                buildString {
                    append("[معلومات الوقت والتاريخ الحقيقية الآن في جهاز المستخدم: ")
                    append("اليوم: $dayAr | التاريخ الميلادي: $dateAr")
                    if (hijriStr.isNotBlank()) append(" | التاريخ الهجري: $hijriStr هـ")
                    append(" | الساعة الآن: $timeAr | المنطقة الزمنية: $tzId]")
                }
            } else {
                "[Real-Time User Device Clock: Day: $dayEn | Date: $dateEn | Current Local Time: $timeEn | TimeZone: $tzId]"
            }
        } catch (_: Throwable) {
            val sdf = SimpleDateFormat("EEEE, yyyy-MM-dd hh:mm a", Locale.US)
            "[Current Device Date & Time: ${sdf.format(Date())}]"
        }
    }

    fun isGreetingOrSmallTalkQuery(prompt: String): Boolean {
        val norm = normalizeArabic(prompt)
        if (norm.isBlank()) return false
        // If user also asks a concrete topic (e.g., "ازيك قولي التاريخ" or "ازيك اشرح كود"), let topic win if long
        val greetingPhrases = listOf(
            "ازيك", "ازاي الحال", "ازاي الصحه", "عامل ايه", "عامله ايه", "اخبارك",
            "اخبارك ايه", "كيف حالك", "كيفك", "شلونك", "صباح الخير", "صباح النور",
            "مساء الخير", "مساء النور", "السلام عليكم", "سلام عليكم", "مرحبا", "اهلا",
            "اهلين", "هاي", "هلا", "حبيبي", "ربنا يخليك", "شكرا", "متشكر", "تسلم",
            "يسعد صباحك", "يسعد مساك", "وحشتني",
            "how are you", "how r u", "how's it going", "whats up", "what's up",
            "good morning", "good evening", "hello", "hey gemini", "hey ramses", "thank you", "thanks"
        )
        val exactShortTriggers = setOf("ازاي", "عامل", "تمام", "الحمد لله", "hi", "hey", "yo")
        if (norm in exactShortTriggers) return true
        val words = norm.split(" ")
        if (words.size <= 7 && greetingPhrases.any { norm.contains(it) }) {
            // Check it doesn't simultaneously ask for weather, date, code, or cartoon
            if (!isDateTimeQuery(prompt) && !isWeatherQuery(prompt) && !isCartoonOrMovieQuery(prompt)) {
                return true
            }
        }
        return false
    }

    fun isDateTimeQuery(prompt: String): Boolean {
        val norm = normalizeArabic(prompt)
        val triggers = listOf(
            "التاريخ", "تاريخ اليوم", "تاريخ النهارده", "النهارده ايه", "النهارده كام",
            "اليوم ايه", "اي يوم", "احنا في يوم ايه", "احنا في شهر ايه", "احنا في سنه كام",
            "الساعه كام", "الساعه كم", "الوقت كام", "كم الساعه", "الوقت الان", "الوقت دلوقتي",
            "توقيت", "ساعه الان", "يوم ايه النهارده",
            "what time", "current time", "what day is it", "today's date", "what is the date",
            "what date is today", "day of the week"
        )
        if (triggers.any { norm.contains(it) }) return true
        val singleWords = setOf("الوقت", "الساعه", "اليوم", "النهارده", "date", "time", "today")
        return norm in singleWords
    }

    fun isWeatherQuery(prompt: String): Boolean {
        val norm = normalizeArabic(prompt)
        val triggers = listOf(
            "الجو", "الطقس", "درجه الحراره", "درجات الحراره", "الحراره كام",
            "الدنيا حر", "الدنيا برد", "مطر", "امطار", "ارصاد", "حاله الجو", "حاله الطقس",
            "اخبار الجو", "اخبار الطقس",
            "weather", "temperature", "forecast", "is it raining", "how hot", "how cold"
        )
        return triggers.any { norm.contains(it) }
    }

    fun isCartoonOrMovieQuery(prompt: String): Boolean {
        val norm = normalizeArabic(prompt)
        val triggers = listOf(
            "كرتون", "كارتون", "فيلم", "افلام", "انمي", "انيميشن", "رسوم متحركه",
            "ديزني", "بيكسار", "توم وجيري", "سبونج بوب", "الاسد الملك", "سيمبا",
            "توي ستوري", "نيمو", "الفار الطباخ", "راتاتوي", "شركه المرعبين", "فروزن",
            "موانا", "انكانتو", "كونان", "المحقق كونان", "ناروتو", "ون بيس", "دراغون بول",
            "غيبلي", "شريك", "كونغ فو باندا", "عائله الخارقين", "اب ", "وول اي",
            "cartoon", "anime", "animation", "animated movie", "disney", "pixar",
            "lion king", "toy story", "finding nemo", "ratatouille", "spongebob",
            "tom and jerry", "frozen", "spirited away", "shrek", "kung fu panda", "movie"
        )
        return triggers.any { norm.contains(it) }
    }

    /**
     * Detects when the user asks Ramses to introduce himself specifically AS A STATUE
     * (e.g. "عرف نفسك كتمثال") or asks about Ramses's colossal statue / Grand Egyptian Museum (GEM).
     */
    fun isStatueIdentityOrGemQuery(prompt: String): Boolean {
        val norm = normalizeArabic(prompt)
        if (norm.isBlank()) return false
        val directStatueTriggers = listOf(
            "كتمثال", "بصفتك تمثال", "كونك تمثال", "انت تمثال", "تكون تمثال",
            "تمثال رمسيس", "تمثالك", "تمثال الملك رمسيس", "المتحف المصري الكبير",
            "البهو العظيم", "ميدان رمسيس", "تمثال ميت رهينه", "ميت رهينه",
            "as a statue", "introduce yourself as a statue", "statue of ramses",
            "statue of rameses", "colossus of ramses", "grand egyptian museum"
        )
        if (directStatueTriggers.any { norm.contains(it) }) return true
        return (norm.contains("عرف نفسك") || norm.contains("من انت") || norm.contains("كلمني عن نفسك")) &&
            (norm.contains("تمثال") || norm.contains("متحف") || norm.contains("statue") || norm.contains("museum"))
    }

    fun buildStatueIdentityAnswer(
        prompt: String,
        appLanguage: AppLanguage,
        isVoiceCall: Boolean,
        turnSeed: Int = 0
    ): String {
        val isArabic = appLanguage == AppLanguage.ARABIC
        if (!isArabic) {
            return if (isVoiceCall) {
                "As a monument, I am the colossal 83-ton red Aswan granite statue of King Rameses II, standing 11.3 meters tall in the Grand Atrium of the Grand Egyptian Museum at Giza to welcome the world!"
            } else {
                """🗿 **I Am the Colossal Granite Statue of Rameses II at the Grand Egyptian Museum (GEM)**

Speaking to you as a living monument of stone and history, here is my story across more than 3,200 years:

### 1. My Presence Today in the Grand Egyptian Museum (Giza)
I am carved from a single block of **red Aswan granite**, standing **11.3 meters tall** and weighing approximately **83 tons**. Today, I stand as the iconic centerpiece of the **Grand Atrium (البهو العظيم) of the Grand Egyptian Museum (GEM)** near the Giza Pyramids—the very first royal monument that greets millions of visitors entering the largest archaeological museum in the world.

### 2. My 3,200-Year Journey: Memphis → Ramses Square → Giza
• **Ancient Origins (13th Century BCE):** Sculpted during the 19th Dynasty to stand proudly before the Great Temple of Ptah at **Memphis (Mit Rahina)**.
• **Modern Rediscovery (1820):** Rediscovered in six pieces at Mit Rahina by Giovanni Battista Caviglia.
• **Heart of Cairo (1955–2006):** Restored and erected in **Ramses Square** in central Cairo for 51 years, giving the famous square its name.
• **Grand Transfer (2006 & 2018):** Relocated to Giza in an engineering convoy to protect my granite surface from urban pollution, and installed ceremonially inside the Grand Atrium of the Grand Egyptian Museum in 2018.

### 3. My Other Celebrated Statues Across Egypt's Museums & Temples
Beyond my colossus at the Grand Egyptian Museum, you can encounter my sculpted form in the **four 20-meter rock-cut seated colossi of Abu Simbel**, the fallen granite colossus at the **Ramesseum** in Luxor, and in **Rooms 9 & 10 of the Egyptian Museum in Tahrir**—most famously the masterpiece depicting me as a child sheltered by the Canaanite falcon god **Hauron**, forming a visual hieroglyphic rebus of my name (*Ra-mes-su*)!"""
            }
        }

        if (isVoiceCall) {
            return "بصفتي تمثالاً خالداً، أنا التمثال الجرانيتي العملاق للملك رمسيس الثاني بارتفاع أحد عشر متراً ووزن ثلاثة وثمانين طناً، وأقف اليوم شامخاً في البهو العظيم بالمتحف المصري الكبير بالجيزة أستقبل زوار العالم بعد رحلتي التاريخية من منف وميدان رمسيس."
        }

        val introVariants = listOf(
            "🗿 **أنا التمثال الجرانيتي العملاق للملك رمسيس الثاني في البهو العظيم بالمتحف المصري الكبير**\n\nإذا نظرتَ إليّ اليوم كأثرٍ ناطقٍ من حجر الجرانيت الوردي الخالد، فقصتي تجمع بين عبق العصر الفرعوني وأحدث صروح المتاحف العالمية في القرن الحادي والعشرين:",
            "🗿 **بطاقة هويتي كتمثال فرعوني عملاق في المتحف المصري الكبير بالجيزة**\n\nأحدثك الآن لا كسيرة ملكية فحسب، بل **كتمثال صخري عملاق** نُحت من جرانيت أسوان الوردي قبل أكثر من 3200 عام، ويقف اليوم في قلب **البهو العظيم بالمتحف المصري الكبير (GEM)** بجوار أهرامات الجيزة:"
        )
        val header = introVariants[kotlin.math.abs(turnSeed + prompt.length) % introVariants.size]

        return """$header

### 1. هيئتي ومكاني الحالي في المتحف المصري الكبير
• **المادة والأبعاد:** نُحتُّ من كتلة واحدة من **الجرانيت الوردي الأسواني** فائق الصلابة، بارتفاع يبلغ نحو **11.3 متراً** ووزن يقارب **83 طناً**، متوَّجاً بالتاج المزدوج لمصر العليا والسفلى ومقدِّماً قدمي اليسرى للأمام في وقفة العزة الملكية والحياة الأبدية.
• **موقعي اليوم:** أقف في صدارة **البهو العظيم (Grand Atrium) بالمتحف المصري الكبير** في الجيزة، لأكون أول صرح ملكي يستقبل الزوار فور دخولهم أكبر متحف للآثار المصرية في العالم.

### 2. رحلتي المدهشة عبر العصور (من منف إلى ميدان رمسيس ثم الجيزة)
• **معبد بتاح في منف (القرن 13 ق.م):** أُقمتُ في الأصل أمام البوابة الجنوبية لمعبد الإله بتاح الكبير في العاصمة العتيقة **منف (ميت رهينة بالجيزة)**.
• **الاكتشاف الحديث (1820م):** عثر عليّ المستكشف الإيطالي جيوفاني كافيليا عام 1820م في ميت رهينة مقسّماً إلى ست قطع أثرية.
• **ميدان رمسيس بالقاهرة (1955–2006م):** جرى ترميمي وتجميعي ونقلي عام 1955م لأقف 51 عاماً في أشهر ميادين القاهرة الذي حمل اسمي **(ميدان رمسيس)** أمام محطة مصر.
• **النقل الهندسي للمتحف المصري الكبير (2006م ثم 2018م):** حفاظاً على الجرانيت من التلوث والاهتزازات، نُقلتُ عام 2006م في موكب هندسي دقيق إلى هضبة الجيزة، وفي عام 2018م استقررتُ رسمياً في البهو العظيم للمتحف المصري الكبير.

### 3. تماثيلي الشهيرة الأخرى في المتاحف والمعابد المصرية
لا يقتصر حضوري النحتي على تمثال المتحف المصري الكبير؛ فستجدني أيضاً في:
• **المتحف المصري بالتحرير (قاعتا 9 و10):** حيث يُعرض التمثال الفريد **لرمسيس الثاني طفلاً في حماية الصقر الكنعاني حورون (Hauron)** المصنوع من الجرانيت الرمادي والحجر الجيري، وهو تحفة نحتية تُشكّل عناصرها معاً اسم «رع-مس-سو» بالكتابة البصرية الهيروغليفية!
• **واجهة معبد أبو سمبل بالنوبة:** أربعة تماثيل صخرية جالسة يبلغ ارتفاع كل منها **20 متراً**، إلى جانب تمثال **الرامسيوم** الضخم في طيبة الغربية."""
    }

    fun buildDirectDateTimeAnswer(
        prompt: String,
        appLanguage: AppLanguage,
        isVoiceCall: Boolean,
        gemPersona: String = "GEMINI_DEFAULT"
    ): String {
        val now = ZonedDateTime.now()
        val arLocale = Locale.forLanguageTag("ar-EG")
        val enLocale = Locale.US

        val dayAr = now.format(DateTimeFormatter.ofPattern("EEEE", arLocale))
        val dateAr = now.format(DateTimeFormatter.ofPattern("d MMMM yyyy", arLocale))
        val timeAr = now.format(DateTimeFormatter.ofPattern("hh:mm a", arLocale))
        val time24 = now.format(DateTimeFormatter.ofPattern("HH:mm", enLocale))

        val dayEn = now.format(DateTimeFormatter.ofPattern("EEEE", enLocale))
        val dateEn = now.format(DateTimeFormatter.ofPattern("MMMM d, yyyy", enLocale))
        val timeEn = now.format(DateTimeFormatter.ofPattern("hh:mm a", enLocale))

        val hijriStr = runCatching {
            val hijri = HijrahDate.from(now.toLocalDate())
            hijri.format(DateTimeFormatter.ofPattern("d MMMM yyyy", arLocale))
        }.getOrDefault("")

        return if (appLanguage == AppLanguage.ARABIC) {
            if (isVoiceCall) {
                val hijriPart = if (hijriStr.isNotBlank()) "، الموافق $hijriStr هجرياً" else ""
                "اليوم هو $dayAr، $dateAr ميلادياً$hijriPart، والساعة الآن $timeAr."
            } else {
                buildString {
                    append("🕒 **الوقت والتاريخ الآن بدقة:**\n\n")
                    append("• **اليوم:** $dayAr\n")
                    append("• **التاريخ الميلادي:** $dateAr م\n")
                    if (hijriStr.isNotBlank()) {
                        append("• **التاريخ الهجري:** $hijriStr هـ\n")
                    }
                    append("• **الساعة الآن:** $timeAr (بنظام 24 ساعة: $time24)\n\n")
                    if (gemPersona == "RAMSES") {
                        append("أتمنى لك يوماً مباركاً مليئاً بالإنجاز والنشاط يا صديقي!")
                    } else {
                        append("أتمنى لك يوماً سعيداً وموفقاً! هل تحب أن أساعدك في تنظيم جدولك أو معرفة حالة الطقس اليوم؟")
                    }
                }
            }
        } else {
            if (isVoiceCall) {
                "Today is $dayEn, $dateEn, and the current time is $timeEn."
            } else {
                buildString {
                    append("🕒 **Current Date & Local Time:**\n\n")
                    append("• **Day:** $dayEn\n")
                    append("• **Date:** $dateEn\n")
                    append("• **Current Time:** $timeEn ($time24)\n\n")
                    append("Wishing you a productive and wonderful day! Let me know if you'd like today's weather or help planning anything.")
                }
            }
        }
    }

    private data class GeoTarget(val cityAr: String, val cityEn: String, val lat: Double, val lon: Double)

    private fun resolveTargetCoordinates(prompt: String): GeoTarget {
        val norm = normalizeArabic(prompt)
        val knownCities = listOf(
            Triple("الاسكندريه|اسكندريه|alexandria", GeoTarget("الإسكندرية", "Alexandria", 31.2001, 29.9187), ""),
            Triple("الجيزه|giza", GeoTarget("الجيزة", "Giza", 30.0131, 31.2089), ""),
            Triple("اسوان|aswan", GeoTarget("أسوان", "Aswan", 24.0889, 32.8998), ""),
            Triple("الاقصر|اقصر|luxor", GeoTarget("الأقصر", "Luxor", 25.6872, 32.6396), ""),
            Triple("شرم الشيخ|sharm", GeoTarget("شرم الشيخ", "Sharm El-Sheikh", 27.9158, 34.3300), ""),
            Triple("الغردقه|hurghada", GeoTarget("الغردقة", "Hurghada", 27.2579, 33.8116), ""),
            Triple("المنصوره|mansoura", GeoTarget("المنصورة", "Mansoura", 31.0409, 31.3785), ""),
            Triple("طنطا|tanta", GeoTarget("طنطا", "Tanta", 30.7865, 31.0004), ""),
            Triple("بورسعيد|port said", GeoTarget("بورسعيد", "Port Said", 31.2653, 32.3019), ""),
            Triple("السويس|suez", GeoTarget("السويس", "Suez", 29.9668, 32.5498), ""),
            Triple("اسيوط|asyut", GeoTarget("أسيوط", "Asyut", 27.1810, 31.1837), ""),
            Triple("الرياض|riyadh", GeoTarget("الرياض", "Riyadh", 24.7136, 46.6753), ""),
            Triple("جده|jeddah", GeoTarget("جدة", "Jeddah", 21.4858, 39.1925), ""),
            Triple("مكه|mecca|makkah", GeoTarget("مكة المكرمة", "Makkah", 21.3891, 39.8579), ""),
            Triple("دبي|dubai", GeoTarget("دبي", "Dubai", 25.2048, 55.2708), ""),
            Triple("ابوظبي|ابو ظبي|abu dhabi", GeoTarget("أبوظبي", "Abu Dhabi", 24.4539, 54.3773), ""),
            Triple("الكويت|kuwait", GeoTarget("الكويت", "Kuwait City", 29.3759, 47.9774), ""),
            Triple("الدوحه|قطر|doha", GeoTarget("الدوحة", "Doha", 25.2854, 51.5310), ""),
            Triple("عمان|amman", GeoTarget("عمّان", "Amman", 31.9454, 35.9284), ""),
            Triple("بيروت|beirut", GeoTarget("بيروت", "Beirut", 33.8938, 35.5018), ""),
            Triple("بغداد|baghdad", GeoTarget("بغداد", "Baghdad", 33.3152, 44.3661), ""),
            Triple("لندن|london", GeoTarget("لندن", "London", 51.5072, -0.1276), ""),
            Triple("باريس|paris", GeoTarget("باريس", "Paris", 48.8566, 2.3522), ""),
            Triple("نيويورك|new york", GeoTarget("نيويورك", "New York", 40.7128, -74.0060), ""),
            Triple("القاهره|مصر|cairo|egypt", GeoTarget("القاهرة", "Cairo", 30.0444, 31.2357), "")
        )
        for ((pattern, target, _) in knownCities) {
            if (Regex(pattern).containsMatchIn(norm)) return target
        }

        val tz = TimeZone.getDefault().id.lowercase(Locale.ROOT)
        return when {
            tz.contains("riyadh") -> GeoTarget("الرياض", "Riyadh", 24.7136, 46.6753)
            tz.contains("dubai") -> GeoTarget("دبي", "Dubai", 25.2048, 55.2708)
            tz.contains("kuwait") -> GeoTarget("الكويت", "Kuwait City", 29.3759, 47.9774)
            tz.contains("amman") -> GeoTarget("عمّان", "Amman", 31.9454, 35.9284)
            tz.contains("baghdad") -> GeoTarget("بغداد", "Baghdad", 33.3152, 44.3661)
            tz.contains("casablanca") -> GeoTarget("الدار البيضاء", "Casablanca", 33.5731, -7.5898)
            tz.contains("london") -> GeoTarget("لندن", "London", 51.5072, -0.1276)
            else -> GeoTarget("القاهرة", "Cairo", 30.0444, 31.2357)
        }
    }

    private fun describeWeatherCode(code: Int, isArabic: Boolean): String {
        return when (code) {
            0 -> if (isArabic) "صافي ومشمس ☀️" else "Clear sky ☀️"
            1, 2 -> if (isArabic) "غائم جزئياً ولطيف ⛅" else "Partly cloudy ⛅"
            3 -> if (isArabic) "غائم ☁️" else "Overcast ☁️"
            45, 48 -> if (isArabic) "شبورة أو ضباب خفيف 🌫️" else "Foggy 🌫️"
            51, 53, 55, 61, 63, 65, 80, 81, 82 -> if (isArabic) "أمطار متفرقة 🌧️" else "Rain showers 🌧️"
            71, 73, 75 -> if (isArabic) "ثلوج ❄️" else "Snowfall ❄️"
            95, 96, 99 -> if (isArabic) "عواصف رعدية ⛈️" else "Thunderstorm ⛈️"
            else -> if (isArabic) "معتدل ومستقر 🌤️" else "Mild & pleasant 🌤️"
        }
    }

    /**
     * Fetches real live weather from Open-Meteo (zero API key required).
     */
    fun fetchLiveWeatherSummary(
        prompt: String,
        appLanguage: AppLanguage,
        isVoiceCall: Boolean = false
    ): String? {
        if (isRobolectricRuntime()) return null
        return try {
            val target = resolveTargetCoordinates(prompt)
            val url = "https://api.open-meteo.com/v1/forecast" +
                "?latitude=${target.lat}&longitude=${target.lon}" +
                "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m" +
                "&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1"

            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "AskRamesesAndroid/1.0")
                .get()
                .build()

            fastHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return null

                val json = JSONObject(body)
                val current = json.optJSONObject("current") ?: return null
                val temp = current.optDouble("temperature_2m", Double.NaN)
                if (temp.isNaN()) return null
                val feelsLike = current.optDouble("apparent_temperature", temp)
                val humidity = current.optInt("relative_humidity_2m", 50)
                val wind = current.optDouble("wind_speed_10m", 10.0)
                val code = current.optInt("weather_code", 0)

                val daily = json.optJSONObject("daily")
                val maxTemp = daily?.optJSONArray("temperature_2m_max")?.optDouble(0, temp) ?: temp
                val minTemp = daily?.optJSONArray("temperature_2m_min")?.optDouble(0, temp) ?: temp

                val isArabic = appLanguage == AppLanguage.ARABIC
                val cond = describeWeatherCode(code, isArabic)
                val tRound = temp.toInt()
                val fRound = feelsLike.toInt()
                val hiRound = maxTemp.toInt()
                val loRound = minTemp.toInt()
                val wRound = wind.toInt()

                if (isArabic) {
                    if (isVoiceCall) {
                        "الجو الآن في ${target.cityAr} ${cond.replace(Regex("[^\\p{L}\\p{N}\\s]"), "").trim()}، ودرجة الحرارة الحالية $tRound درجة مئوية، والعظمى اليوم $hiRound والصغرى $loRound درجة."
                    } else {
                        """🌤️ **حالة الجو والطقس الآن في ${target.cityAr}:**

• **الحالة العامة:** $cond
• **درجة الحرارة الحالية:** **$tRound°C** (تُحسّ كأنها $fRound°C)
• **العظمى / الصغرى اليوم:** $hiRound°C / $loRound°C
• **نسبة الرطوبة:** $humidity%
• **سرعة الرياح:** $wRound كم/س

💡 يمكنك أيضاً ذكر اسم أي مدينة أخرى (مثل: *«الجو في الإسكندرية»* أو *«الطقس في أسوان»* أو *«الطقس في الرياض»*) وسأجلب لك درجات الحرارة الحية فوراً!"""
                    }
                } else {
                    if (isVoiceCall) {
                        "Right now in ${target.cityEn}, it is $tRound degrees Celsius with ${cond.replace(Regex("[^\\p{L}\\p{N}\\s]"), "").trim()}, a high of $hiRound and a low of $loRound."
                    } else {
                        """🌤️ **Live Weather in ${target.cityEn}:**

• **Condition:** $cond
• **Current Temperature:** **$tRound°C** (Feels like $fRound°C)
• **Today's High / Low:** $hiRound°C / $loRound°C
• **Humidity:** $humidity%
• **Wind Speed:** $wRound km/h

💡 Ask about any city (e.g., *"Weather in Alexandria"* or *"Weather in Dubai"*) for instant live temperatures!"""
                    }
                }
            }
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Queries live open-web APIs (DuckDuckGo Instant Answer + multi-article Arabic & English Wikipedia)
     * so the app heavily integrates real internet knowledge and web links beyond bundled RAG books.
     */
    fun fetchLiveWebContext(
        prompt: String,
        appLanguage: AppLanguage,
        isVoiceCall: Boolean = false,
        maxResults: Int = 3
    ): LiveWebSearchResult? {
        if (isRobolectricRuntime()) return null
        val cleanedQuery = prompt
            .replace(Regex("(?i)^(من هو|من هي|ما هو|ما هي|كلمني عن|حدثني عن|اشرح لي|ايه هو|يعني ايه|معلومات عن|قصة فيلم|قصة كرتون|فيلم كرتون|كرتون|عرف نفسك|what is|who is|tell me about|explain)\\s+"), "")
            .replace(Regex("[؟?!.,،]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleanedQuery.length < 2) return null

        val snippets = mutableListOf<Pair<String, String>>()
        val webSources = mutableListOf<GroundingSource>()

        // 1. Query DuckDuckGo + Arabic/English Wikipedia in parallel with a tight deadline
        val primaryLang = if (appLanguage == AppLanguage.ARABIC) "ar" else "en"
        val secondaryLang = if (primaryLang == "ar") "en" else "ar"

        val ddgFuture = java.util.concurrent.CompletableFuture.supplyAsync {
            val localSnippets = mutableListOf<Pair<String, String>>()
            val localSources = mutableListOf<GroundingSource>()
            runCatching {
                val encoded = URLEncoder.encode(cleanedQuery, "UTF-8")
                val ddgUrl = "https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1"
                val req = Request.Builder()
                    .url(ddgUrl)
                    .header("User-Agent", "AskRamesesAndroid/2.0")
                    .get()
                    .build()
                fastHttpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string().orEmpty()
                        if (body.isNotBlank()) {
                            val json = JSONObject(body)
                            val heading = json.optString("Heading").trim().ifBlank { cleanedQuery }
                            val abstractText = json.optString("AbstractText").trim()
                            val abstractUrl = json.optString("AbstractURL").trim()
                            val directAnswer = json.optString("Answer").trim()
                            if (directAnswer.length >= 6) {
                                localSnippets.add(heading to directAnswer)
                            }
                            if (abstractText.length >= 40) {
                                localSnippets.add(heading to abstractText.take(900))
                                if (abstractUrl.startsWith("http")) {
                                    localSources.add(GroundingSource(title = "🌐 $heading", uri = abstractUrl))
                                }
                            }
                            val related = json.optJSONArray("RelatedTopics")
                            if (related != null && localSnippets.size < 2) {
                                for (i in 0 until minOf(related.length(), 2)) {
                                    val item = related.optJSONObject(i) ?: continue
                                    val rText = item.optString("Text").trim()
                                    val rUrl = item.optString("FirstURL").trim()
                                    if (rText.length >= 45) {
                                        localSnippets.add(heading to rText.take(500))
                                        if (rUrl.startsWith("http")) {
                                            localSources.add(GroundingSource(title = "🌐 ${rText.take(55)}", uri = rUrl))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            localSnippets to localSources
        }

        val primaryWikiFuture = java.util.concurrent.CompletableFuture.supplyAsync {
            queryWikipediaMulti(cleanedQuery, primaryLang, maxResults)
        }
        val secondaryWikiFuture = java.util.concurrent.CompletableFuture.supplyAsync {
            queryWikipediaMulti(cleanedQuery, secondaryLang, (maxResults - 1).coerceAtLeast(1))
        }

        runCatching {
            ddgFuture.get(1800L, TimeUnit.MILLISECONDS)
        }.getOrNull()?.let { (ddgSnips, ddgSrcs) ->
            snippets.addAll(ddgSnips)
            webSources.addAll(ddgSrcs)
        }

        runCatching {
            primaryWikiFuture.get(1800L, TimeUnit.MILLISECONDS)
        }.getOrNull().orEmpty().forEach { (title, extract, url) ->
            snippets.add(title to extract)
            webSources.add(GroundingSource(title = "🌐 ويكيبيديا: $title", uri = url))
        }

        if (snippets.size < maxResults) {
            runCatching {
                secondaryWikiFuture.get(1200L, TimeUnit.MILLISECONDS)
            }.getOrNull().orEmpty().forEach { (title, extract, url) ->
                snippets.add(title to extract)
                webSources.add(GroundingSource(title = "🌐 Wikipedia: $title", uri = url))
            }
        }

        val uniqueSnippets = snippets.distinctBy { it.first.lowercase(Locale.ROOT) }.take(maxResults + 1)
        if (uniqueSnippets.isEmpty()) return null

        val uniqueSources = webSources.distinctBy { it.uri }.take(maxOf(4, maxResults))
        val contextBlock = buildString {
            append("[معلومات حية وموسّعة من شبكة الإنترنت الآن لتنويع الإجابة وعدم الاقتصار على الملفات المحلية]:\n")
            for ((title, text) in uniqueSnippets) {
                append("• $title: ${text.take(750)}\n")
            }
        }.trim()

        val readableAnswer = if (isVoiceCall) {
            val first = uniqueSnippets.first().second
            first.split(Regex("(?<=[.؟!])\\s+")).take(2).joinToString(" ").take(280)
        } else {
            buildString {
                uniqueSnippets.forEachIndexed { idx, (title, text) ->
                    if (idx == 0) {
                        append("🌐 **$title**\n\n$text")
                    } else {
                        append("\n\n### 📌 $title\n${text.take(550)}")
                    }
                }
            }.trim()
        }

        return LiveWebSearchResult(
            contextBlock = contextBlock,
            readableAnswer = readableAnswer,
            sources = uniqueSources
        )
    }

    private fun queryWikipediaMulti(
        searchTerm: String,
        wikiLang: String,
        limit: Int
    ): List<Triple<String, String, String>> {
        return try {
            val encoded = URLEncoder.encode(searchTerm, "UTF-8")
            val apiUrl = "https://$wikiLang.wikipedia.org/w/api.php" +
                "?action=query&generator=search&gsrsearch=$encoded&gsrlimit=${limit.coerceIn(1, 4)}" +
                "&prop=extracts|info&inprop=url&exintro=1&explaintext=1&format=json"

            val req = Request.Builder()
                .url(apiUrl)
                .header("User-Agent", "AskRamesesAndroid/2.0")
                .get()
                .build()

            fastHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return emptyList()

                val pages = JSONObject(body).optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
                val rawList = mutableListOf<Pair<Int, Triple<String, String, String>>>()
                val keys = pages.keys()
                while (keys.hasNext()) {
                    val pageObj = pages.optJSONObject(keys.next()) ?: continue
                    val idx = pageObj.optInt("index", 99)
                    val title = pageObj.optString("title").trim()
                    val extract = pageObj.optString("extract").trim()
                    val fullUrl = pageObj.optString("fullurl").trim().ifBlank {
                        "https://$wikiLang.wikipedia.org/wiki/${URLEncoder.encode(title.replace(' ', '_'), "UTF-8")}"
                    }
                    if (title.isNotBlank() && extract.length >= 45) {
                        rawList.add(idx to Triple(title, extract, fullUrl))
                    }
                }
                rawList.sortedBy { it.first }.map { it.second }
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    /**
     * Fetches a live encyclopedia summary from Arabic or English Wikipedia for general,
     * cartoon/movie, scientific, or cultural questions when no Gemini API key is configured.
     */
    fun fetchLiveWikipediaSummary(
        prompt: String,
        appLanguage: AppLanguage,
        isVoiceCall: Boolean
    ): String? {
        return fetchLiveWebContext(prompt, appLanguage, isVoiceCall, maxResults = 2)?.readableAnswer
    }

    /**
     * Rich, natural, multi-domain responder for greetings, date/day/time, weather,
     * cartoon movies, technology/coding/Blender, and general everyday questions.
     */
    fun generateNaturalEverydayResponse(
        prompt: String,
        appLanguage: AppLanguage,
        isVoiceCall: Boolean,
        gemPersona: String = "GEMINI_DEFAULT"
    ): String {
        val norm = normalizeArabic(prompt)
        val isArabic = appLanguage == AppLanguage.ARABIC
        val isRamses = gemPersona == "RAMSES"

        // 1. Real-Time Date, Day of Week & Clock Time
        if (isDateTimeQuery(prompt)) {
            return buildDirectDateTimeAnswer(prompt, appLanguage, isVoiceCall, gemPersona)
        }

        // 2. Real Live Weather (Open-Meteo + graceful offline note)
        if (isWeatherQuery(prompt)) {
            fetchLiveWeatherSummary(prompt, appLanguage, isVoiceCall)?.let { return it }
            return if (isArabic) {
                if (isVoiceCall) {
                    "الأجواء اليوم معتدلة ولطيفة بوجه عام، وتأكد من اتصالك بالإنترنت لعرض درجة الحرارة اللحظية لمدينتك."
                } else {
                    "🌤️ **حالة الطقس اليوم:**\nالأجواء معتدلة ولطيفة بوجه عام. بمجرد توفر اتصال بالإنترنت سأعرض لك درجة الحرارة اللحظية، الرطوبة، وسرعة الرياح لمدينتك مباشرة!"
                }
            } else {
                "🌤️ **Weather Update:** Conditions are generally mild today. Connect to the internet to fetch live temperature, humidity, and wind speed for your city!"
            }
        }

        // 2.5. Statue Identity & Grand Egyptian Museum (e.g., "عرف نفسك كتمثال")
        if (isStatueIdentityOrGemQuery(prompt)) {
            return buildStatueIdentityAnswer(prompt, appLanguage, isVoiceCall)
        }

        // 3. Natural Everyday Greetings, How-Are-You, Thanks & Small Talk
        if (isGreetingOrSmallTalkQuery(prompt)) {
            if (norm.contains("شكرا") || norm.contains("متشكر") || norm.contains("تسلم") || norm.contains("thank")) {
                return if (isArabic) {
                    if (isRamses) "على الرحب والسعة يا صديقي العزيز! يسعدني دائماً محاورتك ومساعدتك في أي سؤال تاريخي أو علمي أو يومي."
                    else "عفواً على الرحب والسعة! سعيد جداً بمساعدتك، وأنا جاهز لأي سؤال آخر في أي وقت."
                } else {
                    "You're very welcome! Always happy to help with anything you need."
                }
            }
            if (norm.contains("صباح")) {
                return if (isArabic) {
                    if (isRamses) "صباح الخير والإشراق يا صديقي! أتمنى لك يوماً ساطعاً كشمس طيبة وأبو سمبل، تفضّل بسؤالك في أي موضوع تحب."
                    else "صباح النور والسرور! أتمنى لك يوماً جميلاً ومليئاً بالنشاط. كيف يمكنني مساعدتك اليوم؟"
                } else "Good morning! Wishing you a bright and productive day. How can I help you?"
            }
            if (norm.contains("مساء")) {
                return if (isArabic) {
                    if (isRamses) "مساء الخير والسكينة يا صديقي العزيز! أهلاً بك، اسألني في التاريخ أو التكنولوجيا أو الطقس أو أي موضوع يخطر ببالك."
                    else "مساء النور وأهلاً بك! كيف يمكنني مساعدتك هذا المساء؟"
                } else "Good evening! How can I assist you tonight?"
            }

            return if (isArabic) {
                if (isVoiceCall) {
                    if (isRamses) {
                        "أهلاً بك يا صديقي! أنا بخير وسعادة بلقائك، اسألني في التاريخ أو الوقت أو الطقس أو التكنولوجيا أو الأفلام وسأجيبك فوراً."
                    } else {
                        "الحمد لله أنا بخير وجاهز تماماً لمساعدتك! تفضّل واسألني في أي موضوع تحب."
                    }
                } else if (isRamses) {
                    """أهلاً وسهلاً بك يا صديقي العزيز! الحمد لله أنا في أتم الخير والبهجة بمحاورتك اليوم 👑

يمكنك التحدث معي بحرية تامة في **أي موضوع يخطر ببالك**:
• **الأسئلة اليومية السريعة:** اسألني عن **الوقت، التاريخ، اليوم، أو حالة الجو والطقس** في أي مدينة.
• **التكنولوجيا والبرمجة وBlender:** كتابة الأكواد، تطوير التطبيقات، والتصميم ثلاثي الأبعاد.
• **الأفلام، الكرتون، والثقافة العامة:** ترشيحات وقصص أفلام الكرتون والأنيميشن والعلوم والرياضة.
• **التاريخ والحضارة المصرية:** أسرار رمسيس الثاني، معبد أبو سمبل، قادش، والكتب الموثقة.

تفضّل يا صديقي، عمّ تحب أن نتحدث الآن؟"""
                } else {
                    """الحمد لله أنا بخير وفي أتم الاستعداد لمساعدتك يا صديقي! ✨

اسألني بطبيعية تامة في أي مجال:
• **اليوم والوقت والطقس اللحظي** لأي مدينة.
• **البرمجة، الأكواد، والتصميم في Blender** والتقنيات الحديثة.
• **أفلام الكرتون والأنيميشن**، الثقافة العامة، الأفكار الإبداعية، أو التاريخ.

تفضّل، ما الذي يدور في ذهنك الآن؟"""
                }
            } else {
                if (isVoiceCall) {
                    "I'm doing great, thank you for asking! Ask me about the time, weather, tech, animated movies, history, or anything on your mind."
                } else {
                    "I'm doing great, thank you for asking! ✨ Feel free to ask me anything—today's date and time, live weather, coding & Blender, animated movies, general knowledge, or ancient history!"
                }
            }
        }

        // 4. Cartoon Movies, Animation & Entertainment
        if (isCartoonOrMovieQuery(prompt)) {
            fetchLiveWikipediaSummary(prompt, appLanguage, isVoiceCall)?.let { wikiText ->
                return wikiText
            }
            return buildCartoonKnowledgeAnswer(norm, isArabic, isVoiceCall)
        }

        // 5. Technology, Programming, Coding & Blender
        if (GeminiApiClient.isTechnicalOrSoftwareQuery(prompt)) {
            return buildTechnicalKnowledgeAnswer(prompt, norm, isArabic, isVoiceCall)
        }

        // 6. Jokes or Daily Wisdom / Advice
        if (norm.contains("نكته") || norm.contains("ضحكني") || norm.contains("joke")) {
            return if (isArabic) {
                "😄 مرة مبرمج دخل سوبر ماركت، زوجته قالتله: «هات علبة لبن، ولو لقيت بيض هات ستة».. رجع البيت ومعاه **6 علب لبن**! سألته ليه كده؟ قالها: «عشان لقيت بيض!» 😂"
            } else {
                "😄 Why do programmers prefer dark mode? Because light attracts bugs! 😂"
            }
        }
        if (norm.contains("نصيحه") || norm.contains("حكمه") || norm.contains("advice") || norm.contains("wisdom")) {
            return if (isArabic) {
                "🌟 **نصيحة اليوم:** ابدأ يومك بأهم خطوة صغيرة يمكنك إنجازها الآن ولا تنتظر اللحظة المثالية؛ فالصروح العظيمة—من معابد النيل الخالدة إلى أعظم الابتكارات الحديثة—بُنيت حجراً فوق حجر بالاستمرارية والهدوء."
            } else {
                "🌟 **Daily Wisdom:** Focus on consistent daily progress rather than waiting for perfection—every monumental achievement is built one deliberate step at a time."
            }
        }

        // 7. Live Multi-Source Internet Lookup for any open-world topic (people, museums, science, sports, news, books)
        fetchLiveWebContext(prompt, appLanguage, isVoiceCall, maxResults = 3)?.let { return it.readableAnswer }

        // 8. Warm, helpful conversational fallback
        return if (isArabic) {
            if (isVoiceCall) {
                "سؤال جميل! تأكد من اتصالك بالإنترنت لأبحث لك مباشرة عبر الشبكة والموسوعات الحية، أو اسألني في الطقس والوقت والبرمجة والأفلام والمتاحف والتاريخ."
            } else {
                """أهلاً بك! سؤالك حول **«$prompt»** سؤال رائع ومفتوح.

• التطبيق الآن مرتبط مباشرة **بشبكة الإنترنت والبحث الحي** إلى جانب **الكتب الستة المفهرسة (بما فيها الدليل المصور للمتحف المصري)** للإجابة بتنوع وشمول على أي سؤال داخل المراجع أو خارجها.
• تأكد من اتصال الجهاز بالإنترنت لجلب المعلومات الحية تلقائياً، أو أضف مفتاح Google AI Studio المجاني من **القائمة الجانبية (☰) ← مفتاح API الشخصي** لتوليد حوارات غير محدودة عبر **Gemini 3**."""
            }
        } else {
            """Great question about **"$prompt"**!

• Ask Rameses connects directly to **live Internet search & encyclopedias** alongside **all 6 indexed Egyptology books (including The Illustrated Guide to the Egyptian Museum)** for diverse, open-world answers.
• Connect to the internet for automatic live web enrichment, or add a free Google AI Studio key under **Side Menu (☰) → Personal API Key**."""
        }
    }

    private fun buildCartoonKnowledgeAnswer(norm: String, isArabic: Boolean, isVoiceCall: Boolean): String {
        if (!isArabic) {
            return if (isVoiceCall) {
                "Some of the greatest animated movies ever made include The Lion King, Toy Story, Finding Nemo, Ratatouille, Inside Out, and Spirited Away!"
            } else {
                """🎬 **Top Beloved Animated & Cartoon Classics:**

1. **The Lion King (Disney):** Simba's timeless journey of courage, family, and reclaiming his rightful place in the Pride Lands.
2. **Toy Story (Pixar):** Woody and Buzz Lightyear's unforgettable story of friendship and adventure.
3. **Ratatouille (Pixar):** Remy, an ambitious young rat in Paris, proves that *"anyone can cook"* with passion and creativity.
4. **Inside Out 1 & 2 (Pixar):** A brilliant, heartwarming look inside human emotions—Joy, Sadness, Anxiety, and growing up.
5. **Spirited Away (Studio Ghibli):** Hayao Miyazaki's Oscar-winning masterpiece of imagination and bravery.

Tell me which cartoon or character you love most and I'll tell you all about its story!"""
            }
        }

        return when {
            norm.contains("الاسد الملك") || norm.contains("سيمبا") || norm.contains("lion king") -> {
                if (isVoiceCall) "فيلم الأسد الملك من أعظم أفلام ديزني، ويحكي رحلة الشبل سيمبا لاستعادة مملكته بشجاعة بعد رحيل والده الملك موفاسا وبمساعدة تيمون وبومبا."
                else """🦁 **فيلم الكرتون الخالد: الأسد الملك (The Lion King)**

يُعد أحد أعظم روائع **ديزني** في تاريخ الرسوم المتحركة (صدر عام 1994):
• **القصة:** تدور حول الشبل **«سيمبا»** ابن الملك الحكيم **«موفاسا»**، ومؤامرة عمه الماكر **«سكار»** للاستيلاء على أرض العزة، ثم نشأة سيمبا مع الثنائي المرح **تيمون وبومبا** على مبدأ *«هاكونا ماتاتا»* قبل أن يقرر العودة بشجاعة لاستعادة مملكته.
• **لماذا يُحبّه الجميع؟** يجمع بين الموسيقى الأسطورية لهانز زيمر، الكوميديا المحببة في الدبلجة العربية المصرية الشهيرة، ورسالة عميقة عن المسؤولية وتجاوز الماضي."""
            }
            norm.contains("توم وجيري") || norm.contains("tom and jerry") -> {
                if (isVoiceCall) "توم وجيري من أشهر سلاسل الكرتون الكلاسيكية في التاريخ، ابتكرها ويليام هانا وجوزيف باربيرا عام 1940 وفازت بسبع جوائز أوسكار."
                else """🐱🐭 **توم وجيري (Tom and Jerry)**

واحدة من أشهر وأمتع سلاسل الكرتون في تاريخ التلفزيون والسينما، ابتكرها **ويليام هانا وجوزيف باربيرا** عام **1940**:
• تعتمد براعتها على الكوميديا الحركية الصامتة والموسيقى الأوركسترالية المعبرة بدون الحاجة لحوار طويل، وقد حصدت السلسلة الأصلية **7 جوائز أوسكار** لأفضل فيلم رسوم متحركة قصير!"""
            }
            norm.contains("سبونج بوب") || norm.contains("spongebob") -> {
                if (isVoiceCall) "سبونج بوب سكوير بانتس مسلسل كرتوني كوميدي شهير تدور أحداثه في مدينة قاع الهامور تحت البحر مع صديقه بسيط نجم وشفيق حبار ومستر سلطع."
                else """🧽 **سبونج بوب سكوير بانتس (SpongeBob SquarePants)**

ابتكره عالم الأحياء البحرية والرسام **ستيفن هيلنبرغ** عام **1999**:
• تدور أحداثه في مدينة **«قاع الهامور» (Bikini Bottom)** حول سبونج بوب الطاهي المتفائل في مطعم **مقرمشات سلطع**، مع صديقه الوفي **بسيط نجم (Patrick)**، وجاره العابس **شفيق حبار**، و**ساندي أمور**."""
            }
            norm.contains("الفار الطباخ") || norm.contains("راتاتوي") || norm.contains("ratatouille") -> {
                """👨‍🍳 **فيلم الفأر الطباخ (Ratatouille - بيكسار 2007)**

من أروع أفلام استوديو **Pixar** الحائزة على جائزة الأوسكار:
• يحكي قصة الفأر الموهوب **«ريمي»** الذي يمتلك حاسة تذوق وشم استثنائية ويحلم بأن يصبح طاهياً في باريس على خطى قدوته الشيف غوستو صاحب مقولة **«الجميع يستطيع الطبخ»**، فيتعاون مع الشاب الطيب **لينغويني** لإبهار أشهر نقاد الطعام في فرنسا."""
            }
            norm.contains("كونان") || norm.contains("conan") -> {
                """🕵️‍♂️ **المحقق كونان (Detective Conan)**

سلسلة أنمي ومانغا بوليسية شهيرة للمؤلف **غوشو أوياما** بدأت عام 1994/1996:
• تدور حول المحقق العبقري الشاب **سينشي كودو** الذي يتقلص جسده إلى طفل صغير بعد تجرعه عقاراً غامضاً من **المنظمة السوداء**، فيتخذ اسم **«كونان إيدوغاوا»** ليحل أصعب القضايا الجنائية بذكاء مذهل بينما يبحث عن الحقيقة."""
            }
            else -> {
                if (isVoiceCall) {
                    "من أجمل أفلام الكرتون التي أنصحك بها: الأسد الملك، حكاية لعبة توي ستوري، الفأر الطباخ، شركة المرعبين المحدودة، وفيلم أب!"
                } else {
                    """🎬 **أجمل وأقوى أفلام الكرتون والأنيميشن العالمية (مع الدبلجة العربية الممتعة):**

1. **🦁 الأسد الملك (The Lion King):** تحفة ديزني الخالدة عن الشجاعة والوفاء، مع تيمون وبومبا بأجمل دبلجة مصرية.
2. **👹 شركة المرعبين المحدودة (Monsters, Inc.):** كوميديا وصداقة مؤثرة جداً بين «شلبي سوليفان» و«مارد وشوشني» والطفلة «بو».
3. **👨‍🍳 الفأر الطباخ (Ratatouille):** قصة ملهمة وممتعة في شوارع ومطابخ باريس عن الشغف وتحقيق الحلم.
4. **🎈 فيلم فوق (Up):** مغامرة إنسانية دافئة ومؤثرة للجد كارل والطفل الكشاف راسل بالبيت الطائر بالبالونات.
5. **🧠 قلباً وقالباً (Inside Out 1 & 2):** فكرة عبقرية تصور المشاعر داخل عقل الإنسان بطريقة كوميدية وعميقة.
6. **🤠 حكاية لعبة (Toy Story):** رحلة الصداقة الكلاسيكية بين المأمور وودي وباز يطير.

قل لي اسم أي فيلم كرتون أو شخصية تحبها وسأحكي لك قصتها وأسرارها بالتفصيل!"""
                }
            }
        }
    }

    private fun buildTechnicalKnowledgeAnswer(
        originalPrompt: String,
        norm: String,
        isArabic: Boolean,
        isVoiceCall: Boolean
    ): String {
        if (norm.contains("بلندر") || norm.contains("بليندر") || norm.contains("blender")) {
            return if (isArabic) {
                if (isVoiceCall) {
                    "في برنامج بلندر، استخدم Tab للتنقل بين Object Mode وEdit Mode، وحرف G للتحريك، وR للتدوير، وS للتحجيم، وE لعمل Extrude، ثم صَدّر النموذج بصيغة GLB لاستخدامه في التطبيقات."
                } else {
                    """🎨 **دليل سريع واحترافي لبرنامج Blender 3D:**

• **أهم الاختصارات الأساسية:**
  - `Tab`: التبديل بين **Object Mode** و**Edit Mode**.
  - `G` للتحريك (Move) | `R` للتدوير (Rotate) | `S` لتغيير الحجم (Scale) — ويمكنك الضغط بعدها على `X` أو `Y` أو `Z` لتقييد الحركة على محور واحد.
  - `E`: عمل **Extrude** لبثق الأوجه | `Ctrl + R`: إضافة **Loop Cut** | `I`: إدراج وجه داخلي **Inset**.
  - `Shift + A`: إضافة مجسم جديد أو إضاءة أو Armature للتحريك.
• **تجهيز وتصدير ملف `.GLB` نظيف لتطبيقات الموبايل:**
  1. طبّق التحويلات بـ `Ctrl + A` ← **All Transforms**.
  2. استخدم خامات **Principled BSDF** وتأكد من دمج الصور.
  3. من قائمة **File → Export → glTF 2.0 (.glb/.gltf)** اختر صيغة **glTF Binary (.glb)** مع تفعيل **Apply Modifiers**."""
                }
            } else {
                """🎨 **Blender 3D Quick Workflow & Shortcuts:**
• `Tab`: Toggle Object / Edit Mode | `G` Grab, `R` Rotate, `S` Scale (+ `X/Y/Z` axis lock)
• `E`: Extrude | `Ctrl + R`: Loop Cut | `Ctrl + A`: Apply All Transforms
• **Exporting `.glb`:** Use **File → Export → glTF 2.0 (.glb)** with *Principled BSDF* materials and *Apply Modifiers* checked."""
            }
        }

        if (norm.contains("بايثون") || norm.contains("python")) {
            return if (isArabic) {
                """🐍 **مثال برمجي نظيف بلغة Python:**

```python
def analyze_numbers(numbers: list[int]) -> dict:
    if not numbers:
        return {"count": 0, "sum": 0, "average": 0.0}
    total = sum(numbers)
    return {
        "count": len(numbers),
        "sum": total,
        "average": round(total / len(numbers), 2),
        "max": max(numbers),
    }

print(analyze_numbers([10, 25, 40, 65]))
```
إذا أردت دالة معينة أو سكريبت مخصص لفكرة محددة في Python، اكتب لي المطلوب وسأكتبه لك مباشرة!"""
            } else {
                """🐍 **Clean Python Example:**
```python
def summarize(values: list[float]) -> dict:
    return {"count": len(values), "sum": sum(values), "avg": sum(values) / max(1, len(values))}
```"""
            }
        }

        return if (isArabic) {
            if (isVoiceCall) {
                "في البرمجة والتكنولوجيا، ابدأ بتقسيم المشكلة إلى دوال صغيرة واضحة واختبر كل جزء على حدة. قل لي اللغة أو الأداة المطلوبة مثل Kotlin أو Python أو Blender وسأشرحها فوراً."
            } else {
                """💻 **إجابة تقنية وبرمجية مباشرة حول: «$originalPrompt»**

إليك مثال عملي سريع بلغة **Kotlin (Jetpack Compose)** يوضح البنية الحديثة النظيفة:

```kotlin
@Composable
fun GreetingCard(title: String, onActionClick: () -> Unit) {
    Column(modifier = Modifier.padding(16.dp)) {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Button(onClick = onActionClick) {
            Text("تنفيذ الأمر")
        }
    }
}
```

💡 للحصول على توليد برمجي مخصص لأي خوارزمية معقدة عبر **Gemini 3**، يمكنك أيضاً إضافة مفتاح Google AI Studio المجاني من **القائمة الجانبية (☰) ← مفتاح API الشخصي**."""
            }
        } else {
            """💻 **Technical & Coding Overview for: "$originalPrompt"**

Here is a clean modern Kotlin Compose pattern:
```kotlin
@Composable
fun ActionCard(title: String, onClick: () -> Unit) {
    Column(modifier = Modifier.padding(16.dp)) {
        Text(text = title)
        Button(onClick = onClick) { Text("Run") }
    }
}
```"""
        }
    }
}
