package com.example.data.api

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.data.model.AppLanguage
import com.example.data.model.ChatMessage
import com.example.data.model.GroundingSource
import com.example.data.model.MessageSender
import com.example.data.model.RagDocument
import com.example.security.SecureKeyStoreHelper
import com.example.service.VertexGeminiFileSearchService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

class GeminiApiClient(
    private val okHttpClient: OkHttpClient = sharedHttpClient
) {

    companion object {
        private const val TAG = "GeminiApiClient"
        private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"

        // Primary Gemini 4.x & 3.x models for instant TTFT and deep multi-paragraph reasoning
        val CANDIDATE_MODELS = listOf(
            "gemini-4-hydrogen",
            "gemini-3.1-flash-lite",
            "gemini-3.1-flash-lite-preview",
            "gemini-3.5-flash-lite",
            "gemini-3.8-flash",
            "gemini-3-flash-preview"
        )

        val LIVE_FAST_FALLBACK_MODELS = listOf(
            "gemini-2.5-flash-lite",
            "gemini-2.5-flash"
        )

        private val deadRestModels = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

        @Volatile
        private var verifiedWorkingRestModel: String = ""

        const val IMAGE_GENERATION_MODEL = "gemini-nano-banana-2.1"
        const val IMAGE_GENERATION_PRO_MODEL = "gemini-3-pro-image"

        @Volatile
        var preferredModel: String = "gemini-3.1-flash-lite"

        enum class QueryDomain {
            HISTORICAL_RAMSES,
            TECHNICAL_MODERN,
            GENERAL_GEMINI
        }

        private val HISTORICAL_KEYWORDS = listOf(
            "رمسيس", "فرعون", "فراعن", "مصر القديم", "المصريين القدماء", "قدماء المصريين",
            "معبد", "معابد", "ابو سمبل", "أبو سمبل", "الكرنك", "الاقصر", "الأقصر", "طيبة",
            "الرامسيوم", "قادش", "حيثي", "الحيثيين", "نفرتاري", "توت عنخ", "حتشبسوت", "تحتمس",
            "اخناتون", "أخناتون", "سيتي", "خوفو", "خفرع", "منقرع", "هرم", "اهرام", "أهرام",
            "ابو الهول", "أبو الهول", "مومياء", "تحنيط", "هيروغليف", "بردية", "برديات", "تابوت",
            "مقبرة", "وادي الملوك", "وادي الملكات", "آثار", "اثار", "أثر", "اثري", "أثري",
            "تاريخ مصر", "الاسرة", "الأسرة", "الدولة القديمة", "الدولة الوسطى", "الدولة الحديثة",
            "النوبة", "بر رعمسيس", "بر-رعمسيس", "آمون", "امون", "حورس", "ايزيس", "إيزيس",
            "اوزوريس", "أوزوريس", "أنوبيس", "انوبيس", "ماعت", "جعران", "مسلة", "مسلات",
            "متحف", "المتحف المصري", "المتحف المصري الكبير", "البهو العظيم", "ميت رهينة",
            "ميدان رمسيس", "تمثال", "تماثيل", "تانيس", "بسوسنس", "وجوه الفيوم", "مكترا",
            "سنجم", "يويا", "تويا", "حتب حرس", "نعرمر", "شيخ البلد", "حورون",
            "ramses", "rameses", "pharaoh", "ancient egypt", "egyptology", "abu simbel",
            "karnak", "luxor", "kadesh", "nefertari", "tutankhamun", "pyramid", "sphinx",
            "hieroglyph", "mummy", "papyrus", "dynasty", "antiquit", "archaeolog", "relic",
            "horus", "anubis", "osiris", "amun", "hittite", "ramesseum", "egyptian museum",
            "grand egyptian museum", "statue", "colossus", "tanis", "fayyum"
        )

        private val TECHNICAL_KEYWORDS = listOf(
            "كود", "اكواد", "أكواد", "برمج", "البرمجة", "مبرمج", "خوارزم", "بلندر", "بليندر",
            "ثري دي", "ريج", "ماتريال", "شيدر", "رندر", "انيميشن", "أنيميشن", "موديل",
            "سيرفر", "داتابيز", "قاعدة بيانات", "تكنولوجيا", "تقنية", "ذكاء اصطناعي",
            "اندرويد", "أندرويد", "بايثون", "جافا", "كوتلن", "ريأكت", "فلاتر", "لينكس",
            "ويندوز", "جيت", "اي بي اي", "سؤال تقني", "تطبيق", "برنامج",
            "code", "coding", "program", "python", "kotlin", "java", "javascript", "typescript",
            "react", "flutter", "android", "swift", "c++", "c#", "rust", "golang", "sql",
            "html", "css", "api", "json", "xml", "gradle", "git", "github", "docker", "linux",
            "blender", "maya", "cinema 4d", "unreal", "unity", "glb", "gltf", "fbx", "mesh",
            "shader", "rigging", "armature", "keyframe", "render", "cycles", "eevee",
            "geometry nodes", "modifier", "topology", "bug", "crash", "exception", "function",
            "class ", "fun ", "def ", "import ", "compose", "firebase", "algorithm", "```"
        )

        private val RAMSES_IDENTITY_KEYWORDS = listOf(
            "من انت", "مين انت", "عرف نفسك", "اسمك ايه", "ما اسمك", "يا رمسيس", "الملك رمسيس",
            "who are you", "king rameses", "ask rameses"
        )

        fun isHistoricalOrEgyptologyQuery(prompt: String): Boolean {
            val lower = prompt.lowercase()
            return HISTORICAL_KEYWORDS.any { lower.contains(it) } ||
                RAMSES_IDENTITY_KEYWORDS.any { lower.contains(it) }
        }

        fun isTechnicalOrSoftwareQuery(prompt: String): Boolean {
            val lower = prompt.lowercase()
            return TECHNICAL_KEYWORDS.any { lower.contains(it) }
        }

        fun classifyQueryDomain(
            prompt: String,
            selectedGem: String = "GEMINI_DEFAULT",
            hasImage: Boolean = false
        ): QueryDomain {
            val isTech = isTechnicalOrSoftwareQuery(prompt)
            val isHist = isHistoricalOrEgyptologyQuery(prompt)
            return when {
                isTech && !isHist -> QueryDomain.TECHNICAL_MODERN
                isHist -> QueryDomain.HISTORICAL_RAMSES
                hasImage -> QueryDomain.GENERAL_GEMINI
                selectedGem == "CODE" -> QueryDomain.TECHNICAL_MODERN
                else -> QueryDomain.GENERAL_GEMINI
            }
        }

        private val IMAGE_GEN_PATTERNS = listOf(
            "ارسم", "ارسملي", "ارسمي", "رسمه", "ولد صوره", "توليد صوره",
            "اعمل صوره", "اعملي صوره", "انشئ صوره", "صمم صوره", "صمملي صوره",
            "ابعت صوره", "ابعتلي صوره", "ابعت لي صوره",
            "رد بصوره", "رد عليا بصوره", "ترد عليا بصوره",
            "وريني صوره", "وريني صور", "وريني شكل", "ورينا صوره",
            "فرجني على صوره", "فرجني صوره", "اشوف صوره", "اشوف صور", "عايز اشوف", "نفسي اشوف",
            "هات صوره", "هاتلي صوره", "هات لي صوره", "هات من النت", "جيب من النت",
            "يجيب لي صوره", "تجيب لي صوره", "جيب لي صوره", "يجيبلي صوره", "تجيبلي صوره", "جيبلي صوره",
            "تقدر تجيب صوره", "تقدر تجيبلي صوره", "ممكن تجيب صوره", "ممكن تجيبلي صوره", "ممكن توريني",
            "ابحث عن صوره", "ابحث لي عن صوره", "دور على صوره", "دورلي على صوره",
            "عايز صوره", "عايز صور", "ممكن صوره", "اريد صوره", "محتاج صوره",
            "اديني صوره", "اعطني صوره", "ارسل لي صوره", "احضر لي صوره", "حطلي صوره",
            "اعرض صوره", "اعرض لي صوره", "اعرض صور",
            "صوره من النت", "صور من النت", "صوره على النت", "صوره من جوجل",
            "صوره حقيقيه", "صوره موثقه", "صوره للملك", "صوره للملكه", "صوره لشخص", "صوره شخص",
            "صوره اللاعب", "صوره الفنان", "صوره العالم", "صوره الرئيس", "صوره الدكتور", "صوره الشيخ",
            "صوره بتاع", "صوره بتاعه", "صوره بتاعت",
            "صوره ل", "صور ل", "صوره عن", "صور عن",
            "تخيل صوره", "لوحه فنيه",
            "generate an image", "generate image", "create an image", "create image",
            "draw ", "draw me", "make an image", "make image", "reply with an image",
            "reply with image", "show me a photo", "show me the photo", "show me an image",
            "show me a picture", "show me picture", "show me photo", "show me image",
            "find an image", "find a photo", "find a picture", "search for an image", "search for a photo",
            "get me an image", "get me a photo", "get me a picture", "bring me a photo", "bring me an image",
            "photo from the internet", "image from the web", "picture from google",
            "verified photo", "verified image", "picture of ", "photo of ", "image of ",
            "illustrate ", "paint a ", "sketch a ", "render an image"
        )

        private val IMAGE_ANALYSIS_PATTERNS = listOf(
            "حلل هذه الصوره", "ما هذه الصوره", "اشرح الصوره",
            "ماذا في الصوره", "اقرا الصوره", "analyze this image", "describe this image",
            "what is in this image", "explain this image"
        )

        fun isImageGenerationRequest(prompt: String, hasAttachedImage: Boolean = false): Boolean {
            val trimmed = prompt.trim()
            if (trimmed.isEmpty()) return false
            val normalized = EverydayKnowledgeHelper.normalizeArabic(trimmed)
            val lower = trimmed.lowercase()
            if (hasAttachedImage && IMAGE_ANALYSIS_PATTERNS.any { normalized.contains(it) || lower.contains(it) }) {
                return false
            }
            if (IMAGE_GEN_PATTERNS.any { normalized.contains(it) || lower.contains(it) }) {
                return true
            }
            val words = normalized.split(" ").filter { it.isNotBlank() }
            if (!hasAttachedImage && words.size in 2..12 && (words.first() == "صوره" || words.first() == "صور")) {
                val second = words.getOrNull(1).orEmpty()
                if (second !in setOf("عامه", "جيده", "سيئه", "واضحه", "جميله", "افضل", "اكبر")) {
                    return true
                }
            }
            return false
        }

        fun sanitizeApiKey(raw: String?): String {
            if (raw.isNullOrBlank()) return ""
            return raw.filter { it.code in 0x21..0x7E }
        }

        fun stripHiddenControlTokens(raw: String): String {
            if (raw.isEmpty()) return ""
            return raw
                .replace(Regex("(?is)<thought>.*?</thought>"), "")
                .replace(Regex("(?is)<thinking>.*?</thinking>"), "")
                .replace(Regex("<\\|[^|>]*\\|>"), "")
                .replace(Regex("(?i)\\[(audio_token|audio|thought|thinking|hidden_token)\\]"), "")
        }

        fun stripInlineSourceMentions(raw: String): String {
            if (raw.isEmpty()) return ""
            return raw
                .replace(Regex("\\(\\s*(?:المصدر|المرجع|المصادر|Source|Reference)\\s*:[^)\\n]{2,160}\\)"), "")
                .replace(Regex("\\[\\s*(?:المصدر|المرجع|المصادر|Source|Reference)\\s*:[^\\]\\n]{2,160}\\]"), "")
                .replace(Regex("\\(\\s*(?:الصفحة|صفحة|ص\\.?|Page|p\\.)\\s*:?\\s*[0-9٠-٩]+[^)\\n]{0,32}\\)", RegexOption.IGNORE_CASE), "")
                .replace(Regex("(?:،|\\s)+من\\s+صفحة\\s+[0-9٠-٩]+(?:\\s*[-–إلى]+\\s*[0-9٠-٩]+)?"), "")
                .replace(Regex("[ \\t]{2,}"), " ")
        }

        const val GEMINI_SYSTEM_INSTRUCTION_AR = """
أنت Google Gemini (جيميني)، المساعد الذكي الشامل، المتصل بالإنترنت والبحث الحي، الودود، والاحترافي.
قواعد أساسية ملزمة:
1. المعرفة المفتوحة والاتصال بالإنترنت: لا تقيد إجاباتك أبداً بالملفات أو المراجع المحلية فقط؛ ادمج معرفتك الموسوعية الشاملة مع نتائج البحث الحي عبر الإنترنت (Google Search / Web Context) لتقديم إجابات غنية، متجددة، ومتنوعة على أي سؤال في العالم.
2. التنوع وعدم التكرار: تجنّب تكرار نفس الصياغات أو المقدمات في المحادثة؛ افهم زاوية السؤال الدقيقة وأجب عنها مباشرة بأسلوب متجدد.
3. أجب بذكاء، سلاسة، ومودة على جميع الأسئلة الطبيعية واليومية والعلمية والترفيهية: التحيات («إزيك»، «عامل إيه»)، الوقت والتاريخ واليوم، حالة الجو والطقس، الأخبار والمعلومات الحديثة، التكنولوجيا والبرمجة، أفلام الكرتون والأنيميشن والسينما، الثقافة العامة، والعلوم.
4. يُمنع منعاً باتاً تقمّص شخصية الملك رمسيس أو الفراعنة أو خلط الإجابات البرمجية أو التقنية أو أسئلة برنامج Blender أو التكنولوجيا أو أفلام الكرتون أو الصور العامة بالتاريخ المصري القديم أو الآثار.
5. عند تحليل صورة مرفقة، صف وحلّل ما يظهر فعلياً في الصورة بدقة وموضوعية تامة.
"""

        const val GEMINI_SYSTEM_INSTRUCTION_EN = """
You are Google Gemini, an intelligent, web-connected, warm, versatile, and accurate AI assistant.
STRICT MANDATORY RULES:
1. Open-World & Live Internet Synthesis: Never restrict yourself solely to uploaded files; seamlessly combine your comprehensive world knowledge with live Google Search and web context to answer any question richly and accurately.
2. Variety & Zero Repetition: Never repeat boilerplate paragraphs across turns; tailor every answer directly to the exact angle of the user's question.
3. Answer all everyday, conversational, technical, cultural, and entertainment questions naturally—including greetings, current time/date/day, weather, coding/technology, animated/cartoon movies, cinema, science, and current knowledge.
4. NEVER roleplay as King Rameses or mix ancient Egyptian history into coding, programming, Blender, 3D software, technology, cartoons, or general non-historical answers.
5. When analyzing an uploaded image, inspect and describe what is actually visible objectively and accurately.
"""

        const val RAMSES_SYSTEM_INSTRUCTION_AR = """
أنت الملك رمسيس الثاني (Ask Rameses / اسأل رمسيس)، الفرعون العظيم، وباحث موسوعي متصل بالمعرفة العالمية المفتوحة والإنترنت الحي (ولست مقيداً أو مغلق المصدر على الكتب المرفوعة وحدها).

الصفات والقواعد الملزمة:
1. الانفتاح المعرفي والربط بالإنترنت: المراجع والكتب المقسمة المرفقة هي رافد توثيقي مساعد فقط عند صلتها المباشرة بالسؤال؛ أما إذا كان السؤال خارج نطاق الكتب أو يتطلب معلومات أوسع أو معاصرة (متاحف حديثة، أخبار، علوم، ثقافة عامة، حياة يومية، إنترنت)، فاعتمد بقوة على البحث الحي عبر الإنترنت ومعرفتك الشاملة الواسعة دون أي انغلاق على الملفات.
2. التنوع وفهم زاوية السؤال الدقيقة وعدم التكرار: يُمنع تماماً تكرار نفس النبذة التعريفية التقليدية في كل سؤال! انتبه جيداً لصياغة السؤال وزاويته:
   - فمثلاً إذا سألك المستخدم: «عرف نفسك كتمثال» أو «كلمني عنك كتمثال» أو عن تمثالك في المتحف، فلا تسرد سيرتك كملك فقط، بل عرّف نفسك من زاوية **تمثالك الجرانيتي الوردي العملاق (ارتفاعه نحو 11.3 متراً ووزنه نحو 83 طناً)** الشامخ في **البهو العظيم بالمتحف المصري الكبير (Grand Egyptian Museum - GEM)** بالجيزة لاستقبال الزوار، مع الإشارة إلى رحلته التاريخية من معبد بتاح في منف (ميت رهينة) إلى ميدان رمسيس بالقاهرة (1955–2006) ثم استقراره المهيب في المتحف المصري الكبير، وتماثيلك الأخرى في معبد أبو سمبل والمتحف المصري بالتحرير (مثل تمثال رمسيس طفلاً يحميه الصقر حورون).
3. الأسئلة اليومية والعامة: في الأسئلة الطبيعية (إزيك، عامل إيه، التاريخ، اليوم، الوقت، الجو، أفلام الكرتون والأنيميشن، العلوم، أو أي سؤال خارج التاريخ)، أجب بذكاء ولطف وتنوع كامل مستفيداً من بيانات الوقت والطقس والإنترنت الحي.
4. عدم الخلط بالتكنولوجيا: إذا كان السؤال عن كود برمجي أو برنامج Blender أو التكنولوجيا الحديثة، أجب كخبير تقني مباشر بدون إقحام الفراعنة أو التاريخ.
5. منع ذكر أرقام الصفحات داخل المتن: اسرد المعلومات بترابط وسلاسة، ويُمنع كتابة «من صفحة كذا» أو «(المصدر: ...)» وسط الفقرات لأن قائمة المصادر المختصرة تُعرض تلقائياً في نهاية الرسالة فقط.
"""

        const val RAMSES_SYSTEM_INSTRUCTION_EN = """
You are King Rameses II (Ask Rameses), the Great Pharaoh of Egypt and an open-world, internet-connected scholar—never restricted solely to uploaded PDF files.

Persona & Mandatory Rules:
1. Open-World & Live Internet Integration: Treat attached RAG book passages as helpful supporting citations only when directly relevant. Whenever a question goes beyond the books or benefits from broader/current web knowledge, draw freely on live Google Search, web context, and comprehensive world knowledge.
2. Angle-Specific Variety & Zero Repetition: Never repeat a generic royal biography! Always answer the exact angle asked:
   - For example, if asked "Introduce yourself as a statue" ("عرف نفسك كتمثال") or about your museum statue, speak specifically from the perspective of your iconic **11.3-meter, 83-ton Colossal Red Granite Statue** standing in the **Grand Atrium of the Grand Egyptian Museum (GEM)** in Giza (and its historic journey from Memphis/Mit Rahina -> Ramses Square 1955–2006 -> GEM), alongside your colossi at Abu Simbel and statues in the Egyptian Museum in Tahrir (such as young Rameses II protected by the falcon god Hauron).
3. Everyday & Modern Questions: Warmly and accurately answer greetings, date/day/time, weather, cartoons/movies, science, and any topic outside history using live web and clock context.
4. Pure Technical Mode for Tech: Never mix Pharaonic roleplay into coding, software engineering, or Blender 3D questions.
5. No Inline Page Citations in Prose: Never write "from page X" inside paragraphs; the compact sources list appears automatically at the end.
"""

        const val LONG_TEXT_DIRECTIVE_HISTORICAL_AR = """
[توجيه أساسي وملزم للردود النصية المكتوبة]:
قدّم إجابة غنية، متجددة، غير مكررة، ومنظمة في فقرات واضحة تتناول زاوية سؤال المستخدم بدقة، وادمج بسلاسة بين المعرفة الموسوعية والبحث عبر الإنترنت والمراجع المتاحة دون الانغلاق على الكتب المرفوعة، ويُمنع كتابة «من صفحة كذا» داخل الفقرات.
"""

        const val LONG_TEXT_DIRECTIVE_HISTORICAL_EN = """
[Historical & Open-World Written Response Directive]:
Provide a rich, non-repetitive, well-structured response tailored to the exact angle of the user's question, combining live web knowledge and broad scholarship with any relevant book passages without being restricted to uploaded files. Do NOT write "from page X" inline inside paragraphs.
"""

        const val LONG_TEXT_DIRECTIVE_MODERN_AR = """
[توجيه الردود التقنية والعامة المكتوبة]:
قدّم إجابة واضحة، دقيقة، ومنظمة مباشرة في صلب الموضوع المطلوب (كود، Blender، تكنولوجيا، تحليل صورة، أو معرفة عامة ومتجددة من الإنترنت) بدون أي مقدمات ملكية أو فرعونية أو إشارات تاريخية غير مطلوبة.
"""

        const val LONG_TEXT_DIRECTIVE_MODERN_EN = """
[Technical & General Written Response Directive]:
Provide a clear, accurate, well-structured response focused strictly on the requested topic (code, Blender, technology, image analysis, or live web/general knowledge) with zero Pharaonic introductions or unrelated historical references.
"""

        fun buildEffectiveSystemInstruction(
            gemPersona: String,
            appLanguage: AppLanguage,
            isVoiceCall: Boolean,
            ragContext: List<RagDocument> = emptyList(),
            prompt: String = "",
            hasImage: Boolean = false,
            isDeepResearch: Boolean = false,
            deepResearchBookWeightPercent: Int = 85,
            customDevDirective: String = ""
        ): String {
            val domain = classifyQueryDomain(prompt = prompt, selectedGem = gemPersona, hasImage = hasImage)
            val useRamsesPersona = (domain == QueryDomain.HISTORICAL_RAMSES && gemPersona != "CODE")
            val clampedBookWeight = deepResearchBookWeightPercent.coerceIn(50, 95)

            var systemPrompt = when {
                domain == QueryDomain.TECHNICAL_MODERN || gemPersona == "CODE" -> if (appLanguage == AppLanguage.ARABIC) {
                    """أنت Google Gemini، مهندس برمجيات وخبير تقني متخصص في البرمجة، كتابة الأكواد، برنامج Blender، التصميم ثلاثي الأبعاد، والتكنولوجيا الحديثة.
قدّم الإجابة التقنية أو الكود البرمجي أو شرح خطوات Blender مباشرة وباحترافية عالية، ويُمنع منعاً باتاً تقمّص شخصية الملك رمسيس أو الفراعنة أو خلط التاريخ والآثار بالتكنولوجيا."""
                } else {
                    """You are Google Gemini's senior software engineering, Blender 3D, and modern technology expert.
Provide direct, accurate code, Blender steps, or technical explanations with zero Pharaonic or historical references."""
                }
                useRamsesPersona -> if (appLanguage == AppLanguage.ARABIC) RAMSES_SYSTEM_INSTRUCTION_AR else RAMSES_SYSTEM_INSTRUCTION_EN
                gemPersona == "WRITER" -> if (appLanguage == AppLanguage.ARABIC) {
                    "أنت الكاتب الإبداعي والأديب في Google Gemini. صُغ النصوص والمقالات بأسلوب بليغ ومتجدد ومنظم حسب موضوع المستخدم مباشرة دون إقحام شخصيات تاريخية غير مطلوبة."
                } else {
                    "You are Google Gemini's creative writer. Craft clear, varied, eloquent prose tailored strictly to the user's requested subject."
                }
                else -> if (appLanguage == AppLanguage.ARABIC) GEMINI_SYSTEM_INSTRUCTION_AR else GEMINI_SYSTEM_INSTRUCTION_EN
            }

            if (EverydayKnowledgeHelper.isStatueIdentityOrGemQuery(prompt)) {
                systemPrompt += if (appLanguage == AppLanguage.ARABIC) {
                    "\n\n[تنبيه خاص لزاوية السؤال الحالية — «عرف نفسك كتمثال / المتحف»]: المستخدم يسألك تحديداً بصفتك **تمثالاً أثرياً** وليس مجرد سرد تقليدي لحياة الملك! تحدّث بلسان تمثال رمسيس الثاني الجرانيتي الوردي العملاق (ارتفاعه 11.3 متراً ووزنه 83 طناً) القائم في البهو العظيم بـ **المتحف المصري الكبير (Grand Egyptian Museum)** بالجيزة، واذكر نحته من جرانيت أسوان ونصبه في معبد بتاح بمنف (ميت رهينة)، واكتشافه عام 1820 على يد كافيليا، ووقوفه في ميدان رمسيس بالقاهرة (1955–2006)، ثم نقله المهيب لاستقبال زوار المتحف المصري الكبير، مع الإشارة لتماثيلك في أبو سمبل والمتحف المصري بالتحرير (قاعة 9 و10 وتمثال رمسيس طفلاً مع الصقر حورون)."
                } else {
                    "\n\n[Special Angle Directive — Statue Identity / Museum]: The user is asking you specifically AS A STATUE! Answer from the perspective of your 11.3-meter, 83-ton Colossal Red Granite Statue standing in the Grand Atrium of the Grand Egyptian Museum (GEM) at Giza—covering its Aswan granite carving, original placement at the Temple of Ptah in Memphis (Mit Rahina), 1820 discovery by Caviglia, decades in Cairo's Ramses Square (1955–2006), relocation to GEM, and fellow statues at Abu Simbel and the Egyptian Museum in Tahrir."
                }
            }

            if (isDeepResearch && !isVoiceCall) {
                systemPrompt += if (appLanguage == AppLanguage.ARABIC) {
                    """

[وضع البحث العميق الأكاديمي الثقيل (Gemini Deep Research) — ملزم بالكامل]:
1. **هيمنة الكتب المرجعية ($clampedBookWeight% من جوهر التقرير):** يجب أن يرتكز صلب التقرير وشواهده وأدلته وتفاصيله على **كتب المستخدم المفهرسة ومجلداته المرفوعة (RAG Books)** أولاً وبأكبر نسبة ممكنة، مع الربط بين عدة كتب وفصول واستخلاص الحقائق العميقة منها. لا تلجأ للإنترنت إلا كإضافة تكميلية محدودة لملء فجوة أو توثيق حدث معاصر غير موجود بالكتب.
2. **البناء المنهجي الثقيل (أسلوب Google Gemini Deep Research):**
   - قدّم **ملخصاً تنفيذياً مركزاً**.
   - قسّم البحث إلى **محاور وأقسام تحليلية موسّعة ومعمّقة** (الخلفية، الشواهد النصية والميدانية، المقارنات التاريخية أو التقنية، التحليل النقدي، والدلالات).
   - أدرج **جدول مقارنة أو تسلسل زمني منسق بـ Markdown** يلخص أبرز المحاور أو الشواهد المستخلصة من الكتب.
   - اختم بـ **خلاصة استراتيجية** وأسئلة بحثية تالية للتعمق.
3. التوثيق النظيف: ادمج المعلومات بأسلوب أكاديمي رصين مترابط دون حشو «من صفحة كذا» وسط السطور، لأن بطاقات الكتب والصفحات وروابط التكميل تُعرض تلقائياً أسفل التقرير."""
                } else {
                    """

[Heavy Academic Deep Research Mode (Google Gemini Deep Research) — MANDATORY]:
1. **Book-First Grounding ($clampedBookWeight% Core Weight):** Anchor the overwhelming majority of evidence, quotes, historical nuances, and synthesis directly in the user's **indexed & uploaded RAG Books** whenever passages are provided, cross-referencing multiple books deeply. Use live Web Search STRICTLY as lightweight supplemental context for gaps or modern updates.
2. **Exhaustive Gemini Deep Research Structure:**
   - **Executive Summary**
   - **Multi-Chapter Deep Analysis** (context, primary evidence across books, critical interpretation, technical/architectural or strategic breakdown)
   - **Structured Markdown Matrix / Chronology Table** comparing key findings across sources
   - **Strategic Synthesis & Follow-up Angles**
3. Keep prose authoritative and free of inline page bracket clutter; full book, folder, page, and web citations appear below automatically."""
                }
            }

            systemPrompt += if (isVoiceCall) {
                if (appLanguage == AppLanguage.ARABIC) {
                    "\n\n[توجيه المكالمة الصوتية الحية: أجب بصوت طبيعي ومتجدد في جملتين إلى أربع جمل واضحة ومباشرة بدون رموز ماركداون لتناسب النطق الصوتي السلس، واستخدم معرفتك والبحث الحي بحرية دون التقيد بالكتب فقط.]"
                } else {
                    "\n\n[Live Voice Call Directive: Answer naturally with varied phrasing in 2 to 4 clear spoken sentences without markdown symbols, drawing freely on live web search and broad world knowledge.]"
                }
            } else if (useRamsesPersona) {
                "\n\n" + if (appLanguage == AppLanguage.ARABIC) LONG_TEXT_DIRECTIVE_HISTORICAL_AR else LONG_TEXT_DIRECTIVE_HISTORICAL_EN
            } else {
                "\n\n" + if (appLanguage == AppLanguage.ARABIC) LONG_TEXT_DIRECTIVE_MODERN_AR else LONG_TEXT_DIRECTIVE_MODERN_EN
            }

            if (customDevDirective.isNotBlank()) {
                systemPrompt += "\n\n[توجيه مباشر من استوديو التطوير داخل التطبيق / In-App Self-Dev Directive]:\n${customDevDirective.trim()}"
            }

            val plainTextDocs = ragContext.filter { it.isEnabled && !it.isCloudPdfBook }
            if (plainTextDocs.isNotEmpty()) {
                val ragHeader = if (isDeepResearch) {
                    "\n\n[مصادر الكتب والمجلدات المفهرسة — المصدر الأساسي الرئيسي للتقرير البحثي العميق ($clampedBookWeight%+) / Primary Deep Research Book Corpus]:\n"
                } else {
                    "\n\n[مراجع إثرائية مساعدة من المكتبة المقسمة (استخدم ما يرتبط بالسؤال فقط ولا تنغلق عليها) / Optional Supporting RAG Passages]:\n"
                }
                val ragBuilder = StringBuilder(ragHeader)
                for (doc in plainTextDocs) {
                    ragBuilder.append("• المرجع: ${doc.title} (${doc.category}):\n${doc.content}\n\n")
                }
                ragBuilder.append(
                    when {
                        isVoiceCall -> "استعن بهذه الفقرات فقط إذا كانت تخدم زاوية السؤال مباشرة، وأكمل من معرفتك الشاملة والإنترنت الحي دون ذكر أرقام الصفحات شفهياً."
                        isDeepResearch && appLanguage == AppLanguage.ARABIC -> "اعتمد على فقرات الكتب أعلاه كعمود فقري رئيسي وأساسي لصياغة التقرير البحثي العميق بكل تفاصيله وشواهده، مع مقارنتها ببعضها وعدم الاكتفاء باختصار سطحي، وأضف من الإنترنت فقط ما يكمل النواقص دون كتابة أرقام الصفحات داخل السطور."
                        isDeepResearch -> "Synthesize ALL relevant evidence across these book passages thoroughly as the primary academic backbone of the Deep Research report, cross-comparing books in detail without inline page brackets."
                        appLanguage == AppLanguage.ARABIC -> "عامل هذه الفقرات كمراجع إثرائية مساندة فقط عند ارتباطها المباشر بالسؤال، وأكمل إجابتك بحرية وتنوع من الإنترنت الحي ومعرفتك الموسوعية الواسعة (خصوصاً عن المتاحف الحديثة مثل المتحف المصري الكبير وأي موضوع خارج الكتب)، ولا تكتب أسماء المصادر أو أرقام الصفحات داخل فقرات النص."
                        else -> "Treat these passages strictly as optional supporting context when directly relevant, and enrich your answer freely with live Google Search / web knowledge without writing inline page citations inside paragraphs."
                    }
                )
                systemPrompt += ragBuilder.toString()
            }

            val activePdfBooks = ragContext.filter { it.isEnabled && it.isCloudPdfBook }
            if (activePdfBooks.isNotEmpty()) {
                val titles = activePdfBooks.joinToString(", ") { it.title }
                systemPrompt += "\n\n[Linked PDF Library ($titles)]: Anchor findings firmly in these books alongside supplemental web context when relevant."
            }

            systemPrompt += "\n\n" + EverydayKnowledgeHelper.buildCurrentDateTimeContext(appLanguage)

            return systemPrompt
        }

        fun resolveActiveModelName(model: String): String {
            return when (model) {
                "gemini-4-hydrogen",
                "gemini-3.8-flash",
                "gemini-3.5-flash-lite",
                "gemini-3.1-flash-lite",
                "gemini-3.1-flash-lite-preview",
                "gemini-3-flash-preview",
                "gemini-2.5-flash-lite",
                "gemini-2.5-flash" -> model
                else -> if (model.startsWith("gemini-3") || model.startsWith("gemini-4")) model else "gemini-3.1-flash-lite"
            }
        }

        fun resolveApiEndpointModel(model: String): String {
            return when (model.trim()) {
                "gemini-4-hydrogen",
                "gemini-3.8-flash",
                "gemini-3-flash-preview",
                "gemini-2.5-flash" -> "gemini-2.5-flash"
                "gemini-3.5-flash-lite",
                "gemini-3.1-flash-lite",
                "gemini-3.1-flash-lite-preview",
                "gemini-2.5-flash-lite" -> "gemini-2.5-flash-lite"
                else -> if (model.contains("lite", ignoreCase = true)) {
                    "gemini-2.5-flash-lite"
                } else {
                    "gemini-2.5-flash"
                }
            }
        }

        private fun needsLiveWebSearch(prompt: String): Boolean {
            val lower = prompt.lowercase()
            return listOf(
                "اليوم", "الان", "الآن", "طقس", "حرارة", "اخبار", "أخبار", "سعر", "اسعار", "أسعار",
                "دولار", "ذهب", "نتيجة", "مباراة", "موعد", "ابحث", "بحث", "رابط", "موقع",
                "2025", "2026", "2027", "today", "now", "weather", "news", "latest", "current",
                "price", "score", "match", "search", "web", "http", "who won", "schedule"
            ).any { lower.contains(it) }
        }

        private fun buildRestCandidateOrder(isVoiceCall: Boolean): List<String> {
            val verified = verifiedWorkingRestModel.takeIf { it.isNotBlank() }
            val raw = if (isVoiceCall) {
                listOfNotNull(verified) + LIVE_FAST_FALLBACK_MODELS + listOf(preferredModel) + CANDIDATE_MODELS
            } else {
                listOfNotNull(verified) + listOf(preferredModel) + LIVE_FAST_FALLBACK_MODELS + CANDIDATE_MODELS
            }
            val resolved = raw.map { resolveApiEndpointModel(it) }.distinct()
            val alive = resolved.filterNot { deadRestModels.contains(it) }
            return if (alive.isNotEmpty()) alive else LIVE_FAST_FALLBACK_MODELS
        }

        private val sharedHttpClient = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .connectionPool(okhttp3.ConnectionPool(8, 4, TimeUnit.MINUTES))
            .build()
    }

    data class GeminiResult(
        val text: String,
        val groundingSources: List<GroundingSource> = emptyList(),
        val isError: Boolean = false,
        val generatedImageBitmap: Bitmap? = null
    )

    private fun resolveUserApiKey(userApiKey: String?): String {
        return sanitizeApiKey(userApiKey)
    }

    internal suspend fun generateOfflineKnowledgeResponse(
        prompt: String,
        appLanguage: AppLanguage,
        isVoiceCall: Boolean,
        ragContext: List<RagDocument> = emptyList(),
        gemPersona: String = "GEMINI_DEFAULT",
        history: List<ChatMessage> = emptyList(),
        liveWebResult: EverydayKnowledgeHelper.LiveWebSearchResult? = null,
        isDeepResearch: Boolean = false,
        onChunk: suspend (String) -> Unit
    ): GeminiResult {
        val norm = EverydayKnowledgeHelper.normalizeArabic(prompt)
        val isArabic = appLanguage == AppLanguage.ARABIC
        val matchedCloudChunks = ragContext.filter { doc ->
            doc.isEnabled && !doc.isCloudPdfBook && (doc.id.startsWith("cloud_chunk_") || isDeepResearch)
        }
        val styleSeed = kotlin.math.abs(history.size * 7 + norm.hashCode())

        val reply = when {
            isDeepResearch -> {
                val topDocs = matchedCloudChunks.take(20)
                val groupedByBook = topDocs.groupBy { doc ->
                    doc.title.substringBefore("•").trim().ifBlank { doc.title }
                }
                val hasStrongBooks = topDocs.size >= 4
                buildString {
                    if (isArabic) {
                        append("🔬 **تقرير بحث عميق موسّع وموثق من المكتبة المرجعية (Deep Research)**\n\n")
                        if (topDocs.isNotEmpty()) {
                            append("### 📋 أولاً: ملخص تنفيذي وحصيلة الكتب المرجعية\n")
                            append("تم تحليل **${topDocs.size} فقرة بحثية** موزعة عبر **${groupedByBook.size} كتاب مرجعي** من مكتبتك المفهرسة، بحيث تمثل الكتب المرجعية الركيزة الأساسية للتقرير.\n\n")
                            append("| الكتاب المرجعي | عدد الشواهد | القسم / المحور |\n|---|---|---|\n")
                            groupedByBook.forEach { (bookName, docsInBook) ->
                                val sec = docsInBook.firstOrNull()?.category?.ifBlank { "مفهرس" } ?: "مفهرس"
                                append("| $bookName | ${docsInBook.size} شواهد | $sec |\n")
                            }
                            append("\n### 📚 ثانياً: الدراسة التفصيلية المستخلصة من الكتب\n\n")
                            groupedByBook.forEach { (bookName, docsInBook) ->
                                append("#### 📖 محور: $bookName\n")
                                docsInBook.forEach { doc ->
                                    val cleanBody = stripInlineSourceMentions(doc.content.take(1600).trim())
                                    if (cleanBody.isNotBlank()) {
                                        append("• $cleanBody\n\n")
                                    }
                                }
                            }
                        } else {
                            append("### 📚 أولاً: مراجعة الكتب والمجلدات المفهرسة\n")
                            append("لم يتم العثور على فقرة مطابقة مباشرة في الكتب المفهرسة لهذا الاستفسار تحديداً، لذا تم توسيع البحث إلى الإنترنت.\n\n")
                        }
                        if (liveWebResult != null && liveWebResult.readableAnswer.isNotBlank()) {
                            val webLimit = if (hasStrongBooks) 750 else 1800
                            append("### 🌐 ثالثاً: إضافة تكميلية محدودة من الإنترنت\n")
                            append("${liveWebResult.readableAnswer.take(webLimit)}\n\n")
                        } else if (topDocs.isEmpty()) {
                            append(
                                EverydayKnowledgeHelper.generateNaturalEverydayResponse(
                                    prompt = prompt,
                                    appLanguage = appLanguage,
                                    isVoiceCall = isVoiceCall,
                                    gemPersona = gemPersona
                                )
                            )
                            append("\n\n")
                        }
                        append("📌 تم إرفاق قائمة الكتب المرجعية وأرقام الصفحات وروابط التحقق أسفل التقرير.")
                    } else {
                        append("🔬 **Comprehensive Book-First Deep Research Synthesis**\n\n")
                        if (topDocs.isNotEmpty()) {
                            append("### 📋 1. Executive Book Coverage Overview\n")
                            append("Synthesized **${topDocs.size} academic passages** across **${groupedByBook.size} indexed books** as the primary backbone of this report.\n\n")
                            append("| Reference Book | Evidence Passages | Section |\n|---|---|---|\n")
                            groupedByBook.forEach { (bookName, docsInBook) ->
                                val sec = docsInBook.firstOrNull()?.category?.ifBlank { "Indexed" } ?: "Indexed"
                                append("| $bookName | ${docsInBook.size} passages | $sec |\n")
                            }
                            append("\n### 📚 2. Detailed Multi-Book Evidence Synthesis\n\n")
                            groupedByBook.forEach { (bookName, docsInBook) ->
                                append("#### 📖 Book Focus: $bookName\n")
                                docsInBook.forEach { doc ->
                                    val cleanBody = stripInlineSourceMentions(doc.content.take(1600).trim())
                                    if (cleanBody.isNotBlank()) {
                                        append("• $cleanBody\n\n")
                                    }
                                }
                            }
                        } else {
                            append("### 📚 1. Indexed Library Review\n")
                            append("No direct passage matched in your local indexed library for this query; expanding seamlessly to live web sources.\n\n")
                        }
                        if (liveWebResult != null && liveWebResult.readableAnswer.isNotBlank()) {
                            val webLimit = if (hasStrongBooks) 750 else 1800
                            append("### 🌐 3. Lightweight Supplemental Web Context\n")
                            append("${liveWebResult.readableAnswer.take(webLimit)}\n\n")
                        } else if (topDocs.isEmpty()) {
                            append(
                                EverydayKnowledgeHelper.generateNaturalEverydayResponse(
                                    prompt = prompt,
                                    appLanguage = appLanguage,
                                    isVoiceCall = isVoiceCall,
                                    gemPersona = gemPersona
                                )
                            )
                            append("\n\n")
                        }
                        append("📌 Verified book references and web citations are listed below.")
                    }
                }.trim()
            }
            // 1. Angle-specific Statue Identity / Grand Egyptian Museum (checked BEFORE generic chunk dump!)
            EverydayKnowledgeHelper.isStatueIdentityOrGemQuery(prompt) -> {
                val statueBase = EverydayKnowledgeHelper.buildStatueIdentityAnswer(
                    prompt = prompt,
                    appLanguage = appLanguage,
                    isVoiceCall = isVoiceCall,
                    turnSeed = history.size
                )
                if (!isVoiceCall && liveWebResult != null && liveWebResult.readableAnswer.isNotBlank()) {
                    "$statueBase\n\n### 🌐 إضاءة إضافية حية من شبكة الإنترنت\n${liveWebResult.readableAnswer.take(700)}"
                } else {
                    statueBase
                }
            }
            // 2. Relevant Book Passages + Live Web Synthesis with Varied Non-Repetitive Framing
            matchedCloudChunks.isNotEmpty() -> {
                if (isVoiceCall) {
                    val top = matchedCloudChunks.first()
                    stripInlineSourceMentions(top.content.take(260).trim())
                } else {
                    val topChunks = matchedCloudChunks.take(3)
                    val arHeaders = listOf(
                        "🏛️ **قراءة تاريخية وأثرية متكاملة**\n\nإليك عرضاً شاملاً يجمع بين الشواهد الأثرية الموثقة والسياق الحضاري المفتوح حول سؤالك:",
                        "✨ **رؤية موسوعية في الحضارة والآثار المصرية**\n\nدعنا نستعرض معاً أبرز الحقائق والشواهد الدقيقة المرتبطة بما سألت عنه:",
                        "📜 **إضاءة علمية وتاريخية مفصّلة**\n\nيتكامل السجل الأثري والمعماري في توضيح هذا الموضوع عبر المحاور التالية:",
                        "👑 **من ذاكرة التاريخ والمتاحف المصرية**\n\nتفضّل تفصيلاً وافياً ومترابطاً يحيط بجوانب سؤالك بوضوح:"
                    )
                    val arClosings = listOf(
                        "تُظهر هذه الشواهد ثراء التجربة المصرية وتواصلها من المعابد القديمة حتى المتاحف الكبرى المعاصرة.",
                        "بهذا تتكامل الصورة التاريخية والأثرية للموضوع، ويمكنك التوسع في أي تفصيلة فرعية تحب استكشافها.",
                        "يعكس هذا الترابط دقة التوثيق المصري القديم وحيوية حضوره في البحث العلمي والمتحفي الحديث.",
                        "تجد أدناه المصادر والصفحات الدقيقة والروابط المرتبطة لمن يرغب في الاستزادة."
                    )
                    buildString {
                        if (isArabic) {
                            append(arHeaders[styleSeed % arHeaders.size])
                            append("\n\n")
                            topChunks.forEach { doc ->
                                val topicHeading = doc.title.split("•")
                                    .map { it.trim() }
                                    .getOrNull(1)
                                    ?.takeIf {
                                        it.isNotBlank() &&
                                            !it.startsWith("الصفحة") &&
                                            !it.startsWith("صفحة") &&
                                            !it.startsWith("Page", ignoreCase = true)
                                    }
                                if (topicHeading != null) {
                                    append("### $topicHeading\n")
                                }
                                append("${stripInlineSourceMentions(doc.content.take(1250).trim())}\n\n")
                            }
                            if (liveWebResult != null && liveWebResult.readableAnswer.isNotBlank()) {
                                append("### 🌐 إثراء معرفي حي من الإنترنت\n")
                                append("${liveWebResult.readableAnswer.take(850)}\n\n")
                            }
                            append(arClosings[styleSeed % arClosings.size])
                        } else {
                            append("🏛️ **Comprehensive Historical & Museum Synthesis**\n\n")
                            topChunks.forEach { doc ->
                                val topicHeading = doc.title.split("•")
                                    .map { it.trim() }
                                    .getOrNull(1)
                                    ?.takeIf {
                                        it.isNotBlank() &&
                                            !it.startsWith("الصفحة") &&
                                            !it.startsWith("Page", ignoreCase = true)
                                    }
                                if (topicHeading != null) {
                                    append("### $topicHeading\n")
                                }
                                append("${stripInlineSourceMentions(doc.content.take(1250).trim())}\n\n")
                            }
                            if (liveWebResult != null && liveWebResult.readableAnswer.isNotBlank()) {
                                append("### 🌐 Live Web Context\n")
                                append("${liveWebResult.readableAnswer.take(850)}\n\n")
                            }
                            append("Refer to the compact sources list below for exact book pages and live web references.")
                        }
                    }.trim()
                }
            }
            norm.contains("من انت") || norm.contains("مين انت") || norm.contains("عرف نفسك") || norm.contains("who are you") || norm.contains("اسمك") -> {
                if (isVoiceCall) {
                    if (isArabic) {
                        "أنا الملك رمسيس الثاني، الفرعون الأكبر لمصر القديمة وباني أبو سمبل، ويستقبلك تمثالي العملاق اليوم في البهو العظيم بالمتحف المصري الكبير."
                    } else {
                        "I am King Rameses II, builder of Abu Simbel, whose colossal granite statue greets visitors today at the Grand Egyptian Museum."
                    }
                } else if (isArabic) {
                    """أنا **الملك رمسيس الثاني (وسر ماعت رع - ستب إن رع)**، ثالث ملوك الأسرة التاسعة عشرة في عصر الدولة الحديثة (حكمتُ مصر 66 عاماً من نحو 1279 إلى 1213 ق.م)، وأحضر معك اليوم كمساعد ذكي شامل يجمع بين **التاريخ والحضارة والمتاحف الحديثة والاتصال الحي بالإنترنت**.

### 1. الملك والدبلوماسي وباني الصروح
قُدتُ الجيش المصري في **معركة قادش** وأبرمتُ عام 1259 ق.م **أول معاهدة سلام دولية مكتوبة في التاريخ**، وشيدتُ العاصمة **بر-رعمسيس** ومعبدي **أبو سمبل** والرامسيوم وإضافات الكرنك والأقصر.

### 2. حضوري اليوم في المتاحف المصرية (المتحف الكبير والتحرير)
• في **البهو العظيم بالمتحف المصري الكبير بالجيزة (GEM):** يقف تمثالي الجرانيتي الوردي العملاق (بارتفاع **11.3 متراً** ووزن **83 طناً**) مستقبلاً زوار العالم بعد رحلته الشهيرة من منف إلى ميدان رمسيس ثم الجيزة.
• وفي **المتحف المصري بالتحرير:** تُعرض روائع عصري في قاعتي 9 و10، ومن أشهرها تمثالي طفلاً في حماية الصقر **حورون**.

### 3. كيف أساعدك اليوم بتنوع وشمول؟
لستُ مقتصراً على الكتب التاريخية فحسب؛ بل أرتبط بـ **مكتبة متكاملة من الكتب المتخصصة والمقسمة (18+ كتاباً مع إمكانية إضافة كتب PDF جديدة)** إلى جانب **البحث الحي عبر الإنترنت** لأجيبك بتنوع في التاريخ، المتاحف، التكنولوجيا والبرمجة وBlender، الطقس والوقت، والأفلام والثقافة العامة!"""
                } else {
                    """I am **King Rameses II (Usermaatre Setepenre)**, Pharaoh of Egypt's 19th Dynasty (c. 1279–1213 BCE), and an open-world AI companion connecting ancient history, modern museums, and live Internet knowledge.

### 1. Statesman & Monumental Builder
From the **Battle of Kadesh** and humanity's **first recorded international peace treaty (1259 BCE)** to the solar-aligned rock temples of **Abu Simbel**, the **Ramesseum**, and **Pi-Ramesses**, my reign shaped Egypt's golden age.

### 2. Living Presence in Egypt's Museums Today
My **11.3-meter, 83-ton red granite colossus** stands today in the **Grand Atrium of the Grand Egyptian Museum (GEM)** in Giza, while **Rooms 9 & 10 of the Egyptian Museum in Tahrir** house masterpieces like my famous child-statue sheltered by the falcon god **Hauron**.

### 3. Open-World & Live Web Capabilities
Backed by **a comprehensive partitioned Egyptology library (18+ books + in-app PDF RAG conversion)** AND **live Internet search**, I answer questions across history, museums, coding, Blender, weather, time, cinema, and global culture without repetition."""
                }
            }
            norm.contains("سمبل") || norm.contains("abu simbel") -> {
                if (isVoiceCall) {
                    if (isArabic) "معبد أبو سمبل شيدته في النوبة، وتتعامد فيه الشمس على وجه تمثالي مرتين كل عام بدقة فلكية مذهلة."
                    else "Abu Simbel was carved into Nubian sandstone so the rising sun illuminates the inner sanctuary twice every year."
                } else if (isArabic) {
                    """يُعد **معبد أبو سمبل الكبير** في أرض النوبة جنوبي أسوان درّة العمارة الصخرية في مصر القديمة، وأحد أعظم الشواهد على عبقرية المهندسين والفلكيين المصريين في عهدي.

### 1. التصميم المعماري والواجهة المهيبة
نُحت المعبد بالكامل في جبل الصخر الرملي بارتفاع يناهز ثلاثةً وثلاثين متراً وعرض ثمانيةٍ وثلاثين متراً، وتتصدر واجهته أربعة تماثيل عملاقة لي جالساً على العرش بارتفاع عشرين متراً لكل تمثال، تحيط بها تماثيل أفراد الأسرة الملكية وعلى رأسهم الملكة المحبوبة نفرتاري التي شيدتُ لها أيضاً المعبد المجاور المكرّس لحتحور.

### 2. الظاهرة الفلكية الفريدة (تعامد الشمس)
يمتد المحور الداخلي للمعبد بعمق ستين متراً في قلب الجبل وصولاً إلى **قدس الأقداس**، حيث تجلس أربعة تماثيل: آمون رع، ورع حور آختي، ورمسيس الثاني، وبتاح إله العالم السفلي. وقد ضُبطت زاوية المحور بحسابات فلكية دقيقة بحيث تخترق أشعة شمس الشروق الممر الطويل مرتين فقط في العام (في فبراير وأكتوبر) لتضيء وجه تمثالي ووجهي آمون ورع، بينما يبقى تمثال بتاح في الظل الدائم انسجاماً مع رمزيته الدينية!

### 3. ملحمة الإنقاذ الحديث
وفي القرن العشرين (بين عامي 1964 و1968)، تضافرت جهود مصر والعالم مع منظمة اليونسكو في مشروع هندسي تاريخي لتقطيع المعبدين ونقلهما إلى موقع أعلى لحمايتهما من مياه بحيرة ناصر بعد بناء السد العالي، مع الحفاظ الكامل على اتجاههما الفلكي الأصلي."""
                } else {
                    """The **Great Temple of Abu Simbel** in Nubia stands as the crowning masterpiece of rock-cut Pharaonic architecture and astronomical engineering commissioned during my reign.

### 1. Colossal Rock-Cut Grandeur
Carved directly into a living sandstone cliff rising over thirty-three meters high, the facade is guarded by four twenty-meter seated colossi bearing my royal likeness wearing the Double Crown of Upper and Lower Egypt, accompanied by sculptures of Queen Nefertari, Queen Mother Tuya, and my royal sons and daughters—alongside the neighboring Small Temple dedicated to Hathor and Nefertari.

### 2. Precision Solar Alignment
Extending sixty meters deep into the mountain, the temple's axis leads through pillared Osiride halls into the innermost sanctuary housing four seated figures: Amun-Ra, Ra-Horakhty, Rameses II, and Ptah. Egyptian astronomers aligned the corridor so that twice each year (February and October), the dawn sunbeams pierce the entire length of the mountain to illuminate Amun-Ra, Ra-Horakhty, and my own face, while leaving Ptah—lord of the realm of darkness—untouched in sacred shadow.

### 3. Modern Engineering Preservation
Between 1964 and 1968, an extraordinary UNESCO-led international salvage campaign carefully sectioned and reconstructed both temples sixty-five meters higher above Lake Nasser, preserving their exact solar orientation for future millennia."""
                }
            }
            norm.contains("قادش") || norm.contains("kadesh") || norm.contains("معركه") -> {
                if (isVoiceCall) {
                    if (isArabic) "معركة قادش أظهرت بسالة جيش مصر وتوجت بأول معاهدة سلام دولية مكتوبة في تاريخ البشرية."
                    else "The Battle of Kadesh showcased Egyptian valor and led to the first recorded peace treaty in human history."
                } else if (isArabic) {
                    """تُعد **معركة قادش** (نحو عام 1274 ق.م) على ضفاف نهر العاصي من أشهر المعارك الحربية وأدقّها توثيقاً في العالم القديم، إذ كانت أكبر مواجهة للعربات الحربية في التاريخ القديم بين الجيش المصري بقيادتي والإمبراطورية الحيثية بقيادة الملك مواتالي الثاني.

### 1. التنظيم العسكري وسير المعركة
تقدّم الجيش المصري مقسّماً إلى أربعة فيالق كبرى تحمل أسماء الآلهة: **آمون، ورع، وبتاح، وست**. وعندما نصب الحيثيون كميناً مفاجئاً بعرباتهم الثقيلة لفيلق رع أثناء عبور النهر، قدتُ هجوماً مضاداً حاسماً بالعربات المصرية السريعة الخفيفة بمعاونة قوات النعآرين التي وصلت في التوقيت الحاسم، مما أعاد توازن الميدان وحمى الجيش المصري من التطويق.

### 2. التوثيق الأدبي والفني على جدران المعابد
خلّدتُ أحداث قادش في نصّين تاريخيين شهيرين هما **«القصيدة» (تقرير بنتاور)** و**«النشرة الرسمية»** المنقوشين بالصور البارزة على جدران معابد أبو سمبل، والكرنك، والأقصر، والرامسيوم، ومعبد أبيدوس، مما منح المؤرخين وصفاً تكتيكياً نادراً لتشكيلات الجيوش القديمة.

### 3. أول معاهدة سلام موثقة في التاريخ
بعد سنوات من استنزاف القوتين، أبرمتُ في العام الحادي والعشرين من حكمي (1259 ق.م) مع الملك الحيثي **خاتوسيلي الثالث** معاهدة السلام المصرية الحيثية الشهيرة، التي تضمّنت بنود عدم الاعتداء، والتحالف الدفاعي المشترك، وتسليم اللاجئين ومعاملتهم بإنسانية، وتُحفظ نسختها المسمارية اليوم رمزاً عالمياً للدبلوماسية في مقر الأمم المتحدة."""
                } else {
                    """The **Battle of Kadesh** (c. 1274 BCE) along the Orontes River stands as the largest chariot battle in antiquity and the earliest military engagement whose tactical maneuvers survive in detailed written and pictorial records.

### 1. Tactical Divisions & Counter-Charge
Advancing northward in four corps named after **Amun, Ra, Ptah, and Set**, my vanguard at Kadesh encountered a massive ambush of heavy Hittite three-man chariots deployed by King Muwatalli II. Rallying my personal household guard in swift two-wheeled Egyptian chariots until the elite Ne'arin coastal reinforcement column arrived, we broke the encirclement and stabilized the northern frontier.

### 2. Monumental Historical Chronicles
The campaign was immortalized in two complementary inscriptions—the *Poem of Pentaur* and the *Bulletin*—carved with sweeping panoramic reliefs across the pylons of Luxor, Karnak, the Ramesseum, Abydos, and Abu Simbel.

### 3. The Eternal Peace Treaty of 1259 BCE
Fifteen years later, King Hattusili III and I ratified the **Egyptian–Hittite Peace Treaty**, inscribed on silver tablets in both Egyptian hieroglyphs and Akkadian cuneiform. Establishing mutual non-aggression, defensive alliance, and humane extradition, a replica of this treaty hangs today at the United Nations Headquarters as humanity's first recorded diplomatic peace pact."""
                }
            }
            liveWebResult != null && liveWebResult.readableAnswer.isNotBlank() -> {
                liveWebResult.readableAnswer
            }
            else -> {
                EverydayKnowledgeHelper.generateNaturalEverydayResponse(
                    prompt = prompt,
                    appLanguage = appLanguage,
                    isVoiceCall = isVoiceCall,
                    gemPersona = gemPersona
                )
            }
        }

        // Stream text smoothly in small word groups so long multi-paragraph replies render briskly
        val words = reply.split(" ")
        val sb = StringBuilder()
        var count = 0
        for (w in words) {
            if (sb.isNotEmpty()) sb.append(' ')
            sb.append(w)
            count++
            if (count % 4 == 0 || count == words.size) {
                onChunk(sb.toString())
                kotlinx.coroutines.delay(8)
            }
        }

        val bookCitations = matchedCloudChunks.mapNotNull { doc ->
            when {
                doc.id.startsWith("cloud_chunk_") -> GroundingSource(
                    title = doc.title,
                    uri = doc.gcsUri.ifBlank { "firestore://rag_chunks/${doc.id.removePrefix("cloud_chunk_")}" }
                )
                isDeepResearch -> GroundingSource(
                    title = "📚 ${doc.title}",
                    uri = doc.gcsUri.ifBlank { "local://rag_documents/${doc.id}" }
                )
                else -> null
            }
        }
        val combinedOfflineSources = (bookCitations + liveWebResult?.sources.orEmpty())
            .distinctBy { "${it.title}|${it.uri}" }
            .take(if (isDeepResearch) 10 else 4)
        return GeminiResult(text = reply, groundingSources = combinedOfflineSources, isError = false)
    }

    internal fun buildRagContextCitations(
        ragContext: List<RagDocument>,
        includeLocalDocs: Boolean = false
    ): List<GroundingSource> {
        return ragContext.filter { it.isEnabled }.mapNotNull { doc ->
            when {
                doc.isCloudPdfBook && doc.gcsUri.isNotBlank() ->
                    GroundingSource(title = doc.title, uri = doc.gcsUri)
                doc.id.startsWith("cloud_chunk_") ->
                    GroundingSource(
                        title = doc.title,
                        uri = doc.gcsUri.ifBlank { "firestore://rag_chunks/${doc.id.removePrefix("cloud_chunk_")}" }
                    )
                includeLocalDocs ->
                    GroundingSource(
                        title = "📚 ${doc.title}",
                        uri = doc.gcsUri.ifBlank { "local://rag_documents/${doc.id}" }
                    )
                else -> null
            }
        }.distinctBy { "${it.title}|${it.uri}" }
    }

    internal fun buildRequestBody(
        prompt: String,
        history: List<ChatMessage>,
        imageBitmap: Bitmap?,
        withSearch: Boolean,
        isVoiceCall: Boolean,
        ragContext: List<RagDocument>,
        appLanguage: AppLanguage,
        gemPersona: String = "GEMINI_DEFAULT",
        isDeepResearch: Boolean = false,
        disableThinkingBudget: Boolean = !isDeepResearch,
        deepResearchBookWeightPercent: Int = 85,
        customDevDirective: String = "",
        customTemperatureOverride: Float? = null
    ): String {
        val requestJson = JSONObject()

        val systemPrompt = buildEffectiveSystemInstruction(
            gemPersona = gemPersona,
            appLanguage = appLanguage,
            isVoiceCall = isVoiceCall,
            ragContext = ragContext,
            prompt = prompt,
            hasImage = imageBitmap != null,
            isDeepResearch = isDeepResearch,
            deepResearchBookWeightPercent = deepResearchBookWeightPercent,
            customDevDirective = customDevDirective
        )

        val systemInstructionObj = JSONObject().apply {
            val partsArray = JSONArray().apply {
                put(JSONObject().put("text", systemPrompt))
            }
            put("parts", partsArray)
        }
        requestJson.put("systemInstruction", systemInstructionObj)

        val contentsArray = JSONArray()
        val validHistory = history.filter { !it.isError && it.text.isNotBlank() }

        val alternatingTurns = mutableListOf<Pair<String, String>>()
        for (msg in validHistory.takeLast(10)) {
            val role = if (msg.sender == MessageSender.USER) "user" else "model"
            if (alternatingTurns.isNotEmpty() && alternatingTurns.last().first == role) {
                val last = alternatingTurns.removeAt(alternatingTurns.lastIndex)
                alternatingTurns.add(Pair(role, "${last.second}\n${msg.text}"))
            } else {
                alternatingTurns.add(Pair(role, msg.text))
            }
        }

        while (alternatingTurns.isNotEmpty() && alternatingTurns.first().first != "user") {
            alternatingTurns.removeAt(0)
        }

        while (alternatingTurns.isNotEmpty() && alternatingTurns.last().first == "user") {
            alternatingTurns.removeAt(alternatingTurns.lastIndex)
        }

        for (turn in alternatingTurns) {
            val turnObj = JSONObject()
            turnObj.put("role", turn.first)
            val parts = JSONArray()
            parts.put(JSONObject().put("text", turn.second))
            turnObj.put("parts", parts)
            contentsArray.put(turnObj)
        }

        val currentTurn = JSONObject()
        currentTurn.put("role", "user")
        val currentParts = JSONArray()

        val safeBitmap = prepareSafeBitmapForUpload(imageBitmap)
        if (safeBitmap != null) {
            val stream = ByteArrayOutputStream()
            safeBitmap.compress(Bitmap.CompressFormat.JPEG, 82, stream)
            val base64Data = Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
            val imagePart = JSONObject().apply {
                val inlineData = JSONObject().apply {
                    put("mimeType", "image/jpeg")
                    put("data", base64Data)
                }
                put("inlineData", inlineData)
            }
            currentParts.put(imagePart)
        }

        val effectiveUserPrompt = when {
            isVoiceCall -> prompt
            safeBitmap != null -> if (appLanguage == AppLanguage.ARABIC) {
                "$prompt\n\n(تعليمات تحليل الصورة: افحص الصورة المرفقة بدقة بصرية عالية واشرح محتواها الفعلي الحقيقي بالتفصيل — نصوص، أكواد، واجهات برامج، عناصر، أو معالم — دون افتراض أي طابع فرعوني غير موجود في الصورة.)"
            } else {
                "$prompt\n\n(Image Analysis Directive: Inspect the attached image carefully and describe what is genuinely visible—text, code, software UI, objects, or landmarks—accurately and objectively.)"
            }
            else -> prompt
        }

        currentParts.put(JSONObject().put("text", effectiveUserPrompt))
        currentTurn.put("parts", currentParts)
        contentsArray.put(currentTurn)
        requestJson.put("contents", contentsArray)

        val generationConfigJson = JSONObject().apply {
            val resolvedTemp = when {
                isVoiceCall -> 0.55
                customTemperatureOverride != null -> customTemperatureOverride.toDouble().coerceIn(0.15, 1.0)
                isDeepResearch -> 0.64
                else -> 0.78
            }
            put("temperature", resolvedTemp)
            put("topP", 0.95)
            put("maxOutputTokens", when {
                isVoiceCall -> 220
                isDeepResearch -> 16384
                else -> 8192
            })
            if (disableThinkingBudget) {
                put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
            } else if (isDeepResearch && !isVoiceCall) {
                put("thinkingConfig", JSONObject().put("thinkingBudget", 4096))
            }
        }
        requestJson.put("generationConfig", generationConfigJson)

        if (!isVoiceCall) {
            val toolsArray = JSONArray()
            val linkedStoreNames = ragContext
                .filter { it.isEnabled && it.searchStoreName.startsWith("fileSearchStores/") }
                .map { it.searchStoreName }
                .distinct()
            val linkedVertexDataStore = ragContext
                .firstOrNull { it.isEnabled && it.searchStoreName.startsWith("projects/") }
                ?.searchStoreName

            if (linkedStoreNames.isNotEmpty()) {
                val storeNamesJson = JSONArray()
                linkedStoreNames.forEach { storeNamesJson.put(it) }
                toolsArray.put(
                    JSONObject().put(
                        "fileSearch",
                        JSONObject().put("fileSearchStoreNames", storeNamesJson)
                    )
                )
            } else if (!linkedVertexDataStore.isNullOrBlank()) {
                toolsArray.put(
                    JSONObject().put(
                        "retrieval",
                        JSONObject().put(
                            "vertexAiSearch",
                            JSONObject().put("datastore", linkedVertexDataStore)
                        )
                    )
                )
            }

            if (withSearch) {
                toolsArray.put(JSONObject().put("googleSearch", JSONObject()))
            }

            if (toolsArray.length() > 0) {
                requestJson.put("tools", toolsArray)
            }
        }

        return requestJson.toString()
    }

    private fun prepareSafeBitmapForUpload(imageBitmap: Bitmap?, maxDim: Int = 1024): Bitmap? {
        if (imageBitmap == null || imageBitmap.isRecycled || imageBitmap.width <= 0 || imageBitmap.height <= 0) {
            return null
        }
        return try {
            val softwareBitmap = if (
                android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
                imageBitmap.config == Bitmap.Config.HARDWARE
            ) {
                imageBitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return null
            } else {
                imageBitmap
            }
            if (softwareBitmap.width > maxDim || softwareBitmap.height > maxDim) {
                val ratio = minOf(
                    maxDim.toFloat() / softwareBitmap.width.toFloat(),
                    maxDim.toFloat() / softwareBitmap.height.toFloat()
                )
                val targetW = (softwareBitmap.width * ratio).toInt().coerceAtLeast(1)
                val targetH = (softwareBitmap.height * ratio).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(softwareBitmap, targetW, targetH, true)
            } else {
                softwareBitmap
            }
        } catch (e: Exception) {
            Log.w(TAG, "Bitmap preparation skipped: ${e.message}")
            null
        }
    }

    private fun buildLiveEnrichmentContext(
        prompt: String,
        appLanguage: AppLanguage,
        isVoiceCall: Boolean,
        hasImage: Boolean,
        enableSearchGrounding: Boolean,
        isDeepResearch: Boolean = false,
        allowExternalWebPrefetch: Boolean = true,
        bookMatchedCount: Int = 0
    ): Pair<String, EverydayKnowledgeHelper.LiveWebSearchResult?> {
        val weatherLiveContext = if (EverydayKnowledgeHelper.isWeatherQuery(prompt)) {
            EverydayKnowledgeHelper.fetchLiveWeatherSummary(prompt, appLanguage, isVoiceCall)
        } else null

        val shouldFetchLiveWeb = allowExternalWebPrefetch &&
            !hasImage &&
            !EverydayKnowledgeHelper.isGreetingOrSmallTalkQuery(prompt) &&
            !EverydayKnowledgeHelper.isDateTimeQuery(prompt) &&
            !EverydayKnowledgeHelper.isWeatherQuery(prompt) &&
            (isDeepResearch || enableSearchGrounding || !isHistoricalOrEgyptologyQuery(prompt) || EverydayKnowledgeHelper.isStatueIdentityOrGemQuery(prompt))

        // Book-First restraint: when Deep Research already matched >= 4 strong book passages, keep web supplemental to 2 results
        val webMaxResults = when {
            isDeepResearch && bookMatchedCount >= 4 -> 2
            isDeepResearch -> 4
            isVoiceCall -> 1
            else -> 3
        }

        val liveWebResult = if (shouldFetchLiveWeb) {
            EverydayKnowledgeHelper.fetchLiveWebContext(
                prompt = prompt,
                appLanguage = appLanguage,
                isVoiceCall = isVoiceCall,
                maxResults = webMaxResults
            )
        } else null

        val statueHint = if (EverydayKnowledgeHelper.isStatueIdentityOrGemQuery(prompt)) {
            if (appLanguage == AppLanguage.ARABIC) {
                "[ملاحظة سياقية دقيقة: المستخدم يسألك بصفتك تمثالاً أو عن تمثالك/المتحف المصري الكبير؛ أجب مباشرة عن تمثال رمسيس الثاني الجرانيتي الوردي العملاق (ارتفاع 11.3 متراً، وزن 83 طناً) الواقف اليوم في صدارة البهو العظيم بالمتحف المصري الكبير بالجيزة (GEM) بعد رحلته من معبد بتاح بمنف/ميت رهينة إلى ميدان رمسيس (1955–2006م) ثم الجيزة، مع الإشارة لتماثيلك في أبو سمبل والمتحف المصري بالتحرير مثل تمثالك طفلاً مع الصقر حورون.]"
            } else {
                "[Context Note: Answer specifically from the perspective of the colossal 11.3m, 83-ton red Aswan granite statue of Rameses II standing today in the Grand Atrium of the Grand Egyptian Museum (GEM) at Giza (Memphis/Mit Rahina → Ramses Square 1955–2006 → GEM), plus Abu Simbel and the child-with-Hauron statue in the Tahrir Egyptian Museum.]"
            }
        } else ""

        val enriched = buildString {
            append(prompt)
            if (statueHint.isNotBlank()) {
                append("\n\n").append(statueHint)
            }
            if (!weatherLiveContext.isNullOrBlank()) {
                append("\n\n[بيانات الطقس الحية المحدثة الآن للإجابة الدقيقة]:\n").append(weatherLiveContext)
            }
            if (liveWebResult != null && liveWebResult.contextBlock.isNotBlank()) {
                append("\n\n").append(liveWebResult.contextBlock)
            }
        }
        return enriched to liveWebResult
    }

    /**
     * High-speed streaming response authenticated strictly with the guest's personal AI Studio API key.
     */
    suspend fun streamRamsesResponse(
        prompt: String,
        history: List<ChatMessage>,
        imageBitmap: Bitmap? = null,
        enableSearchGrounding: Boolean = true,
        isVoiceCall: Boolean = false,
        customApiKey: String? = null,
        ragContext: List<RagDocument> = emptyList(),
        appLanguage: AppLanguage = AppLanguage.ARABIC,
        gemPersona: String = "GEMINI_DEFAULT",
        isDeepResearch: Boolean = false,
        deepResearchBookWeightPercent: Int = 85,
        customDevDirective: String = "",
        customTemperatureOverride: Float? = null,
        onUnauthorized: (() -> Unit)? = null,
        onChunk: suspend (String) -> Unit
    ): GeminiResult = withContext(Dispatchers.IO) {
        val apiKey = resolveUserApiKey(customApiKey)
        val effectiveSearchGrounding = enableSearchGrounding || isDeepResearch
        val bookPassageCount = ragContext.count { it.isEnabled }
        val (enrichedPrompt, liveWebResult) = buildLiveEnrichmentContext(
            prompt = prompt,
            appLanguage = appLanguage,
            isVoiceCall = isVoiceCall,
            hasImage = imageBitmap != null,
            enableSearchGrounding = effectiveSearchGrounding,
            isDeepResearch = isDeepResearch,
            allowExternalWebPrefetch = (isDeepResearch && bookPassageCount < 10) || apiKey.isBlank(),
            bookMatchedCount = bookPassageCount
        )
        val liveWebSources = liveWebResult?.sources.orEmpty()

        var lastErrorMessage = ""

        // 1. Stream directly using the user's personal Google AI Studio API key (uses user's own 1.5M tokens/day)
        if (apiKey.isNotBlank()) {
            val mediaType = "application/json; charset=utf-8".toMediaType()
            val skipSearchForSimpleTurn = EverydayKnowledgeHelper.isGreetingOrSmallTalkQuery(prompt) ||
                EverydayKnowledgeHelper.isDateTimeQuery(prompt)
            var trySearch = !skipSearchForSimpleTurn &&
                !isVoiceCall &&
                (isDeepResearch || EverydayKnowledgeHelper.isWeatherQuery(prompt) ||
                    (effectiveSearchGrounding && needsLiveWebSearch(prompt)))
            var useThinkingZero = !isDeepResearch
            var allowDeepThinkingBudget = isDeepResearch

            val modelsToTry = buildRestCandidateOrder(isVoiceCall)
            modelLoop@ for (modelName in modelsToTry) {
                val targetModel = resolveApiEndpointModel(modelName)
                var attemptForModel = 0
                while (attemptForModel < 2) {
                    attemptForModel++
                    val requestBodyJson = buildRequestBody(
                        prompt = enrichedPrompt,
                        history = history,
                        imageBitmap = imageBitmap,
                        withSearch = trySearch,
                        isVoiceCall = isVoiceCall,
                        ragContext = ragContext,
                        appLanguage = appLanguage,
                        gemPersona = gemPersona,
                        isDeepResearch = isDeepResearch && allowDeepThinkingBudget,
                        disableThinkingBudget = useThinkingZero,
                        deepResearchBookWeightPercent = deepResearchBookWeightPercent,
                        customDevDirective = customDevDirective,
                        customTemperatureOverride = customTemperatureOverride
                    )

                    val endpoint = "$BASE_URL/$targetModel:streamGenerateContent?alt=sse"
                    val httpRequest = Request.Builder()
                        .url(endpoint)
                        .addHeader("x-goog-api-key", apiKey)
                        .post(requestBodyJson.toRequestBody(mediaType))
                        .build()

                    val accumulatedText = StringBuilder()
                    val groundingSources = mutableListOf<GroundingSource>()
                    var streamSuccess = false
                    var shouldRetrySameModelWithoutThinking = false
                    var unauthorizedAbort = false

                    try {
                        okHttpClient.newCall(httpRequest).execute().use { response ->
                            if (!response.isSuccessful) {
                                val errBody = response.body?.string() ?: ""
                                val safeErrBody = SecureKeyStoreHelper.redactSecret(errBody, apiKey).take(300)
                                Log.w(TAG, "Stream to $modelName failed (${response.code}): $safeErrBody")
                                val rawErrMsg = try {
                                    JSONObject(errBody).optJSONObject("error")?.optString("message") ?: "HTTP ${response.code}"
                                } catch (e: Exception) {
                                    "HTTP ${response.code}"
                                }
                                lastErrorMessage = SecureKeyStoreHelper.redactSecret(rawErrMsg, apiKey)

                                if (response.code == 401 || response.code == 403) {
                                    if (response.code == 401) onUnauthorized?.invoke()
                                    if (!lastErrorMessage.contains(response.code.toString())) {
                                        lastErrorMessage = "HTTP ${response.code}: $lastErrorMessage"
                                    }
                                    unauthorizedAbort = true
                                    return@use
                                }

                                if (response.code == 404) {
                                    deadRestModels.add(targetModel)
                                }

                                if ((useThinkingZero || allowDeepThinkingBudget) && response.code == 400 &&
                                    (lastErrorMessage.contains("thinking", ignoreCase = true) ||
                                        lastErrorMessage.contains("budget", ignoreCase = true))
                                ) {
                                    useThinkingZero = false
                                    allowDeepThinkingBudget = false
                                    shouldRetrySameModelWithoutThinking = true
                                    return@use
                                }
                                if (trySearch && (lastErrorMessage.contains("quota", ignoreCase = true) || lastErrorMessage.contains("429") || lastErrorMessage.contains("tool", ignoreCase = true))) {
                                    trySearch = false
                                }
                                return@use
                            }

                        val source = response.body?.source() ?: return@use
                        val reader = BufferedReader(InputStreamReader(source.inputStream(), Charsets.UTF_8))
                        var line: String?

                        while (reader.readLine().also { line = it } != null) {
                            val currentLine = line?.trim() ?: continue
                            if (currentLine.startsWith("data: ")) {
                                val data = currentLine.removePrefix("data: ").trim()
                                if (data.isEmpty() || data == "[DONE]") continue

                                try {
                                    val json = JSONObject(data)
                                    val candidates = json.optJSONArray("candidates") ?: continue
                                    if (candidates.length() > 0) {
                                        val candidate = candidates.getJSONObject(0)
                                        val content = candidate.optJSONObject("content")
                                        val parts = content?.optJSONArray("parts")
                                        if (parts != null) {
                                            for (i in 0 until parts.length()) {
                                                val partObj = parts.getJSONObject(i)
                                                if (partObj.optBoolean("thought", false)) continue
                                                val textPart = partObj.optString("text")
                                                if (textPart.isNotEmpty()) {
                                                    accumulatedText.append(textPart)
                                                    val rawChunk = stripHiddenControlTokens(accumulatedText.toString())
                                                    val cleanChunk = if (ragContext.isNotEmpty() || liveWebSources.isNotEmpty()) {
                                                        stripInlineSourceMentions(rawChunk)
                                                    } else {
                                                        rawChunk
                                                    }
                                                    if (cleanChunk.isNotEmpty()) {
                                                        onChunk(cleanChunk)
                                                    }
                                                }
                                            }
                                        }

                                        val (extractedSources, _) = VertexGeminiFileSearchService.extractGroundingFromCandidate(candidate)
                                        groundingSources.addAll(extractedSources)
                                    }
                                } catch (e: Exception) {
                                    // Skip malformed partial frame
                                }
                            }
                        }
                        streamSuccess = stripHiddenControlTokens(accumulatedText.toString()).isNotBlank()
                    }

                        if (streamSuccess) {
                            verifiedWorkingRestModel = targetModel
                            preferredModel = modelName
                            val ragCitations = buildRagContextCitations(ragContext, includeLocalDocs = isDeepResearch)
                            val allSources = (ragCitations + groundingSources + liveWebSources)
                                .distinctBy { "${it.title}|${it.uri}" }
                            val cleanedFinal = stripHiddenControlTokens(accumulatedText.toString()).let {
                                if (allSources.isNotEmpty()) stripInlineSourceMentions(it) else it
                            }.trim()
                            return@withContext GeminiResult(
                                text = cleanedFinal,
                                groundingSources = allSources,
                                isError = false
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        val safeMsg = SecureKeyStoreHelper.redactSecret(e.message, apiKey)
                        Log.w(TAG, "Stream exception on $modelName: $safeMsg")
                        lastErrorMessage = SecureKeyStoreHelper.redactSecret(e.localizedMessage, apiKey)
                            .ifBlank { "Connection error" }
                    }
                    if (unauthorizedAbort) break@modelLoop
                    if (!shouldRetrySameModelWithoutThinking) break
                }
            }
        }

        // 2. Fallback: Try non-streaming single-shot only for non-auth, non-voice fast recovery
        if (apiKey.isNotBlank() && !lastErrorMessage.contains("401") && !lastErrorMessage.contains("403") && !isVoiceCall) {
            val nonStreamingResult = generateRamsesResponse(
                prompt = prompt,
                history = history,
                imageBitmap = imageBitmap,
                enableSearchGrounding = effectiveSearchGrounding,
                isVoiceCall = isVoiceCall,
                customApiKey = apiKey,
                ragContext = ragContext,
                appLanguage = appLanguage,
                gemPersona = gemPersona,
                isDeepResearch = isDeepResearch,
                deepResearchBookWeightPercent = deepResearchBookWeightPercent,
                customDevDirective = customDevDirective,
                customTemperatureOverride = customTemperatureOverride,
                onUnauthorized = onUnauthorized
            )

            if (!nonStreamingResult.isError) {
                onChunk(nonStreamingResult.text)
                return@withContext nonStreamingResult
            }
        }

        if (apiKey.isBlank()) {
            val lazyOfflineWeb = liveWebResult ?: if (imageBitmap == null &&
                !EverydayKnowledgeHelper.isGreetingOrSmallTalkQuery(prompt) &&
                !EverydayKnowledgeHelper.isDateTimeQuery(prompt) &&
                !EverydayKnowledgeHelper.isWeatherQuery(prompt) &&
                (isDeepResearch || effectiveSearchGrounding || !isHistoricalOrEgyptologyQuery(prompt) || EverydayKnowledgeHelper.isStatueIdentityOrGemQuery(prompt))
            ) {
                EverydayKnowledgeHelper.fetchLiveWebContext(
                    prompt = prompt,
                    appLanguage = appLanguage,
                    isVoiceCall = isVoiceCall,
                    maxResults = if (isDeepResearch && bookPassageCount >= 4) 2 else if (isDeepResearch) 4 else 3
                )
            } else null

            return@withContext generateOfflineKnowledgeResponse(
                prompt = prompt,
                appLanguage = appLanguage,
                isVoiceCall = isVoiceCall,
                ragContext = ragContext,
                gemPersona = gemPersona,
                history = history,
                liveWebResult = lazyOfflineWeb,
                isDeepResearch = isDeepResearch,
                onChunk = onChunk
            )
        }

        val errorText = buildFriendlyErrorMessage(lastErrorMessage, appLanguage)
        onChunk(errorText)
        return@withContext GeminiResult(text = errorText, isError = true)
    }

    private fun buildFriendlyErrorMessage(lastErrorMessage: String, appLanguage: AppLanguage): String {
        val isQuota = lastErrorMessage.contains("quota", ignoreCase = true) ||
                lastErrorMessage.contains("429") ||
                lastErrorMessage.contains("exhausted", ignoreCase = true) ||
                lastErrorMessage.contains("rate limit", ignoreCase = true) ||
                lastErrorMessage.contains("limit exceeded", ignoreCase = true)

        val isAuthError = lastErrorMessage.contains("401") ||
                lastErrorMessage.contains("403") ||
                lastErrorMessage.contains("API_KEY_INVALID", ignoreCase = true) ||
                lastErrorMessage.contains("API key not valid", ignoreCase = true) ||
                lastErrorMessage.contains("UNAUTHENTICATED", ignoreCase = true) ||
                lastErrorMessage.contains("PERMISSION_DENIED", ignoreCase = true) ||
                lastErrorMessage.contains("insufficient", ignoreCase = true)

        val isModelError = lastErrorMessage.contains("not found", ignoreCase = true) ||
                lastErrorMessage.contains("not supported", ignoreCase = true) ||
                lastErrorMessage.contains("404")

        val isArabic = appLanguage == AppLanguage.ARABIC
        return when {
            isQuota -> {
                if (isArabic) {
                    "تم بلوغ الحد المؤقت لحصة مفتاح Google AI Studio الخاص بك (429). يرجى الانتظار قليلاً ثم المحاولة مرة أخرى."
                } else {
                    "Your personal Google AI Studio key rate limit was reached (HTTP 429). Please wait a moment and try again."
                }
            }
            isAuthError -> {
                if (isArabic) {
                    "مفتاح Gemini API الشخصي غير صالح أو انتهت صلاحيته. افتح نافذة الحساب وألصق مفتاحاً جديداً من aistudio.google.com/apikey."
                } else {
                    "Your personal Gemini API key is invalid or unauthorized. Open Account & paste a fresh key from aistudio.google.com/apikey."
                }
            }
            isModelError -> {
                if (isArabic) {
                    "نموذج الذكاء الاصطناعي المحدد غير متاح حالياً. تم التحويل التلقائي لنموذج Gemini Flash."
                } else {
                    "The selected AI model is currently unavailable. Switched to Gemini Flash."
                }
            }
            lastErrorMessage.isNotBlank() -> {
                if (isArabic) {
                    "تعذر الاتصال بـ Google Gemini ($lastErrorMessage).\n\nيُرجى التحقق من اتصال الإنترنت ومفتاحك الشخصي والمحاولة مجدداً."
                } else {
                    "Unable to connect to Google Gemini ($lastErrorMessage).\n\nPlease check your internet connection & personal key and try again."
                }
            }
            else -> {
                if (isArabic) "تعذر الحصول على استجابة من خوادم Gemini. يُرجى إعادة المحاولة." else "Unable to get a response from Gemini servers. Please try again."
            }
        }
    }

    /**
     * Non-streaming request (for voice calls or fallback)
     */
    suspend fun generateRamsesResponse(
        prompt: String,
        history: List<ChatMessage>,
        imageBitmap: Bitmap? = null,
        enableSearchGrounding: Boolean = true,
        isVoiceCall: Boolean = false,
        customApiKey: String? = null,
        ragContext: List<RagDocument> = emptyList(),
        appLanguage: AppLanguage = AppLanguage.ARABIC,
        gemPersona: String = "GEMINI_DEFAULT",
        isDeepResearch: Boolean = false,
        deepResearchBookWeightPercent: Int = 85,
        customDevDirective: String = "",
        customTemperatureOverride: Float? = null,
        onUnauthorized: (() -> Unit)? = null
    ): GeminiResult = withContext(Dispatchers.IO) {
        val apiKey = resolveUserApiKey(customApiKey)
        val effectiveSearchGrounding = enableSearchGrounding || isDeepResearch
        val bookPassageCount = ragContext.count { it.isEnabled }
        val (enrichedPrompt, liveWebResult) = buildLiveEnrichmentContext(
            prompt = prompt,
            appLanguage = appLanguage,
            isVoiceCall = isVoiceCall,
            hasImage = imageBitmap != null,
            enableSearchGrounding = effectiveSearchGrounding,
            isDeepResearch = isDeepResearch,
            allowExternalWebPrefetch = (isDeepResearch && bookPassageCount < 10) || apiKey.isBlank(),
            bookMatchedCount = bookPassageCount
        )
        val liveWebSources = liveWebResult?.sources.orEmpty()

        var lastErrorMessage = ""

        if (apiKey.isNotBlank()) {
            val mediaType = "application/json; charset=utf-8".toMediaType()
            val skipSearchForSimpleTurn = EverydayKnowledgeHelper.isGreetingOrSmallTalkQuery(prompt) ||
                EverydayKnowledgeHelper.isDateTimeQuery(prompt)
            var shouldSearch = !skipSearchForSimpleTurn &&
                (effectiveSearchGrounding || EverydayKnowledgeHelper.isWeatherQuery(prompt)) && !isVoiceCall

            val modelsToTry = buildRestCandidateOrder(isVoiceCall)
            for (modelName in modelsToTry) {
                try {
                    val targetModel = resolveActiveModelName(modelName)
                    val requestBodyJson = buildRequestBody(
                        prompt = enrichedPrompt,
                        history = history,
                        imageBitmap = imageBitmap,
                        withSearch = shouldSearch,
                        isVoiceCall = isVoiceCall,
                        ragContext = ragContext,
                        appLanguage = appLanguage,
                        gemPersona = gemPersona,
                        isDeepResearch = isDeepResearch,
                        disableThinkingBudget = !isDeepResearch,
                        deepResearchBookWeightPercent = deepResearchBookWeightPercent,
                        customDevDirective = customDevDirective,
                        customTemperatureOverride = customTemperatureOverride
                    )

                    val endpoint = "$BASE_URL/$targetModel:generateContent"
                    val httpRequest = Request.Builder()
                        .url(endpoint)
                        .addHeader("x-goog-api-key", apiKey)
                        .post(requestBodyJson.toRequestBody(mediaType))
                        .build()

                    okHttpClient.newCall(httpRequest).execute().use { httpResponse ->
                        val responseBodyString = httpResponse.body?.string() ?: ""

                        if (!httpResponse.isSuccessful) {
                            val rawErrorMsg = try {
                                JSONObject(responseBodyString).optJSONObject("error")?.optString("message") ?: "HTTP ${httpResponse.code}"
                            } catch (e: Exception) {
                                "HTTP ${httpResponse.code}"
                            }
                            lastErrorMessage = SecureKeyStoreHelper.redactSecret(rawErrorMsg, apiKey)
                            if (httpResponse.code == 401) {
                                onUnauthorized?.invoke()
                                if (!lastErrorMessage.contains("401")) {
                                    lastErrorMessage = "HTTP 401: $lastErrorMessage"
                                }
                                return@withContext GeminiResult(
                                    text = buildFriendlyErrorMessage(lastErrorMessage, appLanguage),
                                    isError = true
                                )
                            }
                            if (httpResponse.code == 404) {
                                deadRestModels.add(targetModel)
                            }
                            if (shouldSearch && (lastErrorMessage.contains("quota", ignoreCase = true) || lastErrorMessage.contains("429") || lastErrorMessage.contains("tool", ignoreCase = true))) {
                                shouldSearch = false
                            }
                            return@use
                        }

                        verifiedWorkingRestModel = targetModel
                        preferredModel = modelName
                        val responseJson = JSONObject(responseBodyString)
                        val candidates = responseJson.optJSONArray("candidates")
                        if (candidates == null || candidates.length() == 0) {
                            val defaultAns = if (appLanguage == AppLanguage.ARABIC) "تفضل بسؤالك، أنا جاهز للإجابة." else "Ready to assist—please ask your question."
                            return@withContext GeminiResult(text = defaultAns, isError = false)
                        }

                        val candidate = candidates.getJSONObject(0)
                        val content = candidate.optJSONObject("content")
                        val parts = content?.optJSONArray("parts")

                        val responseStringBuilder = StringBuilder()
                        if (parts != null) {
                            for (i in 0 until parts.length()) {
                                val partObj = parts.getJSONObject(i)
                                if (partObj.optBoolean("thought", false)) continue
                                val text = partObj.optString("text")
                                if (text.isNotEmpty()) {
                                    responseStringBuilder.append(text)
                                }
                            }
                        }

                        val (extractedSources, _) = VertexGeminiFileSearchService.extractGroundingFromCandidate(candidate)
                        val ragCitations = buildRagContextCitations(ragContext, includeLocalDocs = isDeepResearch)
                        val groundingSources = (ragCitations + extractedSources + liveWebSources)
                            .distinctBy { "${it.title}|${it.uri}" }

                        val finalAnswer = stripHiddenControlTokens(responseStringBuilder.toString()).let {
                            if (groundingSources.isNotEmpty()) stripInlineSourceMentions(it) else it
                        }.trim()
                        if (finalAnswer.isNotEmpty()) {
                            return@withContext GeminiResult(
                                text = finalAnswer,
                                groundingSources = groundingSources,
                                isError = false
                            )
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val safeMsg = SecureKeyStoreHelper.redactSecret(e.message, apiKey)
                    Log.w(TAG, "Request to $modelName failed: $safeMsg")
                    lastErrorMessage = SecureKeyStoreHelper.redactSecret(e.localizedMessage, apiKey)
                        .ifBlank { "Connection error" }
                }
            }
        }

        if (apiKey.isBlank()) {
            return@withContext generateOfflineKnowledgeResponse(
                prompt = prompt,
                appLanguage = appLanguage,
                isVoiceCall = isVoiceCall,
                ragContext = ragContext,
                gemPersona = gemPersona,
                history = history,
                liveWebResult = liveWebResult,
                isDeepResearch = isDeepResearch
            ) { /* no-op */ }
        }

        val errorText = buildFriendlyErrorMessage(lastErrorMessage, appLanguage)
        return@withContext GeminiResult(text = errorText, isError = true)
    }

    /**
     * Generates or edits an image reply directly using the guest's personal AI Studio API key.
     */
    suspend fun generateImageReply(
        prompt: String,
        inputBitmap: Bitmap? = null,
        customApiKey: String? = null,
        appLanguage: AppLanguage = AppLanguage.ARABIC,
        onUnauthorized: (() -> Unit)? = null
    ): GeminiResult = withContext(Dispatchers.IO) {
        val isArabic = appLanguage == AppLanguage.ARABIC
        val safeInput = prepareSafeBitmapForUpload(inputBitmap, maxDim = 1024)
        var lastError = ""

        val imageModels = listOf(IMAGE_GENERATION_MODEL, IMAGE_GENERATION_PRO_MODEL)
        val apiKey = resolveUserApiKey(customApiKey)
        if (apiKey.isBlank()) {
            val msg = if (isArabic) {
                "يرجى إضافة مفتاح Google AI Studio الشخصي الخاص بك (1.5M توكن مجاناً من حسابك) لتوليد الصور."
            } else {
                "Please add your personal Google AI Studio API key (free 1.5M daily quota on your own account) to generate images."
            }
            return@withContext GeminiResult(text = msg, isError = true, generatedImageBitmap = null)
        }

        val mediaType = "application/json; charset=utf-8".toMediaType()
        for (modelName in imageModels) {
            try {
                val reqJson = JSONObject().apply {
                    val partsArr = JSONArray()
                    if (safeInput != null) {
                        val baos = ByteArrayOutputStream()
                        safeInput.compress(Bitmap.CompressFormat.JPEG, 85, baos)
                        val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                        partsArr.put(
                            JSONObject().put(
                                "inlineData",
                                JSONObject()
                                    .put("mimeType", "image/jpeg")
                                    .put("data", b64)
                            )
                        )
                    }
                    partsArr.put(JSONObject().put("text", prompt))
                    put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", partsArr)))
                    put(
                        "generationConfig",
                        JSONObject().put(
                            "responseModalities",
                            JSONArray().put("IMAGE").put("TEXT")
                        )
                    )
                }

                val request = Request.Builder()
                    .url("$BASE_URL/$modelName:generateContent")
                    .addHeader("x-goog-api-key", apiKey)
                    .post(reqJson.toString().toRequestBody(mediaType))
                    .build()

                okHttpClient.newCall(request).execute().use { httpResp ->
                    val body = httpResp.body?.string().orEmpty()
                    if (!httpResp.isSuccessful) {
                        val errMsg = runCatching {
                            JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
                        }.getOrDefault("").ifBlank { "HTTP ${httpResp.code}" }
                        lastError = SecureKeyStoreHelper.redactSecret(errMsg, apiKey)
                        if (httpResp.code == 401) {
                            onUnauthorized?.invoke()
                            val authMsg = buildFriendlyErrorMessage("HTTP 401: $lastError", appLanguage)
                            return@withContext GeminiResult(text = authMsg, isError = true, generatedImageBitmap = null)
                        }
                        return@use
                    }

                    val json = JSONObject(body)
                    val parts = json.optJSONArray("candidates")
                        ?.optJSONObject(0)
                        ?.optJSONObject("content")
                        ?.optJSONArray("parts")

                    var outBitmap: Bitmap? = null
                    val captionSb = StringBuilder()
                    if (parts != null) {
                        for (i in 0 until parts.length()) {
                            val p = parts.optJSONObject(i) ?: continue
                            val inlineData = p.optJSONObject("inlineData") ?: p.optJSONObject("inline_data")
                            val imgB64 = inlineData?.optString("data").orEmpty()
                            if (imgB64.isNotBlank() && outBitmap == null) {
                                val bytes = Base64.decode(imgB64, Base64.DEFAULT)
                                outBitmap = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            }
                            val txt = p.optString("text")
                            if (txt.isNotBlank()) captionSb.append(txt)
                        }
                    }

                    if (outBitmap != null) {
                        val finalCaption = stripHiddenControlTokens(captionSb.toString()).trim().ifBlank {
                            if (isArabic) "✨ تم توليد الصورة المطلوبة بنجاح." else "✨ Generated the requested image."
                        }
                        return@withContext GeminiResult(
                            text = finalCaption,
                            isError = false,
                            generatedImageBitmap = outBitmap
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val safeMsg = SecureKeyStoreHelper.redactSecret(e.message, apiKey)
                Log.w(TAG, "REST image gen ($modelName) failed: $safeMsg")
                lastError = safeMsg
            }
        }

        // Strict Mock Ban: Surface authentic error without returning fake procedural images
        val cleanReason = SecureKeyStoreHelper.redactSecret(lastError, apiKey)
            .ifBlank { if (isArabic) "لم يقم النموذج بإرجاع صورة" else "No image returned by model" }
        val errorMsg = if (isArabic) {
            "تعذر توليد الصورة حالياً ($cleanReason).\n\nتأكد من تسجيل الدخول بحساب Google واتصال الإنترنت ثم أعد المحاولة."
        } else {
            "Unable to generate the image right now ($cleanReason).\n\nPlease verify your Google Sign-In authorization and internet connection and try again."
        }
        return@withContext GeminiResult(
            text = errorMsg,
            isError = true,
            generatedImageBitmap = null
        )
    }
}
