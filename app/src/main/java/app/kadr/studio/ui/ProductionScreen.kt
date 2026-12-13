package app.kadr.studio.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kadr.studio.model.CinemaVoiceName
import app.kadr.studio.model.StudioStage
import app.kadr.studio.viewmodel.StudioViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProductionScreen(
    vm: StudioViewModel,
    onPickCharacterImage: (Int) -> Unit,
    onPickSceneImage: (Int) -> Unit
) {
    val plan = vm.activePlan
    var editingScenePrompt by remember { mutableIntStateOf(-1) }
    var draftDesc by remember { mutableStateOf("") }
    var draftPromptEn by remember { mutableStateOf("") }

    val readyVisuals = plan.scenes.count { !it.previewSvgOrDataUrl.isNullOrBlank() }
    val dialogueScenes = plan.scenes.filter { it.hasDialogue && it.arabicScript.isNotBlank() }
    val readyVoices = dialogueScenes.count { !it.generatedWavPath.isNullOrBlank() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Bulk Actions Card
        KadrCard {
            Text(
                "تجهيز الرسومات والأصوات ($readyVisuals/${plan.scenes.size} مشهد · $readyVoices/${dialogueScenes.size} صوت)",
                color = KadrColors.TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { vm.generateAllMissingVisuals() },
                    enabled = !vm.isBusy && vm.generatingVisualScene == -1,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = KadrColors.Gold, contentColor = KadrColors.CanvasBg),
                    modifier = Modifier.weight(1f).height(44.dp)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("ارسم كل المشاهد", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = { vm.generateAllMissingVoices() },
                    enabled = !vm.isBusy && vm.generatingVoiceScene == -1,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = KadrColors.Teal, contentColor = Color.White),
                    modifier = Modifier.weight(1f).height(44.dp)
                ) {
                    Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("توليد كل الأصوات", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (vm.statusText != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = KadrColors.Gold)
                    Text(vm.statusText ?: "", color = KadrColors.GoldSoft, fontSize = 12.sp)
                }
            }
            if (vm.errorMessage != null) {
                Text(vm.errorMessage ?: "", color = KadrColors.ErrorRed, fontSize = 12.sp)
            }
        }

        // Character Continuity Card
        KadrCard {
            Text(
                "الشخصيات (لتثبيت الشكل بين المشاهد)",
                color = KadrColors.TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )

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
                                widthPx = 180,
                                heightPx = 180,
                                modifier = Modifier.size(64.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ch.name, color = KadrColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(ch.role, color = KadrColors.Gold, fontSize = 11.sp)
                                Text(ch.visualAnchorEn, color = KadrColors.TextMuted, fontSize = 11.sp, maxLines = 2)
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { vm.generateCharacterPortrait(idx) },
                                enabled = vm.drawingCharacterIndex != idx,
                                border = BorderStroke(1.dp, KadrColors.Gold.copy(alpha = 0.65f)),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                if (vm.drawingCharacterIndex == idx) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Rounded.Brush, contentDescription = null, tint = KadrColors.Gold, modifier = Modifier.size(14.dp))
                                }
                                Spacer(Modifier.width(4.dp))
                                Text("ارسم الشخصية", color = KadrColors.GoldSoft, fontSize = 11.sp)
                            }

                            OutlinedButton(
                                onClick = { onPickCharacterImage(idx) },
                                border = BorderStroke(1.dp, KadrColors.CardBorder),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = KadrColors.TextPrimary, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("ارفع صورة", color = KadrColors.TextPrimary, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }

        // Scene Visual & Audio Cards
        plan.scenes.forEach { sc ->
            val isDrawing = vm.generatingVisualScene == sc.sceneNumber
            val isVoicing = vm.generatingVoiceScene == sc.sceneNumber

            KadrCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "المشهد ${sc.sceneNumber} · ${sc.title}",
                        color = KadrColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        modifier = Modifier.weight(1f)
                    )
                    if (!sc.previewSvgOrDataUrl.isNullOrBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = KadrColors.Emerald, modifier = Modifier.size(15.dp))
                            Text("صورة ✓", color = KadrColors.Emerald, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Text(sc.dramaticDescription, color = KadrColors.TextMuted, fontSize = 13.sp, lineHeight = 19.sp)

                VisualPreviewImage(
                    source = sc.previewSvgOrDataUrl,
                    widthPx = 640,
                    heightPx = 360,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { vm.generateSingleStoryboard(sc.sceneNumber) },
                        enabled = !isDrawing,
                        border = BorderStroke(1.dp, KadrColors.Gold.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        if (isDrawing) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = KadrColors.Gold, modifier = Modifier.size(14.dp))
                        }
                        Spacer(Modifier.width(4.dp))
                        Text(if (!sc.previewSvgOrDataUrl.isNullOrBlank()) "إعادة الصورة" else "ارسم المشهد", color = KadrColors.GoldSoft, fontSize = 12.sp)
                    }

                    OutlinedButton(
                        onClick = { onPickSceneImage(sc.sceneNumber) },
                        border = BorderStroke(1.dp, KadrColors.CardBorder),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = KadrColors.TextPrimary, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("ارفع صورة من الهاتف", color = KadrColors.TextPrimary, fontSize = 12.sp)
                    }

                    OutlinedButton(
                        onClick = {
                            if (editingScenePrompt == sc.sceneNumber) {
                                editingScenePrompt = -1
                            } else {
                                draftDesc = sc.dramaticDescription
                                draftPromptEn = sc.masterPromptEn
                                editingScenePrompt = sc.sceneNumber
                            }
                        },
                        border = BorderStroke(1.dp, Color.Transparent)
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, tint = KadrColors.Gold, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("تعديل الوصف", color = KadrColors.Gold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                if (editingScenePrompt == sc.sceneNumber) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = KadrColors.CanvasBg,
                        border = BorderStroke(1.dp, KadrColors.CardBorder)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            KadrTextField(value = draftDesc, onValueChange = { draftDesc = it }, label = "الوصف الدرامي", minLines = 2)
                            KadrTextField(value = draftPromptEn, onValueChange = { draftPromptEn = it }, label = "البرومبت البصري (EN)", minLines = 2, ltr = true)
                            Button(
                                onClick = {
                                    vm.updateSceneInline(
                                        sceneNumber = sc.sceneNumber,
                                        dramaticDescription = draftDesc,
                                        masterPromptEn = draftPromptEn,
                                        redrawAfter = true
                                    )
                                    editingScenePrompt = -1
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = KadrColors.Gold, contentColor = KadrColors.CanvasBg)
                            ) {
                                Text("حفظ وإعادة الرسم", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Voice Generation Strip
                if (sc.hasDialogue && sc.arabicScript.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = KadrColors.CanvasBg,
                        border = BorderStroke(1.dp, KadrColors.CardBorder)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("${sc.speaker}: ${sc.arabicScript}", color = KadrColors.TextPrimary, fontSize = 12.sp)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                CinemaVoiceName.entries.forEach { v ->
                                    SelectableChip(
                                        label = v.voiceId,
                                        selected = sc.selectedVoice == v,
                                        onClick = { vm.generateSingleVoice(sc.sceneNumber, v) }
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { vm.generateSingleVoice(sc.sceneNumber, sc.selectedVoice) },
                                    enabled = !isVoicing,
                                    colors = ButtonDefaults.buttonColors(containerColor = KadrColors.Teal, contentColor = Color.White)
                                ) {
                                    if (isVoicing) {
                                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Color.White)
                                    } else {
                                        Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(14.dp))
                                    }
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (!sc.generatedWavPath.isNullOrBlank()) "إعادة الصوت" else "توليد الصوت", fontSize = 12.sp)
                                }

                                val wavPath = sc.generatedWavPath
                                if (!wavPath.isNullOrBlank()) {
                                    OutlinedButton(
                                        onClick = { vm.playSingleWavFile(wavPath) },
                                        border = BorderStroke(1.dp, KadrColors.Gold.copy(alpha = 0.6f))
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = KadrColors.Gold, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("تشغيل الصوت", color = KadrColors.GoldSoft, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        PrimaryGoldCta(
            text = "التالي: المونتاج والفيلم النهائي",
            onClick = { vm.selectStage(StudioStage.MOVIE) }
        )
        Spacer(Modifier.height(12.dp))
    }
}
