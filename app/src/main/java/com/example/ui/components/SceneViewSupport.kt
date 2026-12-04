package com.example.ui.components

import android.app.ActivityManager
import android.content.Context
import android.opengl.EGLContext
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.model.AppLanguage
import com.example.data.model.SceneEnvironmentTheme
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.LiquidGlassPalette
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.RoyalGoldLight
import com.example.ui.theme.TextSecondary
import com.google.android.filament.Engine
import com.google.android.filament.Filament
import com.google.android.filament.Skybox
import io.github.sceneview.SceneView
import io.github.sceneview.loaders.EnvironmentLoader
import io.github.sceneview.loaders.MaterialLoader
import io.github.sceneview.loaders.ModelLoader
import io.github.sceneview.math.Position
import io.github.sceneview.node.ModelNode
import io.github.sceneview.node.Node
import kotlinx.coroutines.delay
import kotlinx.coroutines.yield
import java.nio.ByteBuffer
import java.util.WeakHashMap

private const val TAG = "SceneViewSupport"

@Volatile
private var cachedFilamentSupport: Boolean? = null

@Volatile
private var lastFilamentDisposeUptimeMs: Long = 0L

@Volatile
private var sharedFilamentResourcesInstance: SharedFilamentResources? = null

private val nodeOwnerSceneMap = WeakHashMap<Node, SceneView>()

/**
 * Process-scoped shared Filament Engine & Loaders.
 *
 * Keeping the core `Engine` and `ModelLoader` alive across screen switches prevents
 * SceneView's `rememberEngine()` / `Scene` teardown race (`PANIC in filament::FEngine::shutdown`
 * when `Engine.destroy()` runs before `SurfaceView`'s `Choreographer` and `SwapChain` detach)
 * and makes switching between `Ramses` and `Gemini` instantaneous and 100% crash-free.
 */
class SharedFilamentResources(
    val eglContext: EGLContext,
    val engine: Engine,
    val modelLoader: ModelLoader,
    val materialLoader: MaterialLoader,
    val environmentLoader: EnvironmentLoader,
    val blackSkybox: Skybox
) {
    private val cachedNodes = LinkedHashMap<String, ModelNode>()
    private val environmentSkyboxes = LinkedHashMap<SceneEnvironmentTheme, Skybox>().apply {
        put(SceneEnvironmentTheme.MIDNIGHT_OBSIDIAN, blackSkybox)
    }

    @Synchronized
    fun getOrCreateSkybox(theme: SceneEnvironmentTheme): Skybox {
        environmentSkyboxes[theme]?.let { return it }
        return try {
            val c = theme.skyboxRgba
            Skybox.Builder()
                .color(c[0], c[1], c[2], c[3])
                .build(engine)
                .also { environmentSkyboxes[theme] = it }
        } catch (_: Throwable) {
            blackSkybox
        }
    }

    private fun configureModelNodeDefaults(node: ModelNode) {
        try {
            node.isShadowCaster = false
            node.isShadowReceiver = false
            node.setCulling(false)
            val rm = engine.renderableManager
            val entities = buildList {
                add(node.entity)
                node.renderableNodes.forEach { add(it.entity) }
            }.distinct()
            for (entity in entities) {
                if (entity != 0 && rm.hasComponent(entity)) {
                    val inst = rm.getInstance(entity)
                    if (inst != 0) {
                        rm.setCulling(inst, false)
                        rm.setCastShadows(inst, false)
                        rm.setReceiveShadows(inst, false)
                    }
                }
            }
        } catch (_: Throwable) {
        }
    }

    fun getOrLoadAssetNode(
        assetPath: String,
        initialScale: Float,
        slotKey: String = "default"
    ): ModelNode? {
        val cacheKey = "$slotKey:asset:$assetPath"
        cachedNodes[cacheKey]?.let { existing ->
            configureModelNodeDefaults(existing)
            if (existing.animationCount > 0 && existing.playingAnimations.isEmpty()) {
                playPreferredModelAnimation(
                    node = existing,
                    preferredNames = listOf("Idle_Normal", "Idle", "Idle_Relaxed")
                )
            }
            return existing
        }
        return try {
            val instance = modelLoader.createModelInstance(assetFileLocation = assetPath)
            val node = ModelNode(
                modelInstance = instance,
                autoAnimate = false
            )
            configureModelNodeDefaults(node)
            applyCalibratedModelTransform(
                node = node,
                targetUnitExtent = initialScale,
                rotationY = 0f
            )
            playPreferredModelAnimation(
                node = node,
                preferredNames = listOf("Idle_Normal", "Idle", "Idle_Relaxed")
            )
            cachedNodes[cacheKey] = node
            node
        } catch (t: Throwable) {
            Log.w(TAG, "Could not load 3D asset '$assetPath': ${t.message}")
            null
        }
    }

    fun getOrLoadCustomBufferNode(
        customPath: String,
        lastModified: Long,
        byteBuffer: ByteBuffer,
        initialScale: Float,
        slotKey: String = "default"
    ): ModelNode? {
        val cacheKey = "$slotKey:file:$customPath@$lastModified"
        cachedNodes[cacheKey]?.let { existing ->
            configureModelNodeDefaults(existing)
            if (existing.animationCount > 0 && existing.playingAnimations.isEmpty()) {
                playPreferredModelAnimation(
                    node = existing,
                    preferredNames = listOf("Idle_Normal", "Idle", "Idle_Relaxed")
                )
            }
            return existing
        }
        return try {
            val instance = modelLoader.createModelInstance(byteBuffer)
            val node = ModelNode(
                modelInstance = instance,
                autoAnimate = false
            )
            configureModelNodeDefaults(node)
            applyCalibratedModelTransform(
                node = node,
                targetUnitExtent = initialScale,
                rotationY = 0f
            )
            playPreferredModelAnimation(
                node = node,
                preferredNames = listOf("Idle_Normal", "Idle", "Idle_Relaxed")
            )
            cachedNodes[cacheKey] = node
            node
        } catch (t: Throwable) {
            Log.w(TAG, "Could not load custom .glb '$customPath': ${t.message}")
            null
        }
    }
}

@Synchronized
fun getOrCreateSharedFilamentResources(context: Context): SharedFilamentResources? {
    if (!isFilament3DSupported(context)) return null
    sharedFilamentResourcesInstance?.let { return it }

    return try {
        val appContext = context.applicationContext
        val eglContext = SceneView.createEglContext()
        val engine = SceneView.createEngine(eglContext)
        val modelLoader = SceneView.createModelLoader(engine, appContext)
        val materialLoader = SceneView.createMaterialLoader(engine, appContext)
        val environmentLoader = SceneView.createEnvironmentLoader(engine, appContext)
        val blackSkybox = Skybox.Builder()
            .color(0f, 0f, 0f, 1f)
            .build(engine)

        SharedFilamentResources(
            eglContext = eglContext,
            engine = engine,
            modelLoader = modelLoader,
            materialLoader = materialLoader,
            environmentLoader = environmentLoader,
            blackSkybox = blackSkybox
        ).also { created ->
            sharedFilamentResourcesInstance = created
        }
    } catch (t: Throwable) {
        Log.e(TAG, "Failed initializing shared Filament resources; falling back to 2D view: ${t.message}")
        cachedFilamentSupport = false
        null
    }
}

private class SafeSceneViewHost(context: Context) : FrameLayout(context) {
    var sceneView: SceneView? = null
}

/**
 * Lifecycle-safe Compose wrapper around `SceneView` backed by [SharedFilamentResources].
 *
 * Unlike `io.github.sceneview.Scene`, this composable explicitly implements `AndroidView.onRelease`
 * to detach child nodes, stop `Choreographer` frame callbacks, and release only the per-view
 * `SwapChain`/`Renderer`/`View`/`Scene` via `sceneView.destroy()`—never destroying the shared
 * `Engine` or double-freeing `ModelLoader` assets.
 */
@Composable
fun SafeFilamentScene(
    modifier: Modifier = Modifier,
    shared: SharedFilamentResources,
    childNodes: List<Node>,
    pureBlackBackground: Boolean = false,
    environmentTheme: SceneEnvironmentTheme = SceneEnvironmentTheme.MIDNIGHT_OBSIDIAN,
    useMediaOverlayZOrder: Boolean = false,
    onSceneFailed: (() -> Unit)? = null
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            SafeSceneViewHost(ctx).apply {
                try {
                    val sv = SceneView(
                        ctx,
                        null,
                        0,
                        0,
                        shared.engine,
                        shared.modelLoader,
                        shared.materialLoader,
                        shared.environmentLoader
                    ).apply {
                        runCatching { lifecycle = lifecycleOwner.lifecycle }
                        if (useMediaOverlayZOrder) {
                            runCatching {
                                setZOrderOnTop(false)
                                setZOrderMediaOverlay(true)
                                holder.setFormat(android.graphics.PixelFormat.TRANSLUCENT)
                            }
                        }
                        cameraManipulator = null
                        onTouchEvent = { _, _ -> false }
                        runCatching { skybox = shared.getOrCreateSkybox(environmentTheme) }
                        runCatching {
                            cameraNode.position = Position(0f, 0f, 1.35f)
                            cameraNode.near = 0.05f
                            cameraNode.far = 50f
                            cameraNode.focalLength = 28.0
                            cameraNode.lookAt(Position(0f, 0f, 0f))
                            cameraNode.updateProjection()
                        }
                        runCatching {
                            mainLightNode?.intensity = 115_000f
                            indirectLight?.intensity = 35_000f
                        }
                    }
                    sceneView = sv
                    addView(
                        sv,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    )
                } catch (t: Throwable) {
                    Log.e(TAG, "SceneView surface creation failed safely: ${t.message}")
                    cachedFilamentSupport = false
                    onSceneFailed?.invoke()
                }
            }
        },
        update = { host ->
            val sv = host.sceneView ?: return@AndroidView
            try {
                if (sv.lifecycle !== lifecycleOwner.lifecycle) {
                    runCatching { sv.lifecycle = lifecycleOwner.lifecycle }
                }
                runCatching { sv.skybox = shared.getOrCreateSkybox(environmentTheme) }
                for (node in childNodes) {
                    if (node is ModelNode && node.animationCount > 0 && node.playingAnimations.isEmpty()) {
                        playPreferredModelAnimation(
                            node = node,
                            preferredNames = listOf("Idle_Normal", "Idle", "Idle_Relaxed")
                        )
                    }
                }
                if (sv.childNodes != childNodes) {
                    // Detach any incoming node from a previous SceneView first so a node never belongs to two scenes
                    for (node in childNodes) {
                        val previousOwner = nodeOwnerSceneMap[node]
                        if (previousOwner != null && previousOwner !== sv) {
                            runCatching { previousOwner.removeChildNode(node) }
                        }
                        nodeOwnerSceneMap[node] = sv
                    }
                    sv.childNodes = childNodes
                }
            } catch (t: Throwable) {
                Log.w(TAG, "SafeFilamentScene update warning: ${t.message}")
            }
        },
        onRelease = { host ->
            val sv = host.sceneView
            host.sceneView = null
            if (sv != null) {
                runCatching {
                    val attached = sv.childNodes.toList()
                    sv.clearChildNodes()
                    for (node in attached) {
                        if (nodeOwnerSceneMap[node] === sv) {
                            nodeOwnerSceneMap.remove(node)
                        }
                    }
                }
                runCatching { host.removeAllViews() }
                runCatching { sv.destroy() }
                markFilamentEngineDisposed()
            }
        }
    )
}

fun markFilamentEngineDisposed() {
    lastFilamentDisposeUptimeMs = SystemClock.uptimeMillis()
}

suspend fun awaitSafeFilamentEngineMount(minCooldownMs: Long = 170L) {
    yield()
    val lastDispose = lastFilamentDisposeUptimeMs
    if (lastDispose > 0L) {
        val elapsed = SystemClock.uptimeMillis() - lastDispose
        if (elapsed in 0L until minCooldownMs) {
            delay(minCooldownMs - elapsed)
        }
    }
}

/**
 * Safely applies morph target weights only on Filament renderable entities that actually
 * declare morph targets (`getMorphTargetCount > 0`). Calling `setMorphWeights` on static
 * `.glb` meshes with 0 morph targets triggers an uncatchable native C++ `SIGABRT` panic.
 */
fun safeApplyMorphWeights(engine: Engine, node: ModelNode, weights: FloatArray) {
    if (weights.isEmpty()) return
    try {
        val rm = engine.renderableManager
        val entities = buildList {
            add(node.entity)
            node.renderableNodes.forEach { add(it.entity) }
        }.distinct()
        for (entity in entities) {
            if (entity == 0 || !rm.hasComponent(entity)) continue
            val inst = rm.getInstance(entity)
            if (inst == 0) continue
            val count = rm.getMorphTargetCount(inst)
            if (count > 0) {
                val safeWeights = if (weights.size <= count) weights else weights.copyOf(count)
                rm.setMorphWeights(inst, safeWeights, 0)
            }
        }
    } catch (_: Throwable) {
    }
}

/**
 * Drives facial morph targets for both the 27-target Ramses GLB (`jawOpen`, `viseme_aa`,
 * `viseme_O`, `viseme_E`, `viseme_PP`, `mouthSmile`, ...) and legacy 2-target custom avatars.
 */
fun safeApplyRamsesFacialLipSync(
    engine: Engine,
    node: ModelNode,
    mouthAperture: Float,
    isSpeaking: Boolean,
    isThinking: Boolean,
    legacyHandWeight: Float = 0f
) {
    // Only drive jaw/viseme channels during active speech (or reset legacy 2-target avatars),
    // so glTF animation weight tracks ([0,1,4,5,6,8,9,11,13,16..19]) are never clobbered while idle.
    try {
        val rm = engine.renderableManager
        val entities = buildList {
            add(node.entity)
            node.renderableNodes.forEach { add(it.entity) }
        }.distinct()
        val jaw = mouthAperture.coerceIn(0f, 1f)
        val visemeAa = if (isSpeaking) (jaw * 0.48f).coerceIn(0f, 1f) else 0f
        val visemeO = if (isSpeaking) (jaw * 0.24f).coerceIn(0f, 1f) else 0f

        for (entity in entities) {
            if (entity == 0 || !rm.hasComponent(entity)) continue
            val inst = rm.getInstance(entity)
            if (inst == 0) continue
            val count = rm.getMorphTargetCount(inst)
            if (count <= 0) continue
            if (count >= 6) {
                if (!isSpeaking) continue
                val speechWeights = floatArrayOf(jaw, visemeAa, visemeO)
                rm.setMorphWeights(inst, speechWeights, 0)
            } else {
                val base = floatArrayOf(jaw, legacyHandWeight.coerceIn(0f, 1f))
                val safe = if (base.size <= count) base else base.copyOf(count)
                rm.setMorphWeights(inst, safe, 0)
            }
        }
    } catch (_: Throwable) {
    }
}

/**
 * Safely switches the active glTF skeletal animation clip on [node] without stacking or
 * restarting an already-playing clip on Compose recompositions.
 */
fun playPreferredModelAnimation(
    node: ModelNode,
    preferredNames: List<String>,
    loop: Boolean = true,
    speed: Float = 1f
) {
    try {
        val count = node.animationCount
        if (count <= 0) return

        val animator = node.animator
        val names: List<String?> = (0 until count).map { idx ->
            runCatching { animator?.getAnimationName(idx) }.getOrNull()
        }

        var targetIndex = -1
        for (candidate in preferredNames) {
            val found = names.indexOfFirst { it != null && it.equals(candidate, ignoreCase = true) }
            if (found >= 0) {
                targetIndex = found
                break
            }
        }
        if (targetIndex < 0) {
            targetIndex = names.indexOfFirst { it != null && it.equals("Idle_Normal", ignoreCase = true) }
                .takeIf { it >= 0 }
                ?: names.indexOfFirst { it != null && it.equals("Idle", ignoreCase = true) }
                .takeIf { it >= 0 }
                ?: 0
        }

        val currentIndices = node.playingAnimations.keys.toList()
        if (currentIndices.size == 1 && currentIndices[0] == targetIndex) {
            return
        }
        for (idx in currentIndices) {
            if (idx != targetIndex) {
                runCatching { node.stopAnimation(idx) }
            }
        }
        runCatching { node.playAnimation(targetIndex, speed, loop) }
    } catch (_: Throwable) {
    }
}

/**
 * Normalizes a [ModelNode] to [targetUnitExtent] based on its unscaled glTF bounding box
 * and centers its bounding-box origin at `(offsetX, offsetY, offsetZ)` regardless of [rotationY].
 * Prevents taller models (such as the 1.86m animated Ramses GLB) from overflowing above the camera.
 */
fun applyCalibratedModelTransform(
    node: ModelNode,
    targetUnitExtent: Float,
    rotationY: Float,
    offsetX: Float = 0f,
    offsetY: Float = 0f,
    offsetZ: Float = 0f
) {
    try {
        val box = node.boundingBox
        val half = box.halfExtent
        val center = box.center
        val maxExtent = maxOf(half[0], half[1], half[2]) * 2f
        val unitScale = if (maxExtent > 0.001f) {
            (targetUnitExtent / maxExtent)
        } else {
            targetUnitExtent
        }

        val rad = Math.toRadians(rotationY.toDouble())
        val cosY = kotlin.math.cos(rad).toFloat()
        val sinY = kotlin.math.sin(rad).toFloat()
        val cx = center[0] * unitScale
        val cy = center[1] * unitScale
        val cz = center[2] * unitScale
        val rotCx = cx * cosY + cz * sinY
        val rotCz = -cx * sinY + cz * cosY

        val targetPosX = offsetX - rotCx
        val targetPosY = offsetY - cy
        val targetPosZ = offsetZ - rotCz

        if (kotlin.math.abs(node.scale.x - unitScale) > 1e-4f ||
            kotlin.math.abs(node.scale.y - unitScale) > 1e-4f ||
            kotlin.math.abs(node.scale.z - unitScale) > 1e-4f
        ) {
            node.scale = io.github.sceneview.math.Scale(unitScale, unitScale, unitScale)
        }
        if (kotlin.math.abs(node.rotation.y - rotationY) > 1e-3f ||
            kotlin.math.abs(node.rotation.x) > 1e-3f ||
            kotlin.math.abs(node.rotation.z) > 1e-3f
        ) {
            node.rotation = io.github.sceneview.math.Rotation(x = 0f, y = rotationY, z = 0f)
        }
        if (kotlin.math.abs(node.position.x - targetPosX) > 1e-4f ||
            kotlin.math.abs(node.position.y - targetPosY) > 1e-4f ||
            kotlin.math.abs(node.position.z - targetPosZ) > 1e-4f
        ) {
            node.position = Position(
                x = targetPosX,
                y = targetPosY,
                z = targetPosZ
            )
        }
    } catch (_: Throwable) {
    }
}

fun isRobolectricRuntime(): Boolean {
    return Build.FINGERPRINT.equals("robolectric", ignoreCase = true) ||
        runCatching {
            Class.forName("org.robolectric.Robolectric")
            true
        }.getOrDefault(false)
}

/**
 * Safely verifies whether native Filament + OpenGL ES 3.0+ 3D rendering is supported
 * on the current runtime before initializing Filament.
 */
fun isFilament3DSupported(context: Context): Boolean {
    cachedFilamentSupport?.let { return it }

    val supported = try {
        if (isRobolectricRuntime()) {
            false
        } else {
            val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val glEsVersion = activityManager?.deviceConfigurationInfo?.reqGlEsVersion ?: 0
            if (glEsVersion < 0x00030000) {
                Log.w(TAG, "Device OpenGL ES version (0x${glEsVersion.toString(16)}) < 3.0; using 2D royal fallback.")
                false
            } else {
                Filament.init()
                true
            }
        }
    } catch (t: Throwable) {
        Log.w(TAG, "Native Filament 3D engine unavailable (${t.javaClass.simpleName}: ${t.message}); using 2D royal fallback.")
        false
    }

    cachedFilamentSupport = supported
    return supported
}

@Composable
fun Pharaonic3DFallbackEmblem(
    modifier: Modifier = Modifier,
    appLanguage: AppLanguage = AppLanguage.ARABIC,
    titleOverride: String? = null,
    pureBlackBackground: Boolean = false,
    environmentTheme: SceneEnvironmentTheme = SceneEnvironmentTheme.MIDNIGHT_OBSIDIAN
) {
    val useObsidianBlack = pureBlackBackground && environmentTheme == SceneEnvironmentTheme.MIDNIGHT_OBSIDIAN
    val bgModifier = if (useObsidianBlack) {
        Modifier.background(Color.Black)
    } else {
        Modifier.background(
            Brush.radialGradient(
                colors = listOf(
                    environmentTheme.primaryGlow.copy(alpha = 0.30f),
                    environmentTheme.secondaryGlow.copy(alpha = 0.14f),
                    if (pureBlackBackground) Color(0xFF040710) else Color.Transparent
                )
            )
        )
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .then(bgModifier)
            .testTag("pharaonic_3d_fallback"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(116.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                environmentTheme.primaryGlow.copy(alpha = 0.42f),
                                environmentTheme.secondaryGlow.copy(alpha = 0.18f),
                                Color.Transparent
                            )
                        )
                    )
                    .border(2.dp, environmentTheme.secondaryGlow.copy(alpha = 0.78f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ramses_user_photo),
                    contentDescription = if (appLanguage == AppLanguage.ARABIC) "الملك رمسيس الثاني" else "King Rameses II",
                    modifier = Modifier
                        .size(104.dp)
                        .clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = titleOverride ?: if (appLanguage == AppLanguage.ARABIC) "الملك رمسيس الثاني" else "King Rameses II",
                fontFamily = AmiriFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = if (useObsidianBlack || pureBlackBackground) RoyalGoldLight else LiquidGlassPalette.accentGold(),
                textAlign = TextAlign.Center
            )

            Text(
                text = if (appLanguage == AppLanguage.ARABIC) {
                    "العرض الملكي 3D"
                } else {
                    "Royal 3D View"
                },
                fontFamily = AmiriFontFamily,
                fontSize = 11.sp,
                color = if (pureBlackBackground) TextSecondary else LiquidGlassPalette.secondaryText(),
                textAlign = TextAlign.Center
            )
        }
    }
}
