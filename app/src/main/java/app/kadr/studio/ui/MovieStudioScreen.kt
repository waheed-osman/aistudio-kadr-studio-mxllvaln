package app.kadr.studio.ui

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kadr.studio.media.CinemaRenderer
import app.kadr.studio.model.VideoAspectRatio
import app.kadr.studio.model.VideoExportFormat
import app.kadr.studio.viewmodel.StudioViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MovieStudioScreen(vm: StudioViewModel) {
    val context = LocalContext.current
    val plan = vm.activePlan
    val timeline = CinemaRenderer.computeTimeline(plan)
    val totalSec = timeline.totalDuration.toFloat().coerceAtLeast(1f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Editing Options Card (خيارات المونتاج)
        KadrCard {
            Text("خيارات المونتاج", color = KadrColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)

            @Composable
            fun OptionToggleRow(label: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(label, color = KadrColors.TextPrimary, fontSize = 13.sp)
                    Switch(
                        checked = checked,
                        onCheckedChange = {
                            onToggle(it)
                            vm.refreshPreviewFrame(vm.previewTimeSec)
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = KadrColors.Teal)
                    )
                }
            }

            OptionToggleRow("تعليق صوتي عربي", vm.useVoiceover) { vm.useVoiceover = it }
            OptionToggleRow("ترجمة مكتوبة على الشاشة", vm.showSubtitles) { vm.showSubtitles = it }
            OptionToggleRow("موسيقى خلفية", vm.useMusic) { vm.useMusic = it }
            OptionToggleRow("أشرطة سينمائية (2.39:1)", vm.cinematicLetterbox) { vm.cinematicLetterbox = it }

            if (vm.sourceVideoUri != null) {
                OptionToggleRow("دمج لقطات الفيديو المرفوع", vm.useSourceVideoFootage) { vm.useSourceVideoFootage = it }
            }
            if (plan.characters.any { !it.referenceImageDataUrl.isNullOrBlank() }) {
                OptionToggleRow("إظهار صورة الشخصية المرجعية", vm.showCharacterCameo) { vm.showCharacterCameo = it }
            }

            Text("نسبة العرض:", color = KadrColors.Gold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                VideoAspectRatio.entries.forEach { ratio ->
                    SelectableChip(
                        label = ratio.label,
                        selected = vm.aspectRatio == ratio,
                        onClick = {
                            vm.aspectRatio = ratio
                            vm.rebuildMovieCache(plan)
                            vm.refreshPreviewFrame(vm.previewTimeSec)
                        }
                    )
                }
            }
        }

        // Live Interactive Movie Player Card
        KadrCard {
            Text("معاينة الفيلم الحي", color = KadrColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)

            val previewBmp = vm.previewFrameBitmap
            val aspectFloat = vm.aspectRatio.width.toFloat() / vm.aspectRatio.height.toFloat()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(aspectFloat.coerceIn(0.56f, 2.35f))
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black)
                    .border(1.dp, KadrColors.CardBorder, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (previewBmp != null) {
                    Image(
                        bitmap = previewBmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { vm.togglePreviewPlayback() },
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = KadrColors.Gold, contentColor = KadrColors.CanvasBg)
                ) {
                    Icon(
                        if (vm.isPlayingPreview) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (vm.isPlayingPreview) "إيقاف" else "تشغيل", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                IconButton(onClick = {
                    vm.stopPreviewPlayback()
                    vm.refreshPreviewFrame(0.0)
                }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "إعادة", tint = KadrColors.TextPrimary)
                }

                Slider(
                    value = vm.previewTimeSec.toFloat(),
                    onValueChange = { vm.refreshPreviewFrame(it.toDouble()) },
                    valueRange = 0f..totalSec,
                    colors = SliderDefaults.colors(thumbColor = KadrColors.Gold, activeTrackColor = KadrColors.Gold),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Format Picker & Native Android Hardware Video Export Card
        KadrCard {
            Text("اختر صيغة تصدير وتحميل الفيلم", color = KadrColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                VideoExportFormat.entries.forEach { fmt ->
                    SelectableChip(
                        label = ".${fmt.ext.uppercase()} · ${fmt.note}",
                        selected = vm.exportFormat == fmt,
                        onClick = { vm.exportFormat = fmt }
                    )
                }
            }

            if (vm.isExportingVideo) {
                Text("${vm.exportStatusText} (${vm.exportProgress}%)", color = KadrColors.GoldSoft, fontSize = 12.sp)
                LinearProgressIndicator(
                    progress = { (vm.exportProgress / 100f).coerceIn(0f, 1f) },
                    color = KadrColors.Gold,
                    trackColor = KadrColors.CanvasBg,
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(999.dp))
                )
            }

            Button(
                onClick = { vm.exportFinalMovie() },
                enabled = !vm.isExportingVideo && !vm.isBusy,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = KadrColors.Gold, contentColor = KadrColors.CanvasBg),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                if (vm.isExportingVideo) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = KadrColors.CanvasBg)
                    Spacer(Modifier.width(8.dp))
                    Text("جاري الإنتاج (${vm.exportProgress}%)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                } else {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("إنتاج وحفظ الفيلم (${vm.exportFormat.ext.uppercase()})", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }

            val exported = vm.lastExportedVideo
            if (exported != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = KadrColors.CanvasBg,
                    border = BorderStroke(1.dp, KadrColors.Emerald.copy(alpha = 0.6f))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = KadrColors.Emerald, modifier = Modifier.size(16.dp))
                            Text(
                                "تم حفظ الفيلم في: ${exported.savedDisplayPath} (${exported.sizeBytes / 1024} KB)",
                                color = KadrColors.TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (exported.contentUri != null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        val intent = Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(exported.contentUri, if (exported.format == VideoExportFormat.GIF) "image/gif" else "video/*")
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(intent, "فتح الفيلم"))
                                    },
                                    border = BorderStroke(1.dp, KadrColors.Gold)
                                ) {
                                    Icon(Icons.Rounded.Movie, contentDescription = null, tint = KadrColors.Gold, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("تشغيل الفيلم", color = KadrColors.GoldSoft, fontSize = 12.sp)
                                }

                                OutlinedButton(
                                    onClick = {
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = if (exported.format == VideoExportFormat.GIF) "image/gif" else "video/*"
                                            putExtra(Intent.EXTRA_STREAM, exported.contentUri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(share, "مشاركة الفيلم"))
                                    },
                                    border = BorderStroke(1.dp, KadrColors.CardBorder)
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, tint = KadrColors.TextPrimary, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("مشاركة", color = KadrColors.TextPrimary, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }

            if (vm.errorMessage != null) {
                Text(vm.errorMessage ?: "", color = KadrColors.ErrorRed, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}
