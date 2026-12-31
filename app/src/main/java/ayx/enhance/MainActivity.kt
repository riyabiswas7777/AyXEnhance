package ayx.enhance

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

// AyXlate card style, same across all AyX apps.
private val Bg = Color(0xFF000000)
private val Card = Color(0xFF14171D)
private val CardBorder = Color.White.copy(alpha = 0.08f)
private var Accent by mutableStateOf(Color(0xFF25D366))
private var CardCorner by mutableStateOf(28.dp)
private val OnBg = Color(0xFFF4F6FA)
private val Muted = Color(0xFFA5ABB8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val sharedUri: Uri? = if (intent?.action == Intent.ACTION_SEND) {
            if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
        } else null
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Accent,
                    background = Bg,
                    surface = Card,
                    onBackground = OnBg,
                    onSurface = OnBg,
                    onSurfaceVariant = Muted,
                )
            ) {
                Surface(Modifier.fillMaxSize(), color = Bg) {
                    EnhanceScreen(sharedUri)
                }
            }
        }
    }
}

// AyXlate bento card style: monochrome tonal cards, press scale + corner morph.
@Composable
private fun AyxCard(
    modifier: Modifier = Modifier,
    tone: Int = -1,
    content: @Composable () -> Unit,
) {
    val (container, _) = when (tone % 3) {
        1 -> Color(0xFF6B6D72) to Color.White
        2 -> Color(0xFFDADCDF) to Color(0xFF141517)
        0 -> Color(0xFF3E4044) to Color(0xFFF3F4F6)
        else -> Card to OnBg
    }
    Box(
        modifier
            .clip(RoundedCornerShape(CardCorner))
            .background(container)
            .border(1.dp, CardBorder, RoundedCornerShape(CardCorner))
            .padding(16.dp)
    ) { content() }
}

@Composable
private fun BentoToggle(
    title: String,
    sub: String,
    tone: Int,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val content = when (tone % 3) {
        2 -> Color(0xFF141517)
        else -> Color(0xFFF3F4F6)
    }
    PressScale(onClick = { onChange(!checked) }) {
        AyxCard(modifier.fillMaxWidth(), tone = tone) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, color = content, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Switch(
                        checked = checked,
                        onCheckedChange = onChange,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF0B0E11),
                            checkedTrackColor = Accent,
                            uncheckedTrackColor = Color(0xFF1F2227),
                        ),
                    )
                }
                Text(sub, color = content.copy(alpha = 0.78f), fontSize = 12.sp)
                Text(
                    if (checked) "ON" else "OFF",
                    color = if (checked) Accent else content.copy(alpha = 0.6f),
                    fontWeight = FontWeight.Bold, fontSize = 13.sp,
                )
            }
        }
    }
}

@Composable
private fun PressScale(onClick: () -> Unit, content: @Composable () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.95f else 1f,
        spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
        label = "press",
    )
    Box(
        Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clickable(interactionSource = interaction, indication = null) { onClick() }
    ) { content() }
}

@Composable
private fun EnhanceScreen(sharedUri: Uri?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var original by remember { mutableStateOf<Bitmap?>(null) }
    var enhanced by remember { mutableStateOf<Bitmap?>(null) }
    var processing by remember { mutableStateOf(false) }
    var aiProgress by remember { mutableStateOf(0) }
    var settings by remember { mutableStateOf(EnhanceSettings()) }
    var compare by remember { mutableFloatStateOf(0.5f) }
    var remainingMs by remember { mutableLongStateOf(AdUnlock.remainingMs(context)) }
    var adCountdown by remember { mutableStateOf<Int?>(null) }
    var modelDownloaded by remember { mutableStateOf(ModelPack.isDownloaded(context)) }
    var backend by remember { mutableStateOf(BackendConfig.cached(context)) }
    LaunchedEffect(Unit) {
        val cfg = BackendConfig.fetch(context)
        backend = cfg
        Accent = try {
            Color(android.graphics.Color.parseColor(cfg.accentColor))
        } catch (e: Exception) { Color(0xFF25D366) }
        CardCorner = cfg.cardCornerDp.dp
        settings = settings.copy(
            upscale2x = cfg.upscaleDefault,
            backgroundBlur = cfg.backgroundBlurDefault,
            blurStrength = cfg.blurStrength / 100f,
        )
    }
    var modelProgress by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            remainingMs = AdUnlock.remainingMs(context)
            delay(1000)
        }
    }

    fun load(uri: Uri) {
        scope.launch {
            val bmp = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            }
            if (bmp == null) {
                Toast.makeText(context, "Photo load nahi hui", Toast.LENGTH_SHORT).show()
            } else {
                original = bmp
                enhanced = null
            }
        }
    }

    LaunchedEffect(sharedUri) { sharedUri?.let { load(it) } }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri -> uri?.let { load(it) } }

    fun runEnhance() {
        val src = original ?: return
        if (AdUnlock.isLocked(context)) return
        processing = true
        aiProgress = 0
        scope.launch {
            enhanced = EnhanceEngine.enhance(context, src, settings) { aiProgress = it }
            processing = false
            compare = 0.5f
        }
    }

    Box(Modifier.fillMaxSize().background(Bg)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Pill header, AyXlate style
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(25.dp))
                    .background(Card)
                    .border(1.dp, CardBorder, RoundedCornerShape(25.dp))
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.AutoAwesome, null, tint = Accent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("AyX Enhance", color = OnBg, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (remainingMs > 0) Accent.copy(alpha = 0.16f) else Color(0xFFFF5A67).copy(alpha = 0.16f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        AdUnlock.formatRemaining(remainingMs),
                        color = if (remainingMs > 0) Accent else Color(0xFFFF5A67),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            if (backend.bannerText.isNotBlank()) {
                AyxCard(Modifier.fillMaxWidth(), tone = 2) {
                    Text(backend.bannerText, color = Color(0xFF141517), fontWeight = FontWeight.SemiBold)
                }
            }

            // Photo / before-after card
            AyxCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val orig = original
                    val enh = enhanced
                    if (orig == null) {
                        PressScale(onClick = { picker.launch("image/*") }) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0xFF0B0C0F))
                                    .border(1.dp, CardBorder, RoundedCornerShape(16.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Filled.PhotoLibrary, null, tint = Accent, modifier = Modifier.size(44.dp))
                                    Spacer(Modifier.height(10.dp))
                                    Text("Photo choose karo", color = OnBg, fontWeight = FontWeight.SemiBold)
                                    Text("Blur photo ko clear + HD banao", color = Muted, fontSize = 13.sp)
                                }
                            }
                        }
                    } else if (enh == null) {
                        Image(
                            orig.asImageBitmap(), null,
                            Modifier.fillMaxWidth().aspectRatio(orig.width.toFloat() / orig.height)
                                .clip(RoundedCornerShape(16.dp)),
                            contentScale = ContentScale.FillBounds,
                        )
                    } else {
                        BeforeAfter(orig, enh, compare) { compare = it }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Before", color = Muted, fontSize = 12.sp)
                            Text(
                                "${orig.width}x${orig.height} → ${enh.width}x${enh.height}",
                                color = Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            )
                            Text("After", color = Muted, fontSize = 12.sp)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PressScale(onClick = { picker.launch("image/*") }) {
                            Box(
                                Modifier.clip(RoundedCornerShape(16.dp)).background(Color(0xFF171A20))
                                    .border(1.dp, CardBorder, RoundedCornerShape(16.dp))
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.PhotoLibrary, null, tint = OnBg, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Photo", color = OnBg, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        Button(
                            onClick = { runEnhance() },
                            enabled = original != null && !processing && remainingMs > 0,
                            modifier = Modifier.weight(1f).height(46.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Accent, contentColor = Color(0xFF0B0E11),
                                disabledContainerColor = Color(0xFF1F2227), disabledContentColor = Muted,
                            ),
                        ) {
                            if (processing) {
                                CircularProgressIndicator(Modifier.size(18.dp), color = Color(0xFF0B0E11), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("AI Enhancing… $aiProgress%", fontWeight = FontWeight.Bold)
                            } else {
                                Icon(Icons.Filled.AutoAwesome, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Enhance", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = enhanced != null,
                        enter = fadeIn() + slideInVertically { it / 3 },
                        exit = fadeOut(),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    enhanced?.let {
                                        scope.launch {
                                            val ok = saveToGallery(context, it)
                                            Toast.makeText(
                                                context,
                                                if (ok) "Gallery me save ho gaya" else "Save fail hua",
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f).height(46.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF171A20), contentColor = OnBg,
                                ),
                            ) {
                                Icon(Icons.Filled.Download, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Save", fontWeight = FontWeight.SemiBold)
                            }
                            Button(
                                onClick = { enhanced?.let { shareBitmap(context, it) } },
                                modifier = Modifier.weight(1f).height(46.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF171A20), contentColor = OnBg,
                                ),
                            ) {
                                Icon(Icons.Filled.Share, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Share", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            // Controls: AyXlate bento cards, sab default backend se
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BentoToggle(
                    "AI Upscale 2x", "Real-ESRGAN model, size double",
                    tone = 0, checked = settings.upscale2x,
                    onChange = { settings = settings.copy(upscale2x = it) },
                    modifier = Modifier.weight(1f),
                )
                BentoToggle(
                    "Background blur", "Portrait bokeh, subject sharp",
                    tone = 1, checked = settings.backgroundBlur,
                    onChange = { settings = settings.copy(backgroundBlur = it) },
                    modifier = Modifier.weight(1f),
                )
            }
            if (settings.backgroundBlur) {
                AyxCard(Modifier.fillMaxWidth(), tone = 0) {
                    Column {
                        Text("Blur strength", color = OnBg, fontWeight = FontWeight.Bold)
                        SettingSlider("Blur", settings.blurStrength) {
                            settings = settings.copy(blurStrength = it)
                        }
                    }
                }
            }

            // HD model pack card (first-run download, backend se on/off)
            if (backend.modelPackEnabled) AyxCard(Modifier.fillMaxWidth(), tone = 0) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("HD Face Model Pack", color = OnBg, fontWeight = FontWeight.Bold)
                    Text(
                        if (modelDownloaded)
                            "Download ho gaya — face restore GFPGAN + CodeFormer se hoga."
                        else
                            "GFPGAN + CodeFormer, total ${ModelPack.totalMb} MB. Ek baar download, fir bina internet face HD restore. Wi-Fi par download karo.",
                        color = Muted, fontSize = 12.sp,
                    )
                    if (modelProgress != null) {
                        CircularProgressIndicator(
                            progress = { (modelProgress ?: 0) / 100f },
                            color = Accent, modifier = Modifier.size(28.dp),
                        )
                        Text("Downloading… ${modelProgress}%", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    } else if (!modelDownloaded) {
                        Button(
                            onClick = {
                                modelProgress = 0
                                scope.launch {
                                    val error = ModelPack.download(context) { modelProgress = it }
                                    modelProgress = null
                                    modelDownloaded = ModelPack.isDownloaded(context)
                                    Toast.makeText(
                                        context,
                                        error ?: "HD model pack ready hai",
                                        Toast.LENGTH_LONG,
                                    ).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Accent, contentColor = Color(0xFF0B0E11),
                            ),
                        ) {
                            Icon(Icons.Filled.Download, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Download ${ModelPack.totalMb} MB", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Button(
                            onClick = {
                                ModelPack.delete(context)
                                modelDownloaded = false
                            },
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF171A20), contentColor = OnBg,
                            ),
                        ) {
                            Text("Model pack delete karo", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            Text(
                "Real-ESRGAN AI model phone par hi chalta hai, photo kahin upload nahi hoti.",
                color = Muted, fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
            Spacer(Modifier.height(8.dp))
        }

        // Ads lock overlay
        AnimatedVisibility(
            visible = remainingMs <= 0L || backend.forceLock,
            enter = fadeIn() + scaleIn(initialScale = 0.96f),
            exit = fadeOut(),
        ) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.92f))
                    .padding(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                AyxCard(Modifier.fillMaxWidth()) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    ) {
                        Box(
                            Modifier.size(64.dp).clip(CircleShape)
                                .background(Accent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.Lock, null, tint = Accent, modifier = Modifier.size(30.dp))
                        }
                        Text(if (backend.forceLock) "App band hai" else "Free time khatam", color = OnBg, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(
                            "1 ad dekho, 2 ghante aur free enhance karo.",
                            color = Muted, fontSize = 14.sp,
                        )
                        Button(
                            onClick = {
                                if (adCountdown == null) {
                                    // TODO(ad-sdk): rewarded ad yaha khulega; verified
                                    // completion par hi grantAdReward call hoga
                                    // (backend S2S callback pattern, AdUnlock.BACKEND_BASE).
                                    scope.launch {
                                        for (s in 5 downTo 1) {
                                            adCountdown = s
                                            delay(1000)
                                        }
                                        adCountdown = null
                                        AdUnlock.grantAdReward(context)
                                        remainingMs = AdUnlock.remainingMs(context)
                                        Toast.makeText(
                                            context, "Watch Time Unlocked — +2 hours",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                            },
                            enabled = adCountdown == null,
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Accent, contentColor = Color(0xFF0B0E11),
                            ),
                        ) {
                            Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                adCountdown?.let { "Ad chal raha hai… $it" }
                                    ?: "Watch ad • +2 hours",
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSlider(label: String, value: Float, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = OnBg, fontSize = 14.sp, modifier = Modifier.width(96.dp))
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = 0f..1f,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(
                thumbColor = Accent,
                activeTrackColor = Accent,
                inactiveTrackColor = Color(0xFF1F2227),
            ),
        )
        Text("${(value * 100).toInt()}%", color = Muted, fontSize = 12.sp, modifier = Modifier.width(40.dp))
    }
}

@Composable
private fun BeforeAfter(
    before: Bitmap,
    after: Bitmap,
    fraction: Float,
    onFraction: (Float) -> Unit,
) {
    val aspect = before.width.toFloat() / before.height
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0B0C0F))
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    onFraction((change.position.x / size.width).coerceIn(0.02f, 0.98f))
                }
            }
    ) {
        val fullW = maxWidth
        Image(
            after.asImageBitmap(), null,
            Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds,
        )
        Box(
            Modifier
                .width(fullW * fraction)
                .fillMaxHeight()
                .clip(RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp))
        ) {
            Image(
                before.asImageBitmap(), null,
                Modifier.width(fullW).fillMaxHeight(),
                contentScale = ContentScale.FillBounds,
            )
        }
        // Divider + handle
        Box(
            Modifier
                .offset(x = fullW * fraction - 1.dp)
                .width(2.dp)
                .fillMaxHeight()
                .background(Color.White)
        )
        Box(
            Modifier
                .offset(x = fullW * fraction - 18.dp, y = maxHeight / 2 - 18.dp)
                .size(36.dp)
                .clip(CircleShape)
                .background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.SwapHoriz, null, tint = Color(0xFF0B0E11), modifier = Modifier.size(20.dp))
        }
    }
}

private suspend fun saveToGallery(context: Context, bitmap: Bitmap): Boolean =
    withContext(Dispatchers.IO) {
        try {
            val name = "AyXEnhance_${System.currentTimeMillis()}.jpg"
            if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/AyXEnhance")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = context.contentResolver.insert(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
                ) ?: return@withContext false
                context.contentResolver.openOutputStream(uri)?.use {
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it)
                }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                context.contentResolver.update(uri, values, null, null)
                true
            } else {
                @Suppress("DEPRECATION")
                val dir = File(
                    android.os.Environment.getExternalStoragePublicDirectory(
                        android.os.Environment.DIRECTORY_PICTURES
                    ), "AyXEnhance"
                )
                dir.mkdirs()
                FileOutputStream(File(dir, name)).use {
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it)
                }
                true
            }
        } catch (e: Exception) {
            false
        }
    }

private fun shareBitmap(context: Context, bitmap: Bitmap) {
    try {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "ayx_enhanced.jpg")
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        val uri = FileProvider.getUriForFile(
            context, "${context.packageName}.fileprovider", file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share enhanced photo"))
    } catch (e: Exception) {
        Toast.makeText(context, "Share fail hua", Toast.LENGTH_SHORT).show()
    }
}
