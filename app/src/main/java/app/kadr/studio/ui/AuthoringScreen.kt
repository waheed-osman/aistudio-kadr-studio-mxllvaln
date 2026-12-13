package app.kadr.studio.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults.SecondaryIndicator
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kadr.studio.model.AuthoringSubTab
import app.kadr.studio.model.CharacterProfile
import app.kadr.studio.model.CinemaVoiceName
import app.kadr.studio.model.DialogueLanguage
import app.kadr.studio.model.StudioCatalog
import app.kadr.studio.model.StudioStage
import app.kadr.studio.viewmodel.StudioViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AuthoringScreen(
    vm: StudioViewModel,
    onPickCharacterPhotos: () -> Unit,
    onTakeCameraPhoto: () -> Unit,
    onPickReferenceVideo: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var subTab by remember { mutableStateOf(AuthoringSubTab.IDEA) }
    val plan = vm.activePlan

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 4 Sub-Tabs: الفكرة | الشخصيات | الفصول | الهيكل والأدوات
        TabRow(
            selectedTabIndex = AuthoringSubTab.entries.indexOf(subTab),
            containerColor = KadrColors.CanvasBg,
            contentColor = KadrColors.GoldSoft,
            indicator = { tabPositions ->
                SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[AuthoringSubTab.entries.indexOf(subTab)]),
                    color = KadrColors.Gold
                )
            }
        ) {
            AuthoringSubTab.entries.forEach { tab ->
                Tab(
                    selected = subTab == tab,
                    onClick = { subTab = tab },
                    text = {
                        Text(
                            text = tab.label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                )
            }
        }

        when (subTab) {
            AuthoringSubTab.IDEA -> {
                // Language / Dialect Card
                KadrCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "لغة القصة والحوار",
                            color = KadrColors.TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "المفتاح والنماذج ←",
                            color = KadrColors.Gold,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clickable { onOpenSettings() }
                                .padding(4.dp)
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DialogueLanguage.entries.forEach { lang ->
                            SelectableChip(
                                label = lang.shortLabel,
                                selected = plan.dialogueLanguage == lang,
                                onClick = { vm.patchPlanFields(dialogueLanguage = lang) }
                            )
                        }
                    }
                    if (plan.dialogueLanguage == DialogueLanguage.CUSTOM) {
                        KadrTextField(
                            value = plan.customLanguage,
                            onValueChange = { vm.patchPlanFields(customLanguage = it) },
                            label = "",
                            placeholder = "اكتب اللهجة أو اللغة المفضلة (مثال: صعيدي، إسكندراني، فرنسي...)"
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenSettings,
                        border = BorderStroke(1.dp, KadrColors.Gold.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = null, tint = KadrColors.Gold, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("خانات المفتاح والنماذج + اختبار الاتصال", color = KadrColors.GoldSoft, fontSize = 12.sp)
                    }
                }

                // Story Idea & Starters Card
                KadrCard {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StudioCatalog.starters.forEach { st ->
                            SelectableChip(
                                label = st.label,
                                selected = plan.storyInput == st.story,
                                onClick = { vm.applyStarter(st.id) }
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { vm.inventIdea() },
                        enabled = !vm.isInventingIdea && !vm.isBusy,
                        border = BorderStroke(1.dp, KadrColors.Gold.copy(alpha = 0.65f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (vm.isInventingIdea) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = KadrColors.Gold)
                        } else {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = KadrColors.Gold, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text("ابتكر فكرة بالذكاء الاصطناعي", color = KadrColors.GoldSoft, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }

                    KadrTextField(
                        value = plan.storyInput,
                        onValueChange = { vm.patchPlanFields(storyInput = it) },
                        label = "الفكرة المركزية (Premise)",
                        placeholder = "اكتب فكرة الفيلم هنا...",
                        minLines = 3
                    )
                    KadrTextField(
                        value = plan.logline,
                        onValueChange = { vm.patchPlanFields(logline = it) },
                        label = "الملخص الدرامي (Logline)",
                        placeholder = "جملة تلخص صراع البطل وهدفه..."
                    )
                    KadrTextField(
                        value = plan.theme,
                        onValueChange = { vm.patchPlanFields(theme = it) },
                        label = "الثيمة (Theme)",
                        placeholder = "الرسالة أو القيمة الأساسية للفيلم"
                    )
                    KadrTextField(
                        value = plan.settingWorld,
                        onValueChange = { vm.patchPlanFields(settingWorld = it) },
                        label = "العالم والمكان",
                        placeholder = "الزمان والمكان الذي تدور فيه القصة"
                    )
                }

                // Multimodal Photos (Gallery + Live Camera) & Reference/Edit Video
                KadrCard {
                    Text(
                        text = "صور الشخصيات (${vm.characterPhotos.size}/5) والفيديو المرجعي",
                        color = KadrColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onPickCharacterPhotos,
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, KadrColors.CardBorder),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = KadrColors.GoldSoft, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("رفع صور", color = KadrColors.TextPrimary, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = onTakeCameraPhoto,
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, KadrColors.Gold.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = null, tint = KadrColors.Gold, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("كاميرا", color = KadrColors.GoldSoft, fontSize = 12.sp)
                        }
                    }

                    if (vm.characterPhotos.isNotEmpty()) {
                        vm.characterPhotos.forEachIndexed { idx, cp ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                VisualPreviewImage(
                                    source = cp.dataUrl,
                                    widthPx = 128,
                                    heightPx = 128,
                                    modifier = Modifier.size(48.dp)
                                )
                                Text(cp.name, color = KadrColors.TextPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                IconButton(onClick = {
                                    vm.characterPhotos = vm.characterPhotos.filterIndexed { i, _ -> i != idx }
                                }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "حذف", tint = KadrColors.ErrorRed)
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onPickReferenceVideo,
                        border = BorderStroke(1.dp, KadrColors.CardBorder),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = KadrColors.Gold, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = vm.videoReference?.let { "فيديو مرفق: ${it.fileName}" } ?: "إضافة فيديو للتعديل أو كمرجع",
                            color = KadrColors.TextPrimary,
                            fontSize = 12.sp
                        )
                    }

                    val vRef = vm.videoReference
                    if (vRef != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SelectableChip(
                                label = "تعديل على الفيديو",
                                selected = vRef.mode == "edit",
                                onClick = { vm.videoReference = vRef.copy(mode = "edit") }
                            )
                            SelectableChip(
                                label = "مرجع لفيلم جديد",
                                selected = vRef.mode == "reference",
                                onClick = { vm.videoReference = vRef.copy(mode = "reference") }
                            )
                        }
                        if (vRef.mode == "edit") {
                            KadrTextField(
                                value = vRef.editInstruction,
                                onValueChange = { vm.videoReference = vRef.copy(editInstruction = it) },
                                label = "",
                                placeholder = "اكتب التعديل المطلوب على الفيديو (دبلجة، ترجمة، ألوان)..."
                            )
                        }
                    }
                }

                // Genre, Tone & Perspective Card
                KadrCard {
                    Text("النوع والنبرة والمنظور", color = KadrColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)

                    Text("النوع الأدبي", color = KadrColors.Gold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        StudioCatalog.genres.forEach { g ->
                            SelectableChip(label = g, selected = plan.genre == g, onClick = { vm.patchPlanFields(genre = g) })
                        }
                    }

                    Text("النبرة", color = KadrColors.Gold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        StudioCatalog.tones.forEach { t ->
                            SelectableChip(label = t, selected = plan.tone == t, onClick = { vm.patchPlanFields(tone = t) })
                        }
                    }

                    Text("منظور الراوي", color = KadrColors.Gold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        StudioCatalog.perspectives.forEach { p ->
                            SelectableChip(label = p, selected = plan.narratorPerspective == p, onClick = { vm.patchPlanFields(narratorPerspective = p) })
                        }
                    }
                }
            }

            AuthoringSubTab.CHARACTERS -> {
                KadrCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("شخصيات الفيلم (${plan.characters.size})", color = KadrColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Button(
                            onClick = {
                                val next = plan.characters + CharacterProfile(
                                    name = "شخصية ${plan.characters.size + 1}",
                                    role = "شخصية مساعدة",
                                    visualAnchorEn = "Expressive animated character wearing warm outfit",
                                    voiceProfile = "صوت طبيعي دافئ",
                                    defaultVoice = CinemaVoiceName.ZEPHYR
                                )
                                vm.patchPlanFields(characters = next)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = KadrColors.Gold, contentColor = KadrColors.CanvasBg),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("إضافة شخصية", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    plan.characters.forEachIndexed { idx, ch ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = KadrColors.CanvasBg,
                            border = BorderStroke(1.dp, KadrColors.CardBorder)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    VisualPreviewImage(
                                        source = ch.referenceImageDataUrl,
                                        widthPx = 160,
                                        heightPx = 160,
                                        modifier = Modifier.size(64.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        KadrTextField(
                                            value = ch.name,
                                            onValueChange = { v ->
                                                vm.patchPlanFields(characters = plan.characters.mapIndexed { i, c -> if (i == idx) c.copy(name = v) else c })
                                            },
                                            label = "",
                                            placeholder = "اسم الشخصية"
                                        )
                                        KadrTextField(
                                            value = ch.role,
                                            onValueChange = { v ->
                                                vm.patchPlanFields(characters = plan.characters.mapIndexed { i, c -> if (i == idx) c.copy(role = v) else c })
                                            },
                                            label = "",
                                            placeholder = "الدور"
                                        )
                                    }
                                }
                                KadrTextField(
                                    value = ch.visualAnchorEn,
                                    onValueChange = { v ->
                                        vm.patchPlanFields(characters = plan.characters.mapIndexed { i, c -> if (i == idx) c.copy(visualAnchorEn = v) else c })
                                    },
                                    label = "وصف الشكل الثابت (EN)",
                                    ltr = true
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { vm.generateCharacterPortrait(idx) },
                                        enabled = vm.drawingCharacterIndex != idx,
                                        border = BorderStroke(1.dp, KadrColors.Gold.copy(alpha = 0.6f))
                                    ) {
                                        if (vm.drawingCharacterIndex == idx) {
                                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                        } else {
                                            Icon(Icons.Rounded.Brush, contentDescription = null, tint = KadrColors.Gold, modifier = Modifier.size(14.dp))
                                        }
                                        Spacer(Modifier.width(4.dp))
                                        Text("ارسم الشخصية", color = KadrColors.GoldSoft, fontSize = 12.sp)
                                    }
                                    if (plan.characters.size > 1) {
                                        IconButton(onClick = {
                                            vm.patchPlanFields(characters = plan.characters.filterIndexed { i, _ -> i != idx })
                                        }) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "حذف", tint = KadrColors.ErrorRed)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            AuthoringSubTab.CHAPTERS -> {
                KadrCard {
                    Text("فصول القصة والسرد الكامل", color = KadrColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    KadrTextField(
                        value = plan.fullStoryNarrative,
                        onValueChange = { vm.patchPlanFields(fullStoryNarrative = it) },
                        label = "",
                        placeholder = "هنا نص القصة الكاملة المؤلفة بالذكاء الاصطناعي...",
                        minLines = 7
                    )
                }
            }

            AuthoringSubTab.STRUCTURE -> {
                KadrCard {
                    Text("أسلوب التحريك والإخراج البصري", color = KadrColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        StudioCatalog.animationStyles.forEach { st ->
                            SelectableChip(label = st, selected = plan.animationStyle == st, onClick = { vm.patchPlanFields(animationStyle = st) })
                        }
                    }
                    Text("الإضاءة ولوحة الألوان", color = KadrColors.Gold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        StudioCatalog.visualStyles.forEach { vs ->
                            SelectableChip(label = vs, selected = vm.visualStyle == vs, onClick = { vm.visualStyle = vs })
                        }
                    }
                    Text("عدد المشاهد: ${vm.sceneCount}", color = KadrColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Slider(
                        value = vm.sceneCount.toFloat(),
                        onValueChange = { vm.sceneCount = it.toInt() },
                        valueRange = 3f..8f,
                        steps = 4,
                        colors = SliderDefaults.colors(thumbColor = KadrColors.Gold, activeTrackColor = KadrColors.Gold)
                    )
                }
            }
        }

        if (vm.statusText != null) {
            KadrCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = KadrColors.Gold)
                    Text(vm.statusText ?: "", color = KadrColors.GoldSoft, fontSize = 12.sp)
                }
            }
        }

        if (vm.errorMessage != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = KadrColors.ErrorBg,
                border = BorderStroke(1.dp, KadrColors.ErrorRed.copy(alpha = 0.5f))
            ) {
                Text(
                    text = vm.errorMessage ?: "",
                    color = KadrColors.ErrorRed,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        PrimaryGoldCta(
            text = if (vm.isBusy) "جاري تأليف الفيلم وتحويله لمشاهد..." else "التالي: الإخراج (حوّل قصتي إلى مشاهد)",
            enabled = !vm.isBusy,
            onClick = {
                val hasInput = plan.storyInput.isNotBlank() || vm.characterPhotos.isNotEmpty() || vm.videoReference != null
                if (hasInput) {
                    vm.generateProduction(autoProduceMedia = false, targetStage = StudioStage.DIRECTING)
                } else {
                    vm.selectStage(StudioStage.DIRECTING)
                }
            }
        )
        Spacer(Modifier.height(12.dp))
    }
}
