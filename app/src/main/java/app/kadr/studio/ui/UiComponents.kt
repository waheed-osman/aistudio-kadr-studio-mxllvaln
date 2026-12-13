package app.kadr.studio.ui

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kadr.studio.media.CinemaRenderer
import app.kadr.studio.model.StudioStage

@Composable
fun KadrCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = KadrColors.CardSurface,
        border = BorderStroke(1.dp, KadrColors.CardBorder)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

@Composable
fun KadrTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String = "",
    minLines: Int = 1,
    ltr: Boolean = false,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (label.isNotBlank()) {
            Text(
                text = label,
                color = KadrColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder, color = KadrColors.TextMuted, fontSize = 12.sp) },
            minLines = minLines,
            textStyle = TextStyle(
                color = KadrColors.TextPrimary,
                fontSize = 13.sp,
                textDirection = if (ltr) TextDirection.Ltr else TextDirection.Content
            ),
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = KadrColors.CanvasBg,
                unfocusedContainerColor = KadrColors.CanvasBg,
                focusedBorderColor = KadrColors.Gold,
                unfocusedBorderColor = KadrColors.CardBorder,
                cursorColor = KadrColors.Gold
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun SelectableChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) KadrColors.Gold.copy(alpha = 0.18f) else KadrColors.CanvasBg,
        border = BorderStroke(1.dp, if (selected) KadrColors.Gold else KadrColors.CardBorder),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            color = if (selected) KadrColors.GoldSoft else KadrColors.TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}

@Composable
fun PrimaryGoldCta(
    text: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(999.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = KadrColors.Gold,
            contentColor = KadrColors.CanvasBg,
            disabledContainerColor = KadrColors.Gold.copy(alpha = 0.45f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
    ) {
        Text(text = text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

@Composable
fun VisualPreviewImage(
    source: String?,
    widthPx: Int = 640,
    heightPx: Int = 360,
    modifier: Modifier = Modifier
) {
    val bmp: Bitmap? = remember(source, widthPx, heightPx) {
        CinemaRenderer.decodeVisualToBitmap(source, widthPx, heightPx)
    }
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.clip(RoundedCornerShape(12.dp))
        )
    } else {
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(12.dp))
                .background(KadrColors.CanvasBg)
                .border(1.dp, KadrColors.CardBorder, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Brush,
                contentDescription = null,
                tint = KadrColors.TextMuted,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
fun KadrTopAndStepperBar(
    activeStage: StudioStage,
    readyVisuals: Int,
    totalScenes: Int,
    hasStory: Boolean,
    hasScenes: Boolean,
    hasReadyMovie: Boolean,
    onSelectStage: (StudioStage) -> Unit,
    onOpenProjects: () -> Unit,
    onOpenBible: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().background(KadrColors.TopBarBg)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "كادر",
                color = KadrColors.GoldSoft,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = activeStage.title,
                color = KadrColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenProjects) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = "المشاريع", tint = KadrColors.TextPrimary)
                }
                IconButton(onClick = onOpenBible) {
                    Icon(Icons.Rounded.MenuBook, contentDescription = "دليل الاتساق", tint = KadrColors.TextPrimary)
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Rounded.Settings, contentDescription = "الإعدادات", tint = KadrColors.Gold)
                }
            }
        }

        // 4-Step Pipeline Stepper
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(KadrColors.StepperBg)
                .border(1.dp, KadrColors.CardBorder)
                .padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            StudioStage.entries.forEachIndexed { idx, st ->
                val isActive = st == activeStage
                val done = when (st) {
                    StudioStage.AUTHORING -> hasStory
                    StudioStage.DIRECTING -> hasScenes
                    StudioStage.PRODUCTION -> totalScenes > 0 && readyVisuals == totalScenes
                    StudioStage.MOVIE -> hasReadyMovie
                }
                val label = if (st == StudioStage.PRODUCTION && totalScenes > 0) {
                    "الإنتاج $readyVisuals/$totalScenes"
                } else st.shortLabel

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isActive) Color(0xFF15243A) else Color.Transparent)
                        .clickable { onSelectStage(st) }
                        .padding(vertical = 6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(if (done) KadrColors.Emerald else Color.Transparent)
                            .border(
                                width = if (isActive && !done) 2.dp else 1.dp,
                                color = when {
                                    done -> KadrColors.Emerald
                                    isActive -> KadrColors.Gold
                                    else -> KadrColors.TextMuted
                                },
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (done) {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = null,
                                tint = Color(0xFF051B11),
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Text(
                                text = "${idx + 1}",
                                color = if (isActive) KadrColors.GoldSoft else KadrColors.TextMuted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = label,
                        color = if (isActive) KadrColors.Gold else if (done) KadrColors.TextPrimary else KadrColors.TextMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun KadrBottomNavBar(
    activeStage: StudioStage,
    onSelectStage: (StudioStage) -> Unit
) {
    NavigationBar(
        containerColor = KadrColors.TopBarBg,
        contentColor = KadrColors.TextPrimary
    ) {
        val items = listOf(
            StudioStage.AUTHORING to Icons.Rounded.Edit,
            StudioStage.DIRECTING to Icons.Rounded.Movie,
            StudioStage.PRODUCTION to Icons.Rounded.Brush,
            StudioStage.MOVIE to Icons.Rounded.VideoLibrary
        )
        items.forEach { (stage, icon) ->
            val selected = activeStage == stage
            NavigationBarItem(
                selected = selected,
                onClick = { onSelectStage(stage) },
                icon = { Icon(icon, contentDescription = stage.shortLabel) },
                label = { Text(stage.shortLabel, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = KadrColors.GoldSoft,
                    selectedTextColor = KadrColors.GoldSoft,
                    indicatorColor = KadrColors.Gold.copy(alpha = 0.20f),
                    unselectedIconColor = KadrColors.TextMuted,
                    unselectedTextColor = KadrColors.TextMuted
                )
            )
        }
    }
}
