package app.kadr.studio.data

import android.content.Context
import app.kadr.studio.BuildConfig
import app.kadr.studio.model.CharacterProfile
import app.kadr.studio.model.CinemaVoiceName
import app.kadr.studio.model.DialogueLanguage
import app.kadr.studio.model.ModelConfig
import app.kadr.studio.model.ProductionPlan
import app.kadr.studio.model.ProductionScene
import app.kadr.studio.model.StudioCatalog
import org.json.JSONArray
import org.json.JSONObject

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("kadr_native_prefs_v1", Context.MODE_PRIVATE)

    fun loadModelConfig(): ModelConfig {
        return ModelConfig(
            apiKey = prefs.getString("api_key", "") ?: "",
            textModel = prefs.getString("text_model", "") ?: "",
            visualModel = prefs.getString("visual_model", "") ?: "",
            ttsModel = prefs.getString("tts_model", "") ?: "",
            serverUrl = prefs.getString("server_url", "") ?: ""
        )
    }

    fun saveModelConfig(config: ModelConfig) {
        prefs.edit()
            .putString("api_key", config.apiKey)
            .putString("text_model", config.textModel)
            .putString("visual_model", config.visualModel)
            .putString("tts_model", config.ttsModel)
            .putString("server_url", config.serverUrl)
            .apply()
    }

    fun effectiveApiKey(config: ModelConfig): String {
        val userKey = config.apiKey.trim()
        if (userKey.isNotEmpty()) return userKey
        return BuildConfig.DEFAULT_GEMINI_API_KEY.trim()
    }

    fun savePlans(plans: List<ProductionPlan>) {
        try {
            val arr = JSONArray()
            plans.take(6).forEach { arr.put(planToJson(it)) }
            prefs.edit().putString("saved_plans_json", arr.toString()).apply()
        } catch (_: Exception) {
        }
    }

    fun loadPlans(): List<ProductionPlan> {
        val raw = prefs.getString("saved_plans_json", null) ?: return listOf(StudioCatalog.createSamplePlan())
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<ProductionPlan>()
            for (i in 0 until arr.length()) {
                list.add(jsonToPlan(arr.getJSONObject(i)))
            }
            if (list.isEmpty()) listOf(StudioCatalog.createSamplePlan()) else list
        } catch (_: Exception) {
            listOf(StudioCatalog.createSamplePlan())
        }
    }

    private fun planToJson(plan: ProductionPlan): JSONObject {
        val obj = JSONObject()
        obj.put("id", plan.id)
        obj.put("projectTitle", plan.projectTitle)
        obj.put("projectTitleEn", plan.projectTitleEn)
        obj.put("logline", plan.logline)
        obj.put("fullStoryNarrative", plan.fullStoryNarrative)
        obj.put("animationStyle", plan.animationStyle)
        obj.put("genre", plan.genre)
        obj.put("tone", plan.tone)
        obj.put("narratorPerspective", plan.narratorPerspective)
        obj.put("dialogueLanguage", plan.dialogueLanguage.id)
        obj.put("customLanguage", plan.customLanguage)
        obj.put("theme", plan.theme)
        obj.put("settingWorld", plan.settingWorld)
        obj.put("directorWelcomeNote", plan.directorWelcomeNote)
        obj.put("storyInput", plan.storyInput)
        obj.put("visualStyleEn", plan.visualStyleEn)
        obj.put("colorPaletteSummary", plan.colorPaletteSummary)
        obj.put("cameraPackage", plan.cameraPackage)
        obj.put("audioSignature", plan.audioSignature)
        obj.put("sourceMode", plan.sourceMode)

        val charsArr = JSONArray()
        plan.characters.forEach { c ->
            charsArr.put(JSONObject().apply {
                put("name", c.name)
                put("role", c.role)
                put("visualAnchorEn", c.visualAnchorEn)
                put("voiceProfile", c.voiceProfile)
                put("defaultVoice", c.defaultVoice.voiceId)
                // Store SVG portraits (<50KB), skip giant JPEG data URLs if too huge
                if (c.referenceImageDataUrl != null && c.referenceImageDataUrl.length < 120_000) {
                    put("referenceImageDataUrl", c.referenceImageDataUrl)
                }
            })
        }
        obj.put("characters", charsArr)

        val scenesArr = JSONArray()
        plan.scenes.forEach { s ->
            scenesArr.put(JSONObject().apply {
                put("sceneNumber", s.sceneNumber)
                put("title", s.title)
                put("slugline", s.slugline)
                put("timecode", s.timecode)
                put("durationSeconds", s.durationSeconds)
                put("dramaticDescription", s.dramaticDescription)
                put("shotType", s.shotType)
                put("cameraMovement", s.cameraMovement)
                put("angle", s.angle)
                put("lensAndFraming", s.lensAndFraming)
                put("motionDirection", s.motionDirection)
                put("masterPromptEn", s.masterPromptEn)
                put("lightingAndPalette", s.lightingAndPalette)
                put("hasDialogue", s.hasDialogue)
                put("speaker", s.speaker)
                put("deliveryType", s.deliveryType)
                put("arabicScript", s.arabicScript)
                put("vocalToneAndEmotion", s.vocalToneAndEmotion)
                put("ambientSfx", s.ambientSfx)
                put("musicMoodAndGenre", s.musicMoodAndGenre)
                put("vfxAndPost", s.vfxAndPost)
                put("colorGrade", s.colorGrade)
                put("atmosphereEffect", s.atmosphereEffect)
                put("selectedVoice", s.selectedVoice.voiceId)
                if (s.previewSvgOrDataUrl != null && s.previewSvgOrDataUrl.length < 150_000) {
                    put("previewSvgOrDataUrl", s.previewSvgOrDataUrl)
                }
                if (s.generatedWavPath != null) {
                    put("generatedWavPath", s.generatedWavPath)
                }
            })
        }
        obj.put("scenes", scenesArr)
        return obj
    }

    private fun jsonToPlan(obj: JSONObject): ProductionPlan {
        val langId = obj.optString("dialogueLanguage", "egyptian")
        val lang = DialogueLanguage.entries.firstOrNull { it.id == langId } ?: DialogueLanguage.EGYPTIAN

        val chars = mutableListOf<CharacterProfile>()
        val charsArr = obj.optJSONArray("characters") ?: JSONArray()
        for (i in 0 until charsArr.length()) {
            val c = charsArr.getJSONObject(i)
            val vId = c.optString("defaultVoice", "Charon")
            chars.add(
                CharacterProfile(
                    name = c.optString("name", "بطل"),
                    role = c.optString("role", ""),
                    visualAnchorEn = c.optString("visualAnchorEn", ""),
                    voiceProfile = c.optString("voiceProfile", ""),
                    defaultVoice = CinemaVoiceName.entries.firstOrNull { it.voiceId == vId } ?: CinemaVoiceName.CHARON,
                    referenceImageDataUrl = c.optString("referenceImageDataUrl", "").ifBlank { null }
                )
            )
        }

        val scenes = mutableListOf<ProductionScene>()
        val scenesArr = obj.optJSONArray("scenes") ?: JSONArray()
        for (i in 0 until scenesArr.length()) {
            val s = scenesArr.getJSONObject(i)
            val vId = s.optString("selectedVoice", "Charon")
            scenes.add(
                ProductionScene(
                    sceneNumber = s.optInt("sceneNumber", i + 1),
                    title = s.optString("title", "مشهد ${i + 1}"),
                    slugline = s.optString("slugline", "EXT. SCENE - DAY"),
                    timecode = s.optString("timecode", "00:00 – 00:06"),
                    durationSeconds = s.optInt("durationSeconds", 6),
                    dramaticDescription = s.optString("dramaticDescription", ""),
                    shotType = s.optString("shotType", "Medium Shot"),
                    cameraMovement = s.optString("cameraMovement", "Slow Push-In"),
                    angle = s.optString("angle", "Eye-level"),
                    lensAndFraming = s.optString("lensAndFraming", "35mm · 16:9"),
                    motionDirection = s.optString("motionDirection", "push-in"),
                    masterPromptEn = s.optString("masterPromptEn", ""),
                    lightingAndPalette = s.optString("lightingAndPalette", ""),
                    hasDialogue = s.optBoolean("hasDialogue", true),
                    speaker = s.optString("speaker", "الراوي"),
                    deliveryType = s.optString("deliveryType", "سرد درامي"),
                    arabicScript = s.optString("arabicScript", ""),
                    vocalToneAndEmotion = s.optString("vocalToneAndEmotion", "دافئ"),
                    ambientSfx = s.optString("ambientSfx", ""),
                    musicMoodAndGenre = s.optString("musicMoodAndGenre", ""),
                    vfxAndPost = s.optString("vfxAndPost", ""),
                    colorGrade = s.optString("colorGrade", "teal-amber"),
                    atmosphereEffect = s.optString("atmosphereEffect", "mist"),
                    previewSvgOrDataUrl = s.optString("previewSvgOrDataUrl", "").ifBlank { null },
                    generatedWavPath = s.optString("generatedWavPath", "").ifBlank { null },
                    selectedVoice = CinemaVoiceName.entries.firstOrNull { it.voiceId == vId } ?: CinemaVoiceName.CHARON
                )
            )
        }

        return ProductionPlan(
            id = obj.optString("id", "plan_${System.currentTimeMillis()}"),
            projectTitle = obj.optString("projectTitle", "فيلم جديد"),
            projectTitleEn = obj.optString("projectTitleEn", "New Film"),
            logline = obj.optString("logline", ""),
            fullStoryNarrative = obj.optString("fullStoryNarrative", ""),
            animationStyle = obj.optString("animationStyle", StudioCatalog.animationStyles[0]),
            genre = obj.optString("genre", StudioCatalog.genres[0]),
            tone = obj.optString("tone", StudioCatalog.tones[0]),
            narratorPerspective = obj.optString("narratorPerspective", StudioCatalog.perspectives[0]),
            dialogueLanguage = lang,
            customLanguage = obj.optString("customLanguage", ""),
            theme = obj.optString("theme", ""),
            settingWorld = obj.optString("settingWorld", ""),
            directorWelcomeNote = obj.optString("directorWelcomeNote", ""),
            storyInput = obj.optString("storyInput", ""),
            visualStyleEn = obj.optString("visualStyleEn", ""),
            colorPaletteSummary = obj.optString("colorPaletteSummary", ""),
            cameraPackage = obj.optString("cameraPackage", ""),
            audioSignature = obj.optString("audioSignature", ""),
            characters = chars,
            scenes = scenes,
            sourceMode = obj.optString("sourceMode", "text")
        )
    }
}
