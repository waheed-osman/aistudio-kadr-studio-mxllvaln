package app.kadr.studio.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.kadr.studio.ai.ConnectionTestResult
import app.kadr.studio.ai.GeminiNativeClient
import app.kadr.studio.data.SettingsStore
import app.kadr.studio.media.CinemaRenderer
import app.kadr.studio.media.ExportedVideoResult
import app.kadr.studio.media.RenderFrameOptions
import app.kadr.studio.media.VideoExporter
import app.kadr.studio.model.CharacterProfile
import app.kadr.studio.model.CinemaVoiceName
import app.kadr.studio.model.DialogueLanguage
import app.kadr.studio.model.ModelConfig
import app.kadr.studio.model.ProductionPlan
import app.kadr.studio.model.ProductionScene
import app.kadr.studio.model.StudioCatalog
import app.kadr.studio.model.StudioStage
import app.kadr.studio.model.UploadedCharacterPhoto
import app.kadr.studio.model.VideoAspectRatio
import app.kadr.studio.model.VideoExportFormat
import app.kadr.studio.model.VideoReferenceData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

class StudioViewModel(application: Application) : AndroidViewModel(application) {
    private val store = SettingsStore(application)
    private val ai = GeminiNativeClient()

    var plans by mutableStateOf(store.loadPlans())
        private set

    var activePlanId by mutableStateOf(plans.firstOrNull()?.id ?: StudioCatalog.createSamplePlan().id)
        private set

    var activeStage by mutableStateOf(StudioStage.AUTHORING)

    var modelConfig by mutableStateOf(store.loadModelConfig())
        private set

    var sceneCount by mutableIntStateOf(4)
    var visualStyle by mutableStateOf(StudioCatalog.visualStyles.first())
    var characterPhotos by mutableStateOf<List<UploadedCharacterPhoto>>(emptyList())
    var videoReference by mutableStateOf<VideoReferenceData?>(null)
    var sourceVideoUri by mutableStateOf<Uri?>(null)

    var isBusy by mutableStateOf(false)
    var statusText by mutableStateOf<String?>(null)
    var errorMessage by mutableStateOf<String?>(null)
    var isInventingIdea by mutableStateOf(false)

    var generatingVisualScene by mutableIntStateOf(-1)
    var generatingVoiceScene by mutableIntStateOf(-1)
    var refiningSceneNumber by mutableIntStateOf(-1)
    var drawingCharacterIndex by mutableIntStateOf(-1)

    var isTestingConnection by mutableStateOf(false)
    var isLoadingModels by mutableStateOf(false)
    var connectionResult by mutableStateOf<ConnectionTestResult?>(null)
    var discoveredModels by mutableStateOf<List<String>>(emptyList())

    // Stage 4: Movie Studio state
    var aspectRatio by mutableStateOf(VideoAspectRatio.CINEMA_16_9)
    var exportFormat by mutableStateOf(VideoExportFormat.MP4)
    var useVoiceover by mutableStateOf(true)
    var showSubtitles by mutableStateOf(true)
    var useMusic by mutableStateOf(true)
    var cinematicLetterbox by mutableStateOf(true)
    var useSourceVideoFootage by mutableStateOf(false)
    var showCharacterCameo by mutableStateOf(false)
    var musicLevel by mutableFloatStateOf(0.24f)

    var isPlayingPreview by mutableStateOf(false)
    var previewTimeSec by mutableStateOf(0.0)
    var previewFrameBitmap by mutableStateOf<Bitmap?>(null)

    var isExportingVideo by mutableStateOf(false)
    var exportProgress by mutableIntStateOf(0)
    var exportStatusText by mutableStateOf("")
    var lastExportedVideo by mutableStateOf<ExportedVideoResult?>(null)

    private var previewJob: Job? = null
    private var mediaPlayer: MediaPlayer? = null
    private var cachedSceneBitmaps: Map<Int, Bitmap> = emptyMap()
    private var cachedCameoBitmap: Bitmap? = null

    val activePlan: ProductionPlan
        get() = plans.firstOrNull { it.id == activePlanId } ?: plans.first()

    init {
        refreshPreviewFrame(0.0)
    }

    fun updateModelConfig(newConfig: ModelConfig) {
        modelConfig = newConfig
        store.saveModelConfig(newConfig)
    }

    private fun updateActivePlan(transform: (ProductionPlan) -> ProductionPlan) {
        val current = activePlan
        val updated = transform(current)
        plans = plans.map { if (it.id == updated.id) updated else it }
        store.savePlans(plans)
        if (activeStage == StudioStage.MOVIE) {
            rebuildMovieCache(updated)
        }
    }

    fun patchPlanFields(
        storyInput: String? = null,
        logline: String? = null,
        theme: String? = null,
        settingWorld: String? = null,
        fullStoryNarrative: String? = null,
        genre: String? = null,
        tone: String? = null,
        narratorPerspective: String? = null,
        animationStyle: String? = null,
        dialogueLanguage: DialogueLanguage? = null,
        customLanguage: String? = null,
        characters: List<CharacterProfile>? = null
    ) {
        updateActivePlan { p ->
            p.copy(
                storyInput = storyInput ?: p.storyInput,
                logline = logline ?: p.logline,
                theme = theme ?: p.theme,
                settingWorld = settingWorld ?: p.settingWorld,
                fullStoryNarrative = fullStoryNarrative ?: p.fullStoryNarrative,
                genre = genre ?: p.genre,
                tone = tone ?: p.tone,
                narratorPerspective = narratorPerspective ?: p.narratorPerspective,
                animationStyle = animationStyle ?: p.animationStyle,
                dialogueLanguage = dialogueLanguage ?: p.dialogueLanguage,
                customLanguage = customLanguage ?: p.customLanguage,
                characters = characters ?: p.characters
            )
        }
    }

    fun testConnection() {
        viewModelScope.launch {
            isTestingConnection = true
            connectionResult = null
            val key = store.effectiveApiKey(modelConfig)
            val res = ai.testConnection(key, modelConfig)
            connectionResult = res
            if (res.discoveredModels.isNotEmpty()) {
                discoveredModels = res.discoveredModels
            }
            isTestingConnection = false
        }
    }

    fun fetchGoogleAiStudioModels() {
        viewModelScope.launch {
            isLoadingModels = true
            try {
                val key = store.effectiveApiKey(modelConfig)
                val list = ai.fetchGoogleAiStudioModels(key)
                discoveredModels = list
                if (list.isEmpty()) {
                    connectionResult = ConnectionTestResult(false, "لم يتم العثور على نماذج متاحة لهذا المفتاح.")
                }
            } catch (e: Exception) {
                connectionResult = ConnectionTestResult(false, e.message ?: "تعذر جلب نماذج Google AI Studio.")
            } finally {
                isLoadingModels = false
            }
        }
    }

    fun inventIdea() {
        if (isInventingIdea || isBusy) return
        viewModelScope.launch {
            isInventingIdea = true
            errorMessage = null
            try {
                val p = activePlan
                val idea = ai.inventIdea(
                    apiKey = store.effectiveApiKey(modelConfig),
                    config = modelConfig,
                    genre = p.genre,
                    tone = p.tone,
                    language = p.dialogueLanguage,
                    customLanguage = p.customLanguage
                )
                patchPlanFields(storyInput = idea)
            } catch (e: Exception) {
                errorMessage = e.message
            } finally {
                isInventingIdea = false
            }
        }
    }

    fun applyStarter(starterId: String) {
        val st = StudioCatalog.starters.firstOrNull { it.id == starterId } ?: return
        patchPlanFields(
            storyInput = st.story,
            genre = st.genre,
            tone = st.tone,
            theme = st.theme,
            settingWorld = st.settingWorld
        )
    }

    fun generateProduction(
        storyOverride: String? = null,
        autoProduceMedia: Boolean = false,
        targetStage: StudioStage = StudioStage.DIRECTING
    ) {
        if (isBusy) return
        val base = activePlan
        val storyText = (storyOverride ?: base.storyInput).ifBlank { base.fullStoryNarrative }
        if (storyText.isBlank() && characterPhotos.isEmpty() && videoReference == null) {
            errorMessage = "من فضلك اكتب فكرة القصة أو أضف صور شخصيات أولاً."
            return
        }

        viewModelScope.launch {
            isBusy = true
            errorMessage = null
            statusText = "المرحلة 1/3: تأليف القصة والشخصيات والسيناريو والحوار..."
            try {
                val key = store.effectiveApiKey(modelConfig)
                var newPlan = ai.generateProductionPlan(
                    apiKey = key,
                    config = modelConfig,
                    story = storyText,
                    genre = base.genre,
                    tone = base.tone,
                    narratorPerspective = base.narratorPerspective,
                    theme = base.theme,
                    settingWorld = base.settingWorld,
                    animationStyle = base.animationStyle,
                    visualStyle = visualStyle,
                    sceneCount = sceneCount,
                    language = base.dialogueLanguage,
                    customLanguage = base.customLanguage,
                    characterPhotos = characterPhotos,
                    existingCharacters = base.characters,
                    videoRef = videoReference
                )

                plans = listOf(newPlan) + plans.filter { it.id != newPlan.id }
                activePlanId = newPlan.id
                store.savePlans(plans)

                if (autoProduceMedia) {
                    newPlan = produceMissingVisualsInternal(newPlan, key)
                    newPlan = produceMissingVoicesInternal(newPlan, key)
                }

                activeStage = targetStage
                if (targetStage == StudioStage.MOVIE) {
                    rebuildMovieCache(newPlan)
                    refreshPreviewFrame(0.0)
                }
            } catch (e: Exception) {
                errorMessage = e.message ?: "تعذر تأليف الفيلم."
            } finally {
                isBusy = false
                statusText = null
            }
        }
    }

    fun generateAllMissingVisuals() {
        if (isBusy) return
        viewModelScope.launch {
            isBusy = true
            errorMessage = null
            try {
                val updated = produceMissingVisualsInternal(activePlan, store.effectiveApiKey(modelConfig))
                if (activeStage == StudioStage.MOVIE) rebuildMovieCache(updated)
            } catch (e: Exception) {
                errorMessage = e.message
            } finally {
                isBusy = false
                statusText = null
                generatingVisualScene = -1
            }
        }
    }

    fun generateAllMissingVoices() {
        if (isBusy) return
        viewModelScope.launch {
            isBusy = true
            errorMessage = null
            try {
                produceMissingVoicesInternal(activePlan, store.effectiveApiKey(modelConfig))
            } catch (e: Exception) {
                errorMessage = e.message
            } finally {
                isBusy = false
                statusText = null
                generatingVoiceScene = -1
            }
        }
    }

    private suspend fun produceMissingVisualsInternal(plan: ProductionPlan, apiKey: String): ProductionPlan {
        var working = plan
        for (sc in working.scenes) {
            if (!sc.previewSvgOrDataUrl.isNullOrBlank()) continue
            generatingVisualScene = sc.sceneNumber
            statusText = "جاري رسم المشهد ${sc.sceneNumber} من ${working.scenes.size}..."
            try {
                val svg = ai.generateSceneStoryboardSvg(
                    apiKey, modelConfig, sc, working.visualStyleEn, working.animationStyle
                )
                working = working.copy(
                    scenes = working.scenes.map {
                        if (it.sceneNumber == sc.sceneNumber) it.copy(previewSvgOrDataUrl = svg) else it
                    }
                )
                plans = plans.map { if (it.id == working.id) working else it }
                store.savePlans(plans)
            } catch (_: Exception) {
            }
        }
        generatingVisualScene = -1
        return working
    }

    private suspend fun produceMissingVoicesInternal(plan: ProductionPlan, apiKey: String): ProductionPlan {
        var working = plan
        val audioDir = File(getApplication<Application>().filesDir, "voices")
        for (sc in working.scenes) {
            if (!sc.hasDialogue || sc.arabicScript.isBlank() || !sc.generatedWavPath.isNullOrBlank()) continue
            generatingVoiceScene = sc.sceneNumber
            statusText = "جاري تسجيل صوت المشهد ${sc.sceneNumber} (${sc.speaker})..."
            try {
                val wavPath = ai.generateSceneVoiceWav(
                    apiKey, modelConfig, sc, sc.selectedVoice,
                    working.dialogueLanguage, working.customLanguage, audioDir
                )
                working = working.copy(
                    scenes = working.scenes.map {
                        if (it.sceneNumber == sc.sceneNumber) it.copy(generatedWavPath = wavPath) else it
                    }
                )
                plans = plans.map { if (it.id == working.id) working else it }
                store.savePlans(plans)
                // مهلة بين الأصوات: الحد المجاني للصوت دقيق، والتمهّل يقلل أخطاء 429.
                kotlinx.coroutines.delay(6000)
            } catch (e: Exception) {
                errorMessage = e.message
                // الحد اليومي: لا فائدة من إكمال بقية المشاهد الآن.
                if (e is app.kadr.studio.ai.GeminiHttpException && e.daily) break
            }
        }
        generatingVoiceScene = -1
        return working
    }

    fun generateSingleStoryboard(sceneNumber: Int, overrideScene: ProductionScene? = null) {
        val sc = overrideScene ?: activePlan.scenes.firstOrNull { it.sceneNumber == sceneNumber } ?: return
        viewModelScope.launch {
            generatingVisualScene = sceneNumber
            errorMessage = null
            try {
                val svg = ai.generateSceneStoryboardSvg(
                    store.effectiveApiKey(modelConfig),
                    modelConfig,
                    sc,
                    activePlan.visualStyleEn,
                    activePlan.animationStyle
                )
                updateActivePlan { p ->
                    p.copy(scenes = p.scenes.map {
                        if (it.sceneNumber == sceneNumber) sc.copy(previewSvgOrDataUrl = svg) else it
                    })
                }
            } catch (e: Exception) {
                errorMessage = e.message
            } finally {
                generatingVisualScene = -1
            }
        }
    }

    fun generateSingleVoice(sceneNumber: Int, voice: CinemaVoiceName) {
        val sc = activePlan.scenes.firstOrNull { it.sceneNumber == sceneNumber } ?: return
        viewModelScope.launch {
            generatingVoiceScene = sceneNumber
            errorMessage = null
            try {
                val audioDir = File(getApplication<Application>().filesDir, "voices")
                val wavPath = ai.generateSceneVoiceWav(
                    store.effectiveApiKey(modelConfig),
                    modelConfig,
                    sc,
                    voice,
                    activePlan.dialogueLanguage,
                    activePlan.customLanguage,
                    audioDir
                )
                updateActivePlan { p ->
                    p.copy(scenes = p.scenes.map {
                        if (it.sceneNumber == sceneNumber) {
                            it.copy(generatedWavPath = wavPath, selectedVoice = voice)
                        } else it
                    })
                }
            } catch (e: Exception) {
                errorMessage = e.message
            } finally {
                generatingVoiceScene = -1
            }
        }
    }

    fun refineSceneWithAi(sceneNumber: Int, instruction: String) {
        val sc = activePlan.scenes.firstOrNull { it.sceneNumber == sceneNumber } ?: return
        if (instruction.isBlank()) return
        viewModelScope.launch {
            refiningSceneNumber = sceneNumber
            errorMessage = null
            try {
                val revised = ai.refineScene(
                    store.effectiveApiKey(modelConfig), modelConfig, activePlan, sc, instruction
                )
                updateActivePlan { p ->
                    p.copy(scenes = p.scenes.map {
                        if (it.sceneNumber == sceneNumber) revised else it
                    })
                }
            } catch (e: Exception) {
                errorMessage = e.message
            } finally {
                refiningSceneNumber = -1
            }
        }
    }

    fun updateSceneInline(
        sceneNumber: Int,
        arabicScript: String? = null,
        dramaticDescription: String? = null,
        masterPromptEn: String? = null,
        durationSeconds: Int? = null,
        redrawAfter: Boolean = false
    ) {
        val target = activePlan.scenes.firstOrNull { it.sceneNumber == sceneNumber } ?: return
        val scriptChanged = arabicScript != null && arabicScript != target.arabicScript
        val updated = target.copy(
            arabicScript = arabicScript ?: target.arabicScript,
            hasDialogue = (arabicScript ?: target.arabicScript).isNotBlank(),
            dramaticDescription = dramaticDescription ?: target.dramaticDescription,
            masterPromptEn = masterPromptEn ?: target.masterPromptEn,
            durationSeconds = (durationSeconds ?: target.durationSeconds).coerceIn(4, 15),
            generatedWavPath = if (scriptChanged) null else target.generatedWavPath
        )
        updateActivePlan { p ->
            p.copy(scenes = p.scenes.map { if (it.sceneNumber == sceneNumber) updated else it })
        }
        if (redrawAfter) {
            generateSingleStoryboard(sceneNumber, updated)
        }
    }

    fun generateCharacterPortrait(charIndex: Int) {
        val ch = activePlan.characters.getOrNull(charIndex) ?: return
        viewModelScope.launch {
            drawingCharacterIndex = charIndex
            errorMessage = null
            try {
                val svg = ai.generateCharacterPortraitSvg(
                    store.effectiveApiKey(modelConfig),
                    modelConfig,
                    ch,
                    activePlan.animationStyle,
                    activePlan.visualStyleEn
                )
                updateActivePlan { p ->
                    p.copy(characters = p.characters.mapIndexed { i, item ->
                        if (i == charIndex) item.copy(referenceImageDataUrl = svg) else item
                    })
                }
            } catch (e: Exception) {
                errorMessage = e.message
            } finally {
                drawingCharacterIndex = -1
            }
        }
    }

    fun setCharacterPhotoFromUri(charIndex: Int, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val dataUrl = uriToCompressedDataUrl(uri, 640) ?: return@launch
            withContext(Dispatchers.Main) {
                updateActivePlan { p ->
                    p.copy(characters = p.characters.mapIndexed { i, item ->
                        if (i == charIndex) item.copy(referenceImageDataUrl = dataUrl) else item
                    })
                }
            }
        }
    }

    fun addUploadedCharacterPhoto(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val dataUrl = uriToCompressedDataUrl(uri, 640) ?: return@launch
            withContext(Dispatchers.Main) {
                val idx = characterPhotos.size + 1
                characterPhotos = (characterPhotos + UploadedCharacterPhoto(
                    id = "char_${System.currentTimeMillis()}",
                    name = "شخصية $idx",
                    role = "بطل",
                    dataUrl = dataUrl,
                    source = "upload"
                )).take(5)
            }
        }
    }

    fun addCameraCharacterBitmap(bmp: Bitmap) {
        val dataUrl = bitmapToDataUrl(bmp, 640)
        val idx = characterPhotos.size + 1
        characterPhotos = (characterPhotos + UploadedCharacterPhoto(
            id = "cam_${System.currentTimeMillis()}",
            name = "شخصية $idx",
            role = "بطل",
            dataUrl = dataUrl,
            source = "camera"
        )).take(5)
    }

    fun setSceneImageFromUri(sceneNumber: Int, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val dataUrl = uriToCompressedDataUrl(uri, 1280) ?: return@launch
            withContext(Dispatchers.Main) {
                updateActivePlan { p ->
                    p.copy(scenes = p.scenes.map {
                        if (it.sceneNumber == sceneNumber) it.copy(previewSvgOrDataUrl = dataUrl) else it
                    })
                }
            }
        }
    }

    fun attachVideoFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(getApplication(), uri)
                val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 6000L
                val durSec = durMs / 1000.0
                val frames = mutableListOf<String>()
                for (i in 0 until 4) {
                    val tUs = ((durMs * (i + 1)) / 5L) * 1000L
                    val bmp = retriever.getFrameAtTime(tUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    if (bmp != null) {
                        val b64 = bitmapToDataUrl(bmp, 480).substringAfter("base64,", "")
                        if (b64.isNotEmpty()) frames.add(b64)
                    }
                }
                withContext(Dispatchers.Main) {
                    sourceVideoUri = uri
                    useSourceVideoFootage = true
                    videoReference = VideoReferenceData(
                        fileName = uri.lastPathSegment ?: "video.mp4",
                        uriString = uri.toString(),
                        durationSeconds = durSec,
                        mode = "edit",
                        keyframesBase64 = frames
                    )
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    errorMessage = "تعذر قراءة الفيديو: ${e.message}"
                }
            } finally {
                try { retriever.release() } catch (_: Exception) {}
            }
        }
    }

    fun playSingleWavFile(path: String) {
        stopAudioPlayer()
        try {
            mediaPlayer = MediaPlayer().apply {
                setDataSource(path)
                prepare()
                start()
            }
        } catch (_: Exception) {
        }
    }

    fun selectStage(stage: StudioStage) {
        stopPreviewPlayback()
        activeStage = stage
        if (stage == StudioStage.MOVIE) {
            rebuildMovieCache(activePlan)
            refreshPreviewFrame(previewTimeSec)
        }
    }

    fun rebuildMovieCache(plan: ProductionPlan = activePlan) {
        val w = 720
        val h = (720f * aspectRatio.height / aspectRatio.width).toInt().coerceAtLeast(300)
        cachedSceneBitmaps = CinemaRenderer.prepareSceneBitmaps(plan, w, h)
        cachedCameoBitmap = plan.characters.firstOrNull { !it.referenceImageDataUrl.isNullOrBlank() }?.let {
            CinemaRenderer.decodeVisualToBitmap(it.referenceImageDataUrl, 192, 192)
        }
    }

    fun refreshPreviewFrame(timeSec: Double) {
        val plan = activePlan
        val timeline = CinemaRenderer.computeTimeline(plan)
        val clamped = timeSec.coerceIn(0.0, timeline.totalDuration)
        previewTimeSec = clamped
        if (cachedSceneBitmaps.isEmpty()) {
            rebuildMovieCache(plan)
        }
        val w = 720
        val h = (720f * aspectRatio.height / aspectRatio.width).toInt().coerceAtLeast(300)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        CinemaRenderer.drawMovieFrame(
            canvas, w, h, plan, timeline,
            cachedSceneBitmaps, cachedCameoBitmap, null, 0.0, clamped,
            RenderFrameOptions(
                aspectRatio = aspectRatio,
                showSubtitles = showSubtitles,
                cinematicLetterbox = cinematicLetterbox,
                useSourceVideoFootage = useSourceVideoFootage,
                showCharacterCameo = showCharacterCameo
            )
        )
        previewFrameBitmap = bmp
    }

    fun togglePreviewPlayback() {
        if (isPlayingPreview) {
            stopPreviewPlayback()
            return
        }
        isPlayingPreview = true
        val timeline = CinemaRenderer.computeTimeline(activePlan)
        if (previewTimeSec >= timeline.totalDuration - 0.15) {
            previewTimeSec = 0.0
        }

        // Start mixed preview WAV audio
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val pcm = CinemaRenderer.mixMasterAudioPcm16(
                    timeline = timeline,
                    sampleRate = 44100,
                    musicLevel = if (useMusic) musicLevel else 0f,
                    muteVoiceover = !useVoiceover
                )
                val wavBytes = CinemaRenderer.pcm16ToWavBytes(pcm, 44100)
                val tempWav = File(getApplication<Application>().cacheDir, "preview_master.wav")
                tempWav.writeBytes(wavBytes)
                withContext(Dispatchers.Main) {
                    if (isPlayingPreview) {
                        stopAudioPlayer()
                        mediaPlayer = MediaPlayer().apply {
                            setDataSource(tempWav.absolutePath)
                            prepare()
                            seekTo((previewTimeSec * 1000).toInt())
                            start()
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }

        previewJob = viewModelScope.launch {
            var lastNs = System.nanoTime()
            while (isPlayingPreview) {
                val nowNs = System.nanoTime()
                val dt = (nowNs - lastNs) / 1_000_000_000.0
                lastNs = nowNs
                val next = previewTimeSec + dt
                if (next >= timeline.totalDuration) {
                    stopPreviewPlayback()
                    refreshPreviewFrame(0.0)
                    break
                }
                refreshPreviewFrame(next)
                delay(42)
            }
        }
    }

    fun stopPreviewPlayback() {
        isPlayingPreview = false
        previewJob?.cancel()
        previewJob = null
        stopAudioPlayer()
    }

    private fun stopAudioPlayer() {
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
    }

    fun exportFinalMovie() {
        if (isExportingVideo) return
        stopPreviewPlayback()
        viewModelScope.launch {
            isExportingVideo = true
            exportProgress = 2
            exportStatusText = "جاري تجهيز المشاهد والأصوات..."
            errorMessage = null
            try {
                val key = store.effectiveApiKey(modelConfig)
                var planToExport = activePlan
                if (planToExport.scenes.any { it.previewSvgOrDataUrl.isNullOrBlank() } && key.isNotBlank()) {
                    planToExport = produceMissingVisualsInternal(planToExport, key)
                }
                if (useVoiceover && planToExport.scenes.any { it.hasDialogue && it.arabicScript.isNotBlank() && it.generatedWavPath.isNullOrBlank() } && key.isNotBlank()) {
                    planToExport = produceMissingVoicesInternal(planToExport, key)
                }

                val res = VideoExporter.exportMovie(
                    context = getApplication(),
                    plan = planToExport,
                    options = RenderFrameOptions(
                        aspectRatio = aspectRatio,
                        showSubtitles = showSubtitles,
                        cinematicLetterbox = cinematicLetterbox,
                        useSourceVideoFootage = useSourceVideoFootage,
                        showCharacterCameo = showCharacterCameo
                    ),
                    format = exportFormat,
                    useVoiceover = useVoiceover,
                    musicLevel = if (useMusic) musicLevel else 0f,
                    sourceVideoUri = sourceVideoUri,
                    onProgress = { pct, msg ->
                        exportProgress = pct
                        exportStatusText = msg
                    }
                )
                lastExportedVideo = res
            } catch (e: Exception) {
                errorMessage = e.message ?: "حدث خطأ أثناء تصدير الفيديو."
            } finally {
                isExportingVideo = false
            }
        }
    }

    fun selectPlan(id: String) {
        activePlanId = id
        refreshPreviewFrame(0.0)
    }

    fun createNewBlankPlan() {
        val blank = StudioCatalog.createSamplePlan().copy(
            id = "blank_${System.currentTimeMillis()}",
            projectTitle = "مشروع فيلم جديد",
            storyInput = "",
            logline = "",
            fullStoryNarrative = "",
            theme = "",
            settingWorld = "",
            scenes = StudioCatalog.createSamplePlan().scenes.map {
                it.copy(previewSvgOrDataUrl = null, generatedWavPath = null)
            }
        )
        plans = listOf(blank) + plans
        activePlanId = blank.id
        store.savePlans(plans)
        activeStage = StudioStage.AUTHORING
    }

    fun loadSamplePlan() {
        val sample = StudioCatalog.createSamplePlan()
        plans = listOf(sample) + plans.filter { it.id != sample.id }
        activePlanId = sample.id
        store.savePlans(plans)
        activeStage = StudioStage.AUTHORING
    }

    private fun uriToCompressedDataUrl(uri: Uri, maxDim: Int): String? {
        return try {
            getApplication<Application>().contentResolver.openInputStream(uri)?.use { stream ->
                val bmp = BitmapFactory.decodeStream(stream) ?: return null
                bitmapToDataUrl(bmp, maxDim)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun bitmapToDataUrl(bmp: Bitmap, maxDim: Int): String {
        val scale = minOf(maxDim.toFloat() / bmp.width, maxDim.toFloat() / bmp.height, 1f)
        val w = (bmp.width * scale).toInt().coerceAtLeast(1)
        val h = (bmp.height * scale).toInt().coerceAtLeast(1)
        val scaled = if (scale < 1f) Bitmap.createScaledBitmap(bmp, w, h, true) else bmp
        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 85, baos)
        val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        return "data:image/jpeg;base64,$b64"
    }

    override fun onCleared() {
        super.onCleared()
        stopAudioPlayer()
    }
}
