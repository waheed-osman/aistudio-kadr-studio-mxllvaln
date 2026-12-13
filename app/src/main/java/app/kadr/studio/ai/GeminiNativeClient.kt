package app.kadr.studio.ai

import android.util.Base64
import app.kadr.studio.model.CharacterProfile
import app.kadr.studio.model.CinemaVoiceName
import app.kadr.studio.model.DialogueLanguage
import app.kadr.studio.model.ModelConfig
import app.kadr.studio.model.ProductionPlan
import app.kadr.studio.model.ProductionScene
import app.kadr.studio.model.StudioCatalog
import app.kadr.studio.model.UploadedCharacterPhoto
import app.kadr.studio.model.VideoReferenceData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class ConnectionTestResult(
    val ok: Boolean,
    val message: String,
    val discoveredModels: List<String> = emptyList()
)

/** خطأ HTTP من Gemini مع معلومات إعادة المحاولة (429 = حد الاستخدام المجاني). */
class GeminiHttpException(
    val status: Int,
    val retryAfterSec: Int?,
    val daily: Boolean,
    message: String
) : IllegalStateException(message)

class GeminiNativeClient {
    companion object {
        const val GOOGLE_AI_STUDIO_NAME = "Google AI Studio AI"
        const val DEFAULT_FREE_TEXT_MODEL = "gemini-2.5-flash"
        const val DEFAULT_FREE_TTS_MODEL = "gemini-2.5-flash-preview-tts"
        private val FREE_TEXT_FALLBACKS = listOf(
            "gemini-2.5-flash",
            "gemini-4-hydrogen",
            "gemini-2.5-flash-lite",
            "gemini-2.0-flash"
        )
        private val FREE_TTS_FALLBACKS = listOf(
            "gemini-2.5-flash-preview-tts",
            "gemini-3.8-flash-lite-tts",
            "gemini-3.8-flash-tts"
        )
        private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
    }

    @Volatile
    private var cachedAutoFreeTextModel: String? = null

    @Volatile
    private var cachedAutoFreeTtsModel: String? = null

    private fun resolveTextCandidates(config: ModelConfig): List<String> {
        val custom = config.textModel.removePrefix("models/").trim()
        if (custom.isNotEmpty()) return listOf(custom)
        val cached = cachedAutoFreeTextModel
        return if (cached != null) listOf(cached) + FREE_TEXT_FALLBACKS.filter { it != cached } else FREE_TEXT_FALLBACKS
    }

    private fun resolveVisualCandidates(config: ModelConfig): List<String> {
        val vis = config.visualModel.removePrefix("models/").trim()
        if (vis.isNotEmpty()) return listOf(vis)
        return resolveTextCandidates(config)
    }

    private fun resolveTtsCandidates(config: ModelConfig): List<String> {
        val custom = config.ttsModel.removePrefix("models/").trim()
        if (custom.isNotEmpty()) return listOf(custom)
        val cached = cachedAutoFreeTtsModel
        return if (cached != null) listOf(cached) + FREE_TTS_FALLBACKS.filter { it != cached } else FREE_TTS_FALLBACKS
    }

    private fun languageDirective(lang: DialogueLanguage, custom: String): String =
        when (lang) {
            DialogueLanguage.EGYPTIAN ->
                "Write all narrative prose, titles, dramatic descriptions, and spoken dialogue in natural warm Egyptian Arabic (العامية المصرية)."
            DialogueLanguage.MSA ->
                "Write all narrative prose, titles, dramatic descriptions, and spoken dialogue in eloquent Modern Standard Arabic (العربية الفصحى)."
            DialogueLanguage.GULF ->
                "Write all narrative prose and spoken dialogue in natural Gulf Arabic dialect (العامية الخليجية)."
            DialogueLanguage.LEVANTINE ->
                "Write all narrative prose and spoken dialogue in natural Levantine Arabic dialect (العامية الشامية)."
            DialogueLanguage.ENGLISH ->
                "Write all narrative prose, titles, dramatic descriptions, and spoken dialogue in expressive English."
            DialogueLanguage.CUSTOM -> {
                val c = custom.trim().ifEmpty { "العامية المصرية" }
                "Write all narrative prose, dramatic descriptions, and spoken dialogue in: $c."
            }
        }

    private fun ttsDirective(lang: DialogueLanguage, custom: String): String =
        when (lang) {
            DialogueLanguage.EGYPTIAN -> "Natural Egyptian Arabic dialect (العامية المصرية) voice acting"
            DialogueLanguage.MSA -> "Eloquent Modern Standard Arabic narration"
            DialogueLanguage.GULF -> "Natural Gulf Arabic dialect voice acting"
            DialogueLanguage.LEVANTINE -> "Natural Levantine Arabic dialect voice acting"
            DialogueLanguage.ENGLISH -> "Natural cinematic English voiceover"
            DialogueLanguage.CUSTOM -> "Expressive spoken performance in ${custom.trim().ifEmpty { "Egyptian Arabic" }}"
        }

    private fun postGemini(apiKey: String, model: String, body: JSONObject): JSONObject {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isEmpty()) {
            throw IllegalStateException("الصق مفتاح Google AI Studio المجاني في خانة المفتاح بالإعدادات أولاً.")
        }
        val cleanModel = model.removePrefix("models/").trim()
        val endpoint = "$BASE_URL/$cleanModel:generateContent?key=$trimmedKey"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 90_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }

        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
            writer.write(body.toString())
        }

        val status = conn.responseCode
        val stream = if (status in 200..299) conn.inputStream else conn.errorStream
        val rawText = if (stream != null) {
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
        } else {
            ""
        }
        if (status !in 200..299) {
            val errMsg = try {
                JSONObject(rawText).optJSONObject("error")?.optString("message") ?: rawText
            } catch (_: Exception) {
                rawText
            }
            val retry = Regex("\"retryDelay\"\\s*:\\s*\"(\\d+)").find(rawText)?.groupValues?.get(1)?.toIntOrNull()
                ?: Regex("retry in ([0-9]+)").find(errMsg)?.groupValues?.get(1)?.toIntOrNull()
            val daily = status == 429 && (rawText.contains("PerDay", ignoreCase = true) || rawText.contains("per day", ignoreCase = true))
            throw GeminiHttpException(status, retry, daily, "خطأ من Google AI Studio ($status · $cleanModel): ${errMsg.take(220)}")
        }
        return JSONObject(rawText)
    }

    private fun postGeminiWithCandidates(
        apiKey: String,
        candidates: List<String>,
        body: JSONObject,
        isTts: Boolean = false
    ): Pair<String, JSONObject> {
        var lastError: Exception? = null
        for (model in candidates) {
            try {
                val res = postGemini(apiKey, model, body)
                if (isTts) {
                    cachedAutoFreeTtsModel = model
                } else {
                    cachedAutoFreeTextModel = model
                }
                return model to res
            } catch (e: Exception) {
                lastError = e
                // If key itself is invalid/unauthorized, fail fast without hammering other models
                val msg = e.message.orEmpty()
                if (msg.contains("API_KEY_INVALID", ignoreCase = true) ||
                    msg.contains("(400 ", ignoreCase = false) && msg.contains("API key", ignoreCase = true) ||
                    msg.contains("(401 ", ignoreCase = false) ||
                    msg.contains("(403 ", ignoreCase = false)
                ) {
                    throw e
                }
            }
        }
        throw (lastError ?: IllegalStateException("تعذر الاتصال بنماذج Google AI Studio."))
    }

    suspend fun fetchGoogleAiStudioModels(apiKey: String): List<String> = withContext(Dispatchers.IO) {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isEmpty()) {
            throw IllegalStateException("الصق مفتاح Google AI Studio المجاني أولاً.")
        }
        val endpoint = "$BASE_URL?key=$trimmedKey&pageSize=100"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
        }
        val status = conn.responseCode
        val stream = if (status in 200..299) conn.inputStream else conn.errorStream
        val raw = if (stream != null) BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() } else ""
        if (status !in 200..299) {
            val errMsg = try {
                JSONObject(raw).optJSONObject("error")?.optString("message") ?: raw
            } catch (_: Exception) {
                raw
            }
            throw IllegalStateException("فشل جلب النماذج ($status): ${errMsg.take(180)}")
        }
        val arr = JSONObject(raw).optJSONArray("models") ?: return@withContext emptyList()
        val result = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val name = obj.optString("name", "").removePrefix("models/").trim()
            val methods = obj.optJSONArray("supportedGenerationMethods")
            var supportsGen = false
            if (methods != null) {
                for (j in 0 until methods.length()) {
                    if (methods.optString(j) == "generateContent") {
                        supportsGen = true
                        break
                    }
                }
            }
            if (name.isNotEmpty() && supportsGen && name.contains("gemini", ignoreCase = true)) {
                result.add(name)
            }
        }
        result.sortedByDescending { it.contains("flash", ignoreCase = true) }
    }

    private fun extractFirstText(response: JSONObject): String {
        val candidates = response.optJSONArray("candidates") ?: return ""
        if (candidates.length() == 0) return ""
        val parts = candidates.getJSONObject(0)
            .optJSONObject("content")
            ?.optJSONArray("parts") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val txt = parts.getJSONObject(i).optString("text", "")
            if (txt.isNotEmpty()) sb.append(txt)
        }
        return sb.toString().trim()
    }

    private fun cleanJsonBlock(raw: String): String {
        return raw
            .replace(Regex("^```json\\s*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^```\\s*"), "")
            .replace(Regex("```\\s*$"), "")
            .trim()
    }

    suspend fun testConnection(apiKey: String, config: ModelConfig): ConnectionTestResult =
        withContext(Dispatchers.IO) {
            try {
                val start = System.currentTimeMillis()
                val pingBody = JSONObject().apply {
                    put("contents", JSONArray().apply {
                        put(JSONObject().apply {
                            put("role", "user")
                            put("parts", JSONArray().apply {
                                put(JSONObject().put("text", "Reply with OK."))
                            })
                        })
                    })
                }

                val textCandidates = resolveTextCandidates(config)
                val (usedTextModel, res) = postGeminiWithCandidates(apiKey, textCandidates, pingBody)
                val reply = extractFirstText(res)
                if (reply.isBlank()) {
                    return@withContext ConnectionTestResult(false, "النموذج $usedTextModel لم يرجع استجابة.")
                }

                val customVisual = config.visualModel.removePrefix("models/").trim()
                if (customVisual.isNotEmpty() && customVisual != usedTextModel) {
                    postGemini(apiKey, customVisual, pingBody)
                }

                val liveModels = runCatching { fetchGoogleAiStudioModels(apiKey) }.getOrDefault(emptyList())
                val ttsLabel = config.ttsModel.removePrefix("models/").trim().ifEmpty { DEFAULT_FREE_TTS_MODEL }
                val ms = System.currentTimeMillis() - start
                ConnectionTestResult(
                    ok = true,
                    message = "تم الاتصال بنجاح عبر Google AI Studio ($usedTextModel · ${ms}ms · الصوت: $ttsLabel)",
                    discoveredModels = liveModels
                )
            } catch (e: Exception) {
                ConnectionTestResult(false, e.message ?: "فشل اختبار الاتصال بـ Google AI Studio.")
            }
        }

    suspend fun inventIdea(
        apiKey: String,
        config: ModelConfig,
        genre: String,
        tone: String,
        language: DialogueLanguage,
        customLanguage: String
    ): String = withContext(Dispatchers.IO) {
        val prompt = """
            ابتكر فكرة فيلم قصير متحرك مميزة ومبتكرة في 3 جمل واضحة باللغة المطلوبة:
            - التصنيف: $genre
            - النبرة: $tone
            - اللغة/اللهجة: ${languageDirective(language, customLanguage)}
            أعد نص الفكرة فقط بدون مقدمات أو عناوين.
        """.trimIndent()

        val body = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", prompt)))
            }))
        }
        val (_, res) = postGeminiWithCandidates(apiKey, resolveTextCandidates(config), body)
        extractFirstText(res).ifBlank { StudioCatalog.starters[0].story }
    }

    suspend fun refineScene(
        apiKey: String,
        config: ModelConfig,
        plan: ProductionPlan,
        scene: ProductionScene,
        instruction: String
    ): ProductionScene = withContext(Dispatchers.IO) {
        val prompt = """
            You are revising scene #${scene.sceneNumber} of animated film "${plan.projectTitle}".
            ${languageDirective(plan.dialogueLanguage, plan.customLanguage)}
            Director refinement instruction: $instruction

            Current scene:
            - title: ${scene.title}
            - dramaticDescription: ${scene.dramaticDescription}
            - arabicScript: ${scene.arabicScript}
            - shotType: ${scene.shotType}
            - cameraMovement: ${scene.cameraMovement}
            - masterPromptEn: ${scene.masterPromptEn}

            Return STRICT VALID JSON with keys:
            {"title":"...","dramaticDescription":"...","arabicScript":"...","speaker":"...","shotType":"...","cameraMovement":"...","masterPromptEn":"...","durationSeconds":${scene.durationSeconds}}
        """.trimIndent()

        val body = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", prompt)))
            }))
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
            })
        }

        val (_, res) = postGeminiWithCandidates(apiKey, resolveTextCandidates(config), body)
        val obj = JSONObject(cleanJsonBlock(extractFirstText(res)))
        val nextScript = obj.optString("arabicScript", scene.arabicScript)
        scene.copy(
            title = obj.optString("title", scene.title),
            dramaticDescription = obj.optString("dramaticDescription", scene.dramaticDescription),
            arabicScript = nextScript,
            hasDialogue = nextScript.isNotBlank(),
            speaker = obj.optString("speaker", scene.speaker),
            shotType = obj.optString("shotType", scene.shotType),
            cameraMovement = obj.optString("cameraMovement", scene.cameraMovement),
            masterPromptEn = obj.optString("masterPromptEn", scene.masterPromptEn),
            durationSeconds = obj.optInt("durationSeconds", scene.durationSeconds).coerceIn(4, 15),
            generatedWavPath = if (nextScript != scene.arabicScript) null else scene.generatedWavPath
        )
    }

    suspend fun generateProductionPlan(
        apiKey: String,
        config: ModelConfig,
        story: String,
        genre: String,
        tone: String,
        narratorPerspective: String,
        theme: String,
        settingWorld: String,
        animationStyle: String,
        visualStyle: String,
        sceneCount: Int,
        language: DialogueLanguage,
        customLanguage: String,
        characterPhotos: List<UploadedCharacterPhoto>,
        existingCharacters: List<CharacterProfile>,
        videoRef: VideoReferenceData?
    ): ProductionPlan = withContext(Dispatchers.IO) {
        val parts = JSONArray()

        val charNames = existingCharacters.joinToString(", ") { "${it.name} (${it.role})" }
        val videoHint = if (videoRef != null) {
            if (videoRef.mode == "edit") {
                "The user attached an existing video (${videoRef.fileName}, ${videoRef.durationSeconds}s) to EDIT/DUB/ENHANCE with instruction: '${videoRef.editInstruction}'."
            } else {
                "The user attached a reference video (${videoRef.fileName}) to inspire the pacing, mood, and story of a brand new animated film."
            }
        } else ""

        val prompt = """
            You are an award-winning animated film writer, director, and producer.
            ${languageDirective(language, customLanguage)}

            Build a complete connected animated film production plan with EXACTLY $sceneCount sequential scenes based on:
            - Story Premise: $story
            - Genre: $genre | Tone: $tone | Perspective: $narratorPerspective
            - Theme: $theme | World/Setting: $settingWorld
            - Animation Style: $animationStyle | Lighting/Palette: $visualStyle
            - Existing Character hints: $charNames
            $videoHint

            Return STRICT VALID JSON (no markdown) matching this schema:
            {
              "projectTitle": "string",
              "projectTitleEn": "string",
              "logline": "string",
              "fullStoryNarrative": "4-6 sentences full story",
              "directorWelcomeNote": "short note",
              "visualStyleEn": "detailed English consistency style prompt",
              "colorPaletteSummary": "string",
              "cameraPackage": "string",
              "audioSignature": "string",
              "characters": [
                {
                  "name": "string",
                  "role": "string",
                  "visualAnchorEn": "detailed visual consistency description in English",
                  "voiceProfile": "Arabic voice description",
                  "defaultVoice": "Charon | Fenrir | Kore | Zephyr | Puck"
                }
              ],
              "scenes": [
                {
                  "sceneNumber": 1,
                  "title": "string",
                  "slugline": "EXT. LOCATION - TIME",
                  "durationSeconds": 6,
                  "dramaticDescription": "2-3 sentences dramatic scene action in target language",
                  "shotType": "Medium Shot | Wide Shot | Close-Up",
                  "cameraMovement": "Slow Push-In | Pan Right | Pull-Out | Orbit",
                  "angle": "Eye-level | Low Angle | High Wide",
                  "lensAndFraming": "35mm · 16:9",
                  "motionDirection": "push-in | pull-out | left | right | tilt-up | tilt-down | orbit | static",
                  "masterPromptEn": "Detailed English visual frame prompt including character visualAnchorEn and environment",
                  "lightingAndPalette": "string",
                  "hasDialogue": true,
                  "speaker": "character name or narrator",
                  "deliveryType": "حوار تمثيلي | تعليق صوتي",
                  "arabicScript": "Natural spoken line in the requested dialect/language",
                  "vocalToneAndEmotion": "string",
                  "ambientSfx": "string",
                  "musicMoodAndGenre": "string",
                  "vfxAndPost": "string",
                  "colorGrade": "teal-amber | indigo-gold | noir-mono | warm-kodak | sci-fi-cyan",
                  "atmosphereEffect": "sand | rain | mist | embers | stars | none",
                  "suggestedVoice": "Charon | Fenrir | Kore | Zephyr | Puck"
                }
              ]
            }
        """.trimIndent()

        parts.put(JSONObject().put("text", prompt))

        characterPhotos.take(4).forEach { cp ->
            val b64 = cp.dataUrl.substringAfter("base64,", "")
            if (b64.isNotEmpty()) {
                parts.put(JSONObject().apply {
                    put("inlineData", JSONObject().apply {
                        put("mimeType", "image/jpeg")
                        put("data", b64)
                    })
                })
            }
        }
        videoRef?.keyframesBase64?.take(4)?.forEach { b64 ->
            if (b64.isNotEmpty()) {
                parts.put(JSONObject().apply {
                    put("inlineData", JSONObject().apply {
                        put("mimeType", "image/jpeg")
                        put("data", b64)
                    })
                })
            }
        }

        val body = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", parts)
            }))
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
            })
        }

        val (_, res) = postGeminiWithCandidates(apiKey, resolveTextCandidates(config), body)
        val jsonText = cleanJsonBlock(extractFirstText(res))
        val obj = JSONObject(jsonText)

        val parsedChars = mutableListOf<CharacterProfile>()
        val cArr = obj.optJSONArray("characters") ?: JSONArray()
        for (i in 0 until cArr.length()) {
            val c = cArr.getJSONObject(i)
            val vName = c.optString("defaultVoice", "Charon")
            val matchingPhoto = characterPhotos.getOrNull(i)?.dataUrl
                ?: existingCharacters.getOrNull(i)?.referenceImageDataUrl
            parsedChars.add(
                CharacterProfile(
                    name = c.optString("name", "بطل ${i + 1}"),
                    role = c.optString("role", "شخصية رئيسية"),
                    visualAnchorEn = c.optString("visualAnchorEn", ""),
                    voiceProfile = c.optString("voiceProfile", "صوت درامي"),
                    defaultVoice = CinemaVoiceName.entries.firstOrNull {
                        it.voiceId.equals(vName, ignoreCase = true)
                    } ?: CinemaVoiceName.CHARON,
                    referenceImageDataUrl = matchingPhoto
                )
            )
        }

        val parsedScenes = mutableListOf<ProductionScene>()
        val sArr = obj.optJSONArray("scenes") ?: JSONArray()
        var cursorSec = 0
        for (i in 0 until sArr.length()) {
            val s = sArr.getJSONObject(i)
            val dur = s.optInt("durationSeconds", 6).coerceIn(4, 15)
            val startStr = "%02d:%02d".format(cursorSec / 60, cursorSec % 60)
            cursorSec += dur
            val endStr = "%02d:%02d".format(cursorSec / 60, cursorSec % 60)
            val vName = s.optString("suggestedVoice", "Charon")

            parsedScenes.add(
                ProductionScene(
                    sceneNumber = i + 1,
                    title = s.optString("title", "المشهد ${i + 1}"),
                    slugline = s.optString("slugline", "EXT. SCENE - DAY"),
                    timecode = "$startStr – $endStr",
                    durationSeconds = dur,
                    dramaticDescription = s.optString("dramaticDescription", ""),
                    shotType = s.optString("shotType", "Medium Shot"),
                    cameraMovement = s.optString("cameraMovement", "Slow Push-In"),
                    angle = s.optString("angle", "Eye-level"),
                    lensAndFraming = s.optString("lensAndFraming", "35mm · 16:9"),
                    motionDirection = s.optString("motionDirection", "push-in"),
                    masterPromptEn = s.optString("masterPromptEn", story),
                    lightingAndPalette = s.optString("lightingAndPalette", visualStyle),
                    hasDialogue = s.optBoolean("hasDialogue", true),
                    speaker = s.optString("speaker", parsedChars.firstOrNull()?.name ?: "الراوي"),
                    deliveryType = s.optString("deliveryType", "حوار تمثيلي"),
                    arabicScript = s.optString("arabicScript", ""),
                    vocalToneAndEmotion = s.optString("vocalToneAndEmotion", "معبّر"),
                    ambientSfx = s.optString("ambientSfx", ""),
                    musicMoodAndGenre = s.optString("musicMoodAndGenre", ""),
                    vfxAndPost = s.optString("vfxAndPost", ""),
                    colorGrade = s.optString("colorGrade", "teal-amber"),
                    atmosphereEffect = s.optString("atmosphereEffect", "mist"),
                    selectedVoice = CinemaVoiceName.entries.firstOrNull {
                        it.voiceId.equals(vName, ignoreCase = true)
                    } ?: CinemaVoiceName.CHARON
                )
            )
        }

        val mode = when {
            videoRef != null && videoRef.mode == "edit" -> "video-edit"
            videoRef != null -> "video-reference"
            characterPhotos.isNotEmpty() -> "characters"
            else -> "text"
        }

        ProductionPlan(
            id = "film_${System.currentTimeMillis()}",
            projectTitle = obj.optString("projectTitle", "فيلم جديد"),
            projectTitleEn = obj.optString("projectTitleEn", "Animated Film"),
            logline = obj.optString("logline", story.take(120)),
            fullStoryNarrative = obj.optString("fullStoryNarrative", story),
            animationStyle = animationStyle,
            genre = genre,
            tone = tone,
            narratorPerspective = narratorPerspective,
            dialogueLanguage = language,
            customLanguage = customLanguage,
            theme = theme,
            settingWorld = settingWorld,
            directorWelcomeNote = obj.optString("directorWelcomeNote", "خطة متكاملة جاهزة للرسم والتحريك."),
            storyInput = story,
            visualStyleEn = obj.optString("visualStyleEn", "3D storybook animation, warm lighting"),
            colorPaletteSummary = obj.optString("colorPaletteSummary", visualStyle),
            cameraPackage = obj.optString("cameraPackage", "ARRI Alexa · 35mm"),
            audioSignature = obj.optString("audioSignature", "حوار معبّر مع موسيقى هادئة"),
            characters = parsedChars,
            scenes = parsedScenes,
            characterPhotos = characterPhotos,
            sourceMode = mode
        )
    }

    suspend fun generateCharacterPortraitSvg(
        apiKey: String,
        config: ModelConfig,
        character: CharacterProfile,
        animationStyle: String,
        visualStyleEn: String
    ): String = withContext(Dispatchers.IO) {
        val prompt = """
            Generate a clean, rich animated character portrait SVG (<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 512 512" width="512" height="512">).
            Character: ${character.name} (${character.role})
            Visual description: ${character.visualAnchorEn}
            Animation style: $animationStyle | Style: $visualStyleEn
            Include radial/linear gradients, expressive face, eyes, hair/headwear, shoulders/clothing, soft rim light.
            Output ONLY raw valid <svg>...</svg> markup with NO markdown backticks.
        """.trimIndent()

        val body = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", prompt)))
            }))
        }
        val (_, res) = postGeminiWithCandidates(apiKey, resolveVisualCandidates(config), body)
        val raw = extractFirstText(res)
        extractSvg(raw) ?: fallbackCharacterSvg()
    }

    suspend fun generateSceneStoryboardSvg(
        apiKey: String,
        config: ModelConfig,
        scene: ProductionScene,
        visualStyleEn: String,
        animationStyle: String
    ): String = withContext(Dispatchers.IO) {
        val prompt = """
            Create a layered cinematic 16:9 animated storyboard SVG (<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1280 720" width="1280" height="720">).
            Scene #${scene.sceneNumber}: ${scene.title}
            Description: ${scene.dramaticDescription}
            Visual Prompt: ${scene.masterPromptEn}
            Lighting & Style: $animationStyle · ${scene.lightingAndPalette} · $visualStyleEn
            Use rich layered <defs> gradients, sky/atmosphere background, architectural/nature silhouettes, central animated characters/subjects, warm highlights, cinematic depth.
            Output ONLY raw valid <svg>...</svg> markup with NO markdown fences and NO external URLs.
        """.trimIndent()

        val body = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", prompt)))
            }))
        }
        val (_, res) = postGeminiWithCandidates(apiKey, resolveVisualCandidates(config), body)
        val raw = extractFirstText(res)
        extractSvg(raw) ?: fallbackSceneSvg()
    }

    suspend fun generateSceneVoiceWav(
        apiKey: String,
        config: ModelConfig,
        scene: ProductionScene,
        voice: CinemaVoiceName,
        language: DialogueLanguage,
        customLanguage: String,
        outputDir: File
    ): String = withContext(Dispatchers.IO) {
        val spokenText = scene.arabicScript.trim()
        if (spokenText.isEmpty()) {
            throw IllegalStateException("المشهد لا يحتوي على نص حوار لتوليد الصوت.")
        }

        val prompt = """
            Perform the following spoken line in ${ttsDirective(language, customLanguage)} with emotion (${scene.vocalToneAndEmotion}, ${scene.deliveryType}):
            $spokenText
        """.trimIndent()

        val body = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", prompt)))
            }))
            put("generationConfig", JSONObject().apply {
                put("responseModalities", JSONArray().put("AUDIO"))
                put("speechConfig", JSONObject().apply {
                    put("voiceConfig", JSONObject().apply {
                        put("prebuiltVoiceConfig", JSONObject().apply {
                            put("voiceName", voice.voiceId)
                        })
                    })
                })
            })
        }

        // حد الاستخدام المجاني للصوت ضيّق: عند 429 ننتظر المدة التي تطلبها Google ونعيد حتى 3 مرات،
        // وإن كان الحد يومياً نتوقف برسالة واضحة بدل الإلحاح.
        var attempt = 0
        var pair: Pair<String, JSONObject>? = null
        while (pair == null) {
            try {
                pair = postGeminiWithCandidates(apiKey, resolveTtsCandidates(config), body, isTts = true)
            } catch (e: GeminiHttpException) {
                if (e.status != 429) throw e
                if (e.daily) {
                    throw GeminiHttpException(429, null, true,
                        "وصل مفتاحك للحد اليومي المجاني لتوليد الصوت. كمّل غداً، أو استخدم مفتاحاً من حساب جوجل آخر، أو غيّر نموذج الصوت من إعدادات المفتاح.")
                }
                attempt++
                if (attempt > 3) throw e
                kotlinx.coroutines.delay(((e.retryAfterSec ?: 20).coerceIn(5, 60) + 1) * 1000L)
            }
        }
        val (usedTtsModel, res) = pair!!
        val parts = res.optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")

        var audioB64 = ""
        if (parts != null) {
            for (i in 0 until parts.length()) {
                val inline = parts.getJSONObject(i).optJSONObject("inlineData")
                if (inline != null && inline.optString("data").isNotEmpty()) {
                    audioB64 = inline.optString("data")
                    break
                }
            }
        }
        if (audioB64.isEmpty()) {
            throw IllegalStateException("النموذج الصوتي ($usedTtsModel) لم يُرجع ملف صوت.")
        }

        val pcmBytes = Base64.decode(audioB64, Base64.DEFAULT)
        val wavBytes = wrapPcm16AsWav(pcmBytes, sampleRate = 24000, channels = 1)
        outputDir.mkdirs()
        val outFile = File(outputDir, "scene_${scene.sceneNumber}_${System.currentTimeMillis()}.wav")
        outFile.writeBytes(wavBytes)
        outFile.absolutePath
    }

    private fun extractSvg(raw: String): String? {
        val start = raw.indexOf("<svg", ignoreCase = true)
        val end = raw.lastIndexOf("</svg>", ignoreCase = true)
        if (start >= 0 && end > start) {
            return raw.substring(start, end + 6)
        }
        return null
    }

    private fun wrapPcm16AsWav(pcm: ByteArray, sampleRate: Int, channels: Int): ByteArray {
        val byteRate = sampleRate * channels * 2
        val totalDataLen = pcm.size + 36
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(totalDataLen)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16)
        header.putShort(1.toShort())
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort((channels * 2).toShort())
        header.putShort(16.toShort())
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(pcm.size)
        return header.array() + pcm
    }

    private fun fallbackCharacterSvg(): String = """
        <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 512 512" width="512" height="512">
          <defs>
            <radialGradient id="bg" cx="50%" cy="40%" r="65%">
              <stop offset="0%" stop-color="#1E3554"/>
              <stop offset="100%" stop-color="#080D16"/>
            </radialGradient>
          </defs>
          <rect width="512" height="512" fill="url(#bg)"/>
          <circle cx="256" cy="200" r="84" fill="#E5A93C" opacity="0.9"/>
          <path d="M130,450 C130,335 382,335 382,450 Z" fill="#267B84"/>
          <circle cx="230" cy="190" r="9" fill="#080D16"/>
          <circle cx="282" cy="190" r="9" fill="#080D16"/>
          <path d="M230,228 Q256,248 282,228" stroke="#080D16" stroke-width="6" fill="none" stroke-linecap="round"/>
        </svg>
    """.trimIndent()

    private fun fallbackSceneSvg(): String = """
        <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1280 720" width="1280" height="720">
          <defs>
            <linearGradient id="sky" x1="0%" y1="0%" x2="0%" y2="100%">
              <stop offset="0%" stop-color="#0B192C"/>
              <stop offset="65%" stop-color="#1C3D5A"/>
              <stop offset="100%" stop-color="#E5A93C"/>
            </linearGradient>
          </defs>
          <rect width="1280" height="720" fill="url(#sky)"/>
          <circle cx="960" cy="210" r="80" fill="#F6D58E" opacity="0.85"/>
          <path d="M0,560 Q320,460 640,540 T1280,500 L1280,720 L0,720 Z" fill="#0A1322"/>
          <rect x="180" y="340" width="140" height="240" fill="#101B2D"/>
          <rect x="350" y="290" width="160" height="290" fill="#0D1626"/>
          <circle cx="640" cy="480" r="46" fill="#E5A93C" opacity="0.7"/>
        </svg>
    """.trimIndent()
}
