package app.kadr.studio

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import app.kadr.studio.model.StudioStage
import app.kadr.studio.ui.AuthoringScreen
import app.kadr.studio.ui.BibleModal
import app.kadr.studio.ui.DirectingScreen
import app.kadr.studio.ui.KadrBottomNavBar
import app.kadr.studio.ui.KadrColors
import app.kadr.studio.ui.KadrTheme
import app.kadr.studio.ui.KadrTopAndStepperBar
import app.kadr.studio.ui.MovieStudioScreen
import app.kadr.studio.ui.ProductionScreen
import app.kadr.studio.ui.ProjectsModal
import app.kadr.studio.ui.SettingsModal
import app.kadr.studio.viewmodel.StudioViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            KadrTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    val vm: StudioViewModel = viewModel()
                    val context = LocalContext.current

                    var showSettings by remember { mutableStateOf(false) }
                    var showProjects by remember { mutableStateOf(false) }
                    var showBible by remember { mutableStateOf(false) }
                    var pendingCharacterIdx by remember { mutableIntStateOf(-1) }
                    var pendingSceneNumber by remember { mutableIntStateOf(-1) }

                    val pickIntakePhotos = rememberLauncherForActivityResult(
                        LocalMultiFilePicker()
                    ) { uris ->
                        uris.forEach { vm.addUploadedCharacterPhoto(it) }
                    }

                    val takeCameraPreview = rememberLauncherForActivityResult(
                        ActivityResultContracts.TakePicturePreview()
                    ) { bmp ->
                        if (bmp != null) vm.addCameraCharacterBitmap(bmp)
                    }

                    val requestCameraPermission = rememberLauncherForActivityResult(
                        ActivityResultContracts.RequestPermission()
                    ) { granted ->
                        if (granted) takeCameraPreview.launch(null)
                    }

                    val pickReferenceVideo = rememberLauncherForActivityResult(
                        LocalFilePicker()
                    ) { uri ->
                        if (uri != null) vm.attachVideoFromUri(uri)
                    }

                    val pickCharPortrait = rememberLauncherForActivityResult(
                        LocalFilePicker()
                    ) { uri ->
                        if (uri != null && pendingCharacterIdx >= 0) {
                            vm.setCharacterPhotoFromUri(pendingCharacterIdx, uri)
                        }
                    }

                    val pickSceneVisual = rememberLauncherForActivityResult(
                        LocalFilePicker()
                    ) { uri ->
                        if (uri != null && pendingSceneNumber > 0) {
                            vm.setSceneImageFromUri(pendingSceneNumber, uri)
                        }
                    }

                    val plan = vm.activePlan
                    val readyVisuals = plan.scenes.count { !it.previewSvgOrDataUrl.isNullOrBlank() }

                    Scaffold(
                        containerColor = KadrColors.CanvasBg,
                        topBar = {
                            KadrTopAndStepperBar(
                                activeStage = vm.activeStage,
                                readyVisuals = readyVisuals,
                                totalScenes = plan.scenes.size,
                                hasStory = (plan.storyInput + plan.fullStoryNarrative).isNotBlank(),
                                hasScenes = plan.scenes.isNotEmpty(),
                                hasReadyMovie = plan.scenes.isNotEmpty() && readyVisuals == plan.scenes.size,
                                onSelectStage = { vm.selectStage(it) },
                                onOpenProjects = { showProjects = true },
                                onOpenBible = { showBible = true },
                                onOpenSettings = { showSettings = true }
                            )
                        },
                        bottomBar = {
                            KadrBottomNavBar(
                                activeStage = vm.activeStage,
                                onSelectStage = { vm.selectStage(it) }
                            )
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(KadrColors.CanvasBg)
                                .padding(innerPadding)
                        ) {
                            when (vm.activeStage) {
                                StudioStage.AUTHORING -> AuthoringScreen(
                                    vm = vm,
                                    onPickCharacterPhotos = { pickIntakePhotos.launch("image/*") },
                                    onTakeCameraPhoto = {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context, Manifest.permission.CAMERA
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (granted) {
                                            takeCameraPreview.launch(null)
                                        } else {
                                            requestCameraPermission.launch(Manifest.permission.CAMERA)
                                        }
                                    },
                                    onPickReferenceVideo = { pickReferenceVideo.launch("video/*") },
                                    onOpenSettings = { showSettings = true }
                                )

                                StudioStage.DIRECTING -> DirectingScreen(vm = vm)

                                StudioStage.PRODUCTION -> ProductionScreen(
                                    vm = vm,
                                    onPickCharacterImage = { idx ->
                                        pendingCharacterIdx = idx
                                        pickCharPortrait.launch("image/*")
                                    },
                                    onPickSceneImage = { sn ->
                                        pendingSceneNumber = sn
                                        pickSceneVisual.launch("image/*")
                                    }
                                )

                                StudioStage.MOVIE -> MovieStudioScreen(vm = vm)
                            }
                        }
                    }

                    if (showSettings) {
                        SettingsModal(vm = vm, onDismiss = { showSettings = false })
                    }
                    if (showProjects) {
                        ProjectsModal(vm = vm, onDismiss = { showProjects = false })
                    }
                    if (showBible) {
                        BibleModal(vm = vm, onDismiss = { showBible = false })
                    }
                }
            }
        }
    }
}
