package app.kadr.studio.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.kadr.studio.ai.GeminiNativeClient
import app.kadr.studio.model.DialogueLanguage
import app.kadr.studio.viewmodel.StudioViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsModal(
    vm: StudioViewModel,
    onDismiss: () -> Unit
) {
    val cfg = vm.modelConfig
    val plan = vm.activePlan
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            shape = RoundedCornerShape(20.dp),
            color = KadrColors.StepperBg,
            border = BorderStroke(1.dp, KadrColors.CardBorder)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Google AI Studio (مجاني) + المفتاح والنماذج",
                        color = KadrColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "إغلاق", tint = KadrColors.TextPrimary)
                    }
                }

                // Built-in Google AI Studio Free Provider Banner
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = KadrColors.CanvasBg,
                    border = BorderStroke(1.dp, KadrColors.Gold.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "المزوّد المجاني المدمج: ${GeminiNativeClient.GOOGLE_AI_STUDIO_NAME}",
                            color = KadrColors.GoldSoft,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Text(
                            "الخانات متروكة فارغة لسهولة النسخ واللصق. لو تركت خانة النموذج فارغة يشتغل التطبيق تلقائياً على نموذج Google AI Studio المجاني.",
                            color = KadrColors.TextMuted,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey"))
                                    )
                                }
                            },
                            border = BorderStroke(1.dp, KadrColors.Gold.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = KadrColors.Gold, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("فتح Google AI Studio لنسخ مفتاح مجاني", color = KadrColors.GoldSoft, fontSize = 12.sp)
                        }
                    }
                }

                // Dialect selector
                Text("لغة الفيلم والحوار:", color = KadrColors.Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        placeholder = "اكتب اللهجة أو اللغة المخصصة..."
                    )
                }

                // 1. Empty API Key Box
                KadrTextField(
                    value = cfg.apiKey,
                    onValueChange = { vm.updateModelConfig(cfg.copy(apiKey = it)) },
                    label = "مفتاح Google AI Studio المجاني (API Key)",
                    placeholder = "فارغ — الصق مفتاح Google AI Studio هنا",
                    ltr = true
                )
                PasteClearActions(
                    onPaste = { vm.updateModelConfig(cfg.copy(apiKey = it)) },
                    onClear = { vm.updateModelConfig(cfg.copy(apiKey = "")) },
                    clipboardTextProvider = { clipboard.getText()?.text?.trim().orEmpty() }
                )

                // 2. Empty Text / Scenario Model Box
                KadrTextField(
                    value = cfg.textModel,
                    onValueChange = { vm.updateModelConfig(cfg.copy(textModel = it)) },
                    label = "نموذج التأليف والسيناريو",
                    placeholder = "فارغ — الصق اسم النموذج أو اتركه فارغاً للمجاني التلقائي",
                    ltr = true
                )
                PasteClearActions(
                    onPaste = { vm.updateModelConfig(cfg.copy(textModel = it)) },
                    onClear = { vm.updateModelConfig(cfg.copy(textModel = "")) },
                    clipboardTextProvider = { clipboard.getText()?.text?.trim().orEmpty() }
                )

                // 3. Empty Visual / Storyboard Model Box
                KadrTextField(
                    value = cfg.visualModel,
                    onValueChange = { vm.updateModelConfig(cfg.copy(visualModel = it)) },
                    label = "نموذج رسم الشخصيات والمشاهد",
                    placeholder = "فارغ — الصق اسم النموذج أو اتركه فارغاً للمجاني التلقائي",
                    ltr = true
                )
                PasteClearActions(
                    onPaste = { vm.updateModelConfig(cfg.copy(visualModel = it)) },
                    onClear = { vm.updateModelConfig(cfg.copy(visualModel = "")) },
                    clipboardTextProvider = { clipboard.getText()?.text?.trim().orEmpty() }
                )

                // 4. Empty Voice / TTS Model Box
                KadrTextField(
                    value = cfg.ttsModel,
                    onValueChange = { vm.updateModelConfig(cfg.copy(ttsModel = it)) },
                    label = "نموذج الصوت والدبلجة (TTS)",
                    placeholder = "فارغ — الصق اسم نموذج الصوت أو اتركه فارغاً للمجاني التلقائي",
                    ltr = true
                )
                PasteClearActions(
                    onPaste = { vm.updateModelConfig(cfg.copy(ttsModel = it)) },
                    onClear = { vm.updateModelConfig(cfg.copy(ttsModel = "")) },
                    clipboardTextProvider = { clipboard.getText()?.text?.trim().orEmpty() }
                )

                // Discovered models from user's Google AI Studio key
                if (vm.discoveredModels.isNotEmpty()) {
                    Text(
                        "النماذج المتاحة في حسابك على Google AI Studio (اضغط لملء خانة النص):",
                        color = KadrColors.GoldSoft,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        vm.discoveredModels.take(8).forEach { mName ->
                            SelectableChip(
                                label = mName,
                                selected = cfg.textModel == mName,
                                onClick = {
                                    if (mName.contains("tts", ignoreCase = true)) {
                                        vm.updateModelConfig(cfg.copy(ttsModel = mName))
                                    } else {
                                        vm.updateModelConfig(cfg.copy(textModel = mName))
                                    }
                                }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { vm.fetchGoogleAiStudioModels() },
                        enabled = !vm.isLoadingModels,
                        border = BorderStroke(1.dp, KadrColors.CardBorder),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (vm.isLoadingModels) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = KadrColors.Gold)
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = KadrColors.Gold, modifier = Modifier.size(15.dp))
                        }
                        Spacer(Modifier.width(4.dp))
                        Text("جلب النماذج", color = KadrColors.TextPrimary, fontSize = 11.sp)
                    }

                    Button(
                        onClick = { vm.testConnection() },
                        enabled = !vm.isTestingConnection,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = KadrColors.Gold, contentColor = KadrColors.CanvasBg),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (vm.isTestingConnection) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = KadrColors.CanvasBg)
                            Spacer(Modifier.width(6.dp))
                        }
                        Text("اختبار الاتصال الآن", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }

                Text(
                    text = "تفريغ كل الخانات (المفتاح والنماذج)",
                    color = KadrColors.TextMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.clickable {
                        vm.updateModelConfig(cfg.copy(apiKey = "", textModel = "", visualModel = "", ttsModel = ""))
                    }
                )

                val testRes = vm.connectionResult
                if (testRes != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (testRes.ok) KadrColors.Emerald.copy(alpha = 0.15f) else KadrColors.ErrorBg,
                        border = BorderStroke(1.dp, if (testRes.ok) KadrColors.Emerald else KadrColors.ErrorRed)
                    ) {
                        Text(
                            text = testRes.message,
                            color = if (testRes.ok) KadrColors.Emerald else KadrColors.ErrorRed,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PasteClearActions(
    onPaste: (String) -> Unit,
    onClear: () -> Unit,
    clipboardTextProvider: () -> String
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(
            onClick = {
                val clip = clipboardTextProvider()
                if (clip.isNotEmpty()) onPaste(clip)
            },
            border = BorderStroke(1.dp, KadrColors.Gold.copy(alpha = 0.55f)),
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(Icons.Rounded.ContentPaste, contentDescription = null, tint = KadrColors.Gold, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text("لصق من الحافظة", color = KadrColors.GoldSoft, fontSize = 11.sp)
        }
        Text(
            text = "مسح",
            color = KadrColors.TextMuted,
            fontSize = 11.sp,
            modifier = Modifier
                .clickable { onClear() }
                .padding(horizontal = 6.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun ProjectsModal(
    vm: StudioViewModel,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            shape = RoundedCornerShape(20.dp),
            color = KadrColors.StepperBg,
            border = BorderStroke(1.dp, KadrColors.CardBorder)
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("المشاريع المحفوظة", color = KadrColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = null, tint = KadrColors.TextPrimary) }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { vm.createNewBlankPlan(); onDismiss() },
                        colors = ButtonDefaults.buttonColors(containerColor = KadrColors.Gold, contentColor = KadrColors.CanvasBg)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("فيلم جديد", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { vm.loadSamplePlan(); onDismiss() },
                        border = BorderStroke(1.dp, KadrColors.Gold)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = KadrColors.Gold, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("مثال سامي والقطة", color = KadrColors.GoldSoft, fontSize = 12.sp)
                    }
                }

                vm.plans.forEach { p ->
                    val active = p.id == vm.activePlan.id
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) KadrColors.Gold.copy(alpha = 0.14f) else KadrColors.CanvasBg,
                        border = BorderStroke(1.dp, if (active) KadrColors.Gold else KadrColors.CardBorder),
                        modifier = Modifier.fillMaxWidth().clickable { vm.selectPlan(p.id); onDismiss() }
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(p.projectTitle, color = KadrColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("${p.genre} · ${p.scenes.size} مشاهد", color = KadrColors.TextMuted, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BibleModal(
    vm: StudioViewModel,
    onDismiss: () -> Unit
) {
    val plan = vm.activePlan
    val clipboard = LocalClipboardManager.current
    val masterPrompt = buildString {
        appendLine("Title: ${plan.projectTitleEn} (${plan.projectTitle})")
        appendLine("Style: ${plan.visualStyleEn}")
        appendLine("Camera: ${plan.cameraPackage}")
        plan.characters.forEach { appendLine("- ${it.name}: ${it.visualAnchorEn}") }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            shape = RoundedCornerShape(20.dp),
            color = KadrColors.StepperBg,
            border = BorderStroke(1.dp, KadrColors.CardBorder)
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("البرومبت الرئيسي ودليل الاتساق", color = KadrColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = null, tint = KadrColors.TextPrimary) }
                }

                Surface(shape = RoundedCornerShape(12.dp), color = KadrColors.CanvasBg, border = BorderStroke(1.dp, KadrColors.CardBorder)) {
                    Text(masterPrompt, color = KadrColors.TextMuted, fontSize = 12.sp, modifier = Modifier.padding(12.dp))
                }

                Button(
                    onClick = { clipboard.setText(AnnotatedString(masterPrompt)) },
                    colors = ButtonDefaults.buttonColors(containerColor = KadrColors.Gold, contentColor = KadrColors.CanvasBg),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("نسخ البرومبت الرئيسي", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
    }
}
