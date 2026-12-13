package app.kadr.studio.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import app.kadr.studio.model.StudioStage
import app.kadr.studio.viewmodel.StudioViewModel

@Composable
fun DirectingScreen(vm: StudioViewModel) {
    val plan = vm.activePlan
    var useAuthoringStory by remember { mutableStateOf(true) }
    var customStory by remember(plan.id) { mutableStateOf(plan.storyInput.ifBlank { plan.fullStoryNarrative }) }
    var expandedScene by remember { mutableIntStateOf(-1) }
    var refineNotes by remember { mutableStateOf<Map<Int, String>>(emptyMap()) }

    val effectiveStory = if (useAuthoringStory) plan.storyInput.ifBlank { plan.fullStoryNarrative } else customStory
    val totalSec = plan.scenes.sumOf { it.durationSeconds }
    val readyVisuals = plan.scenes.count { !it.previewSvgOrDataUrl.isNullOrBlank() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Readiness Summary
        KadrCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(plan.projectTitle, color = KadrColors.GoldSoft, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        "${plan.scenes.size} مشاهد · $totalSec ثانية · $readyVisuals/${plan.scenes.size} رسمة جاهزة",
                        color = KadrColors.TextMuted,
                        fontSize = 12.sp
                    )
                }
                OutlinedButton(
                    onClick = { vm.selectStage(StudioStage.MOVIE) },
                    border = BorderStroke(1.dp, KadrColors.CardBorder),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("الفيلم النهائي", color = KadrColors.GoldSoft, fontSize = 12.sp)
                }
            }
        }

        // Screenplay Controls Card
        KadrCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("السيناريو والمشاهد", color = KadrColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("استخدم قصتي", color = KadrColors.TextMuted, fontSize = 11.sp)
                    Switch(
                        checked = useAuthoringStory,
                        onCheckedChange = { useAuthoringStory = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = KadrColors.Teal)
                    )
                }
            }

            KadrTextField(
                value = effectiveStory,
                onValueChange = {
                    useAuthoringStory = false
                    customStory = it
                },
                label = "",
                placeholder = "القصة أو الفكرة المطلوب تقسيمها لمشاهد...",
                minLines = 3
            )

            Text("عدد المشاهد: ${vm.sceneCount}", color = KadrColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Slider(
                value = vm.sceneCount.toFloat(),
                onValueChange = { vm.sceneCount = it.toInt() },
                valueRange = 3f..8f,
                steps = 4,
                colors = SliderDefaults.colors(thumbColor = KadrColors.Gold, activeTrackColor = KadrColors.Gold)
            )

            Button(
                onClick = { vm.generateProduction(effectiveStory, autoProduceMedia = false, targetStage = StudioStage.DIRECTING) },
                enabled = !vm.isBusy && effectiveStory.isNotBlank(),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = KadrColors.Gold, contentColor = KadrColors.CanvasBg),
                modifier = Modifier.fillMaxWidth().height(46.dp)
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("سيناريو جديد", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }

            Button(
                onClick = { vm.generateProduction(effectiveStory, autoProduceMedia = true, targetStage = StudioStage.MOVIE) },
                enabled = !vm.isBusy && effectiveStory.isNotBlank(),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = KadrColors.Teal, contentColor = Color.White),
                modifier = Modifier.fillMaxWidth().height(46.dp)
            ) {
                Icon(Icons.Rounded.Movie, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("من الفكرة إلى الفيلم بضغطة واحدة", fontWeight = FontWeight.Bold, fontSize = 13.sp)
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

        // Scene Cards
        plan.scenes.forEach { sc ->
            val isExpanded = expandedScene == sc.sceneNumber
            KadrCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "المشهد ${sc.sceneNumber} · ${sc.title}",
                            color = KadrColors.GoldSoft,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Text("${sc.timecode} · ${sc.durationSeconds}ث", color = KadrColors.TextMuted, fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = { expandedScene = if (isExpanded) -1 else sc.sceneNumber },
                        border = BorderStroke(1.dp, KadrColors.CardBorder),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, tint = KadrColors.Gold, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isExpanded) "إخفاء" else "عدل المشهد", color = KadrColors.GoldSoft, fontSize = 12.sp)
                    }
                }

                Text(sc.dramaticDescription, color = KadrColors.TextPrimary, fontSize = 13.sp, lineHeight = 20.sp)
                Text("الكاميرا: ${sc.shotType} · ${sc.cameraMovement}", color = KadrColors.TextMuted, fontSize = 11.sp)
                if (sc.arabicScript.isNotBlank()) {
                    Text("${sc.speaker}: «${sc.arabicScript}»", color = KadrColors.GoldSoft, fontSize = 12.sp)
                }

                if (isExpanded) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = KadrColors.CanvasBg,
                        border = BorderStroke(1.dp, KadrColors.CardBorder)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            KadrTextField(
                                value = sc.arabicScript,
                                onValueChange = { vm.updateSceneInline(sc.sceneNumber, arabicScript = it) },
                                label = "نص الحوار / التعليق الصوتي",
                                minLines = 2
                            )
                            Text("مدة المشهد: ${sc.durationSeconds} ثوانٍ", color = KadrColors.TextMuted, fontSize = 12.sp)
                            Slider(
                                value = sc.durationSeconds.toFloat(),
                                onValueChange = { vm.updateSceneInline(sc.sceneNumber, durationSeconds = it.toInt()) },
                                valueRange = 4f..15f,
                                colors = SliderDefaults.colors(thumbColor = KadrColors.Gold, activeTrackColor = KadrColors.Gold)
                            )

                            val note = refineNotes[sc.sceneNumber] ?: ""
                            KadrTextField(
                                value = note,
                                onValueChange = { refineNotes = refineNotes + (sc.sceneNumber to it) },
                                label = "تعديل ذكي للمشهد بالذكاء الاصطناعي",
                                placeholder = "مثال: اجعل زاوية الكاميرا درامية مع حوار أقصر..."
                            )
                            Button(
                                onClick = {
                                    vm.refineSceneWithAi(sc.sceneNumber, note)
                                    refineNotes = refineNotes + (sc.sceneNumber to "")
                                },
                                enabled = note.isNotBlank() && vm.refiningSceneNumber != sc.sceneNumber,
                                colors = ButtonDefaults.buttonColors(containerColor = KadrColors.Gold, contentColor = KadrColors.CanvasBg)
                            ) {
                                if (vm.refiningSceneNumber == sc.sceneNumber) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                } else {
                                    Text("تطبيق تعديل المخرج", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        PrimaryGoldCta(
            text = "التالي: الإنتاج (رسم المشاهد والأصوات)",
            onClick = { vm.selectStage(StudioStage.PRODUCTION) }
        )
        Spacer(Modifier.height(12.dp))
    }
}
