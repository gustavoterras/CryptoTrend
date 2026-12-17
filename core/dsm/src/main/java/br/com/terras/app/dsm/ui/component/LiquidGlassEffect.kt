package br.com.terras.app.dsm.ui.component

import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Shared live backdrop state used to render real-time frosted blur and optical
 * Liquid Glass refraction behind floating surfaces without extra dependencies.
 */
@Stable
class LiquidGlassBackdropState internal constructor() {
    internal val sourceRenderNode: RenderNode? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            RenderNode("LiquidGlassBackdropSource")
        } else {
            null
        }

    internal var sourceWindowOffset by mutableStateOf(Offset.Zero)
    internal var hasRecordedBackdrop by mutableStateOf(false)
    internal var backdropTick by mutableLongStateOf(0L)
    internal var isRecordingSource: Boolean = false

    private val mainHandler = Handler(Looper.getMainLooper())
    private var syncScheduled = false

    /**
     * Signals floating Liquid Glass overlays to re-composite the latest backdrop pixels
     * during scroll or route transitions without causing Compose recomposition.
     */
    fun notifyBackdropChanged() {
        backdropTick += 1L
    }

    internal fun scheduleBackdropSync() {
        if (syncScheduled) return
        syncScheduled = true
        mainHandler.post {
            syncScheduled = false
            backdropTick += 1L
        }
    }
}

@Composable
fun rememberLiquidGlassBackdropState(): LiquidGlassBackdropState = remember {
    LiquidGlassBackdropState()
}

val LocalLiquidGlassBackdrop = compositionLocalOf<LiquidGlassBackdropState?> { null }

/**
 * Captures the drawing output of this container into a hardware [RenderNode] in a single
 * draw pass so sibling floating overlays can blur and refract live scrolling content behind them.
 */
fun Modifier.liquidGlassBackdropSource(
    state: LiquidGlassBackdropState,
    enabled: Boolean = true
): Modifier =
    this
        .onGloballyPositioned { coordinates ->
            state.sourceWindowOffset = coordinates.positionInWindow()
        }
        .drawWithContent {
            val node = state.sourceRenderNode
            val nativeCanvas = drawContext.canvas.nativeCanvas
            val width = size.width.roundToInt()
            val height = size.height.roundToInt()

            if (enabled &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                node != null &&
                nativeCanvas.isHardwareAccelerated &&
                width > 0 &&
                height > 0
            ) {
                node.setPosition(0, 0, width, height)
                val originalCanvas = drawContext.canvas
                val recordingCanvas = node.beginRecording()
                state.isRecordingSource = true
                try {
                    drawContext.canvas = Canvas(recordingCanvas)
                    drawContent()
                } finally {
                    state.isRecordingSource = false
                    drawContext.canvas = originalCanvas
                    node.endRecording()
                }
                nativeCanvas.drawRenderNode(node)
                if (!state.hasRecordedBackdrop) {
                    state.hasRecordedBackdrop = true
                }
                state.scheduleBackdropSync()
            } else {
                drawContent()
            }
        }

/**
 * Notifies a [LiquidGlassBackdropState] whenever nested scroll events occur in the
 * backdrop subtree so floating Liquid Glass buttons update their refracted backdrop smoothly.
 */
fun Modifier.liquidGlassScrollSync(
    state: LiquidGlassBackdropState,
    enabled: Boolean = true
): Modifier = composed {
    val currentEnabled by rememberUpdatedState(enabled)
    val connection = remember(state) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (currentEnabled && (abs(consumed.y) > 0.5f || abs(consumed.x) > 0.5f)) {
                    state.notifyBackdropChanged()
                }
                return Offset.Zero
            }
        }
    }
    this.nestedScroll(connection)
}

/**
 * Renders the signature translucent emerald-kissed crystal glass droplet used inside
 * the floating navigation selector and Liquid Glass floating action buttons.
 */
@Composable
fun LiquidGlassDroplet(
    isDark: Boolean,
    accentColor: Color,
    secondaryContainer: Color,
    isEmphasized: Boolean = false,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val radius = size.height / 2f
        val cornerRadius = CornerRadius(radius, radius)

        // 1. Ambient emerald caustic glow inside the droplet
        drawRoundRect(
            brush = Brush.radialGradient(
                colors = if (isDark) {
                    listOf(
                        accentColor.copy(alpha = if (isEmphasized) 0.36f else 0.26f),
                        secondaryContainer.copy(alpha = 0.36f),
                        Color.White.copy(alpha = 0.05f)
                    )
                } else {
                    listOf(
                        Color.White.copy(alpha = if (isEmphasized) 0.94f else 0.88f),
                        secondaryContainer.copy(alpha = 0.62f),
                        accentColor.copy(alpha = 0.14f)
                    )
                },
                center = Offset(size.width * 0.5f, size.height * 0.38f),
                radius = size.maxDimension * 0.72f
            ),
            cornerRadius = cornerRadius
        )

        // 2. Top curved liquid specular highlight crescent
        val highlightInsetX = size.width * 0.14f
        val highlightInsetY = size.height * 0.08f
        drawRoundRect(
            brush = Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = if (isDark) 0.34f else 0.90f),
                0.48f to Color.White.copy(alpha = if (isDark) 0.06f else 0.24f),
                1.0f to Color.Transparent
            ),
            topLeft = Offset(highlightInsetX, highlightInsetY),
            size = Size(
                width = (size.width - highlightInsetX * 2f).coerceAtLeast(0f),
                height = size.height * 0.44f
            ),
            cornerRadius = CornerRadius(radius * 0.85f, radius * 0.85f)
        )

        // 3. Liquid droplet glass bevel border (bright white top arc -> emerald bottom glint)
        val strokePx = 1.dp.toPx()
        val halfStroke = strokePx / 2f
        drawRoundRect(
            brush = Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = if (isDark) 0.46f else 0.95f),
                0.55f to accentColor.copy(alpha = if (isDark) 0.20f else 0.18f),
                1.0f to accentColor.copy(alpha = if (isDark) 0.48f else 0.34f)
            ),
            topLeft = Offset(halfStroke, halfStroke),
            size = Size(
                width = (size.width - strokePx).coerceAtLeast(0f),
                height = (size.height - strokePx).coerceAtLeast(0f)
            ),
            cornerRadius = CornerRadius(
                (radius - halfStroke).coerceAtLeast(0f),
                (radius - halfStroke).coerceAtLeast(0f)
            ),
            style = Stroke(width = strokePx)
        )
    }
}

/**
 * Applies a multi-layered Liquid Glass material to a floating capsule or circular orb:
 * - API 33+: Live GPU backdrop blur chained with an AGSL lens-refraction, chromatic
 *   edge dispersion, and directional caustic specular shader.
 * - API 31–32: Live GPU backdrop blur with specular glass tint & rim.
 * - API 26–30 / Preview fallback: Translucent frosted glass tint with specular bevels.
 */
fun Modifier.liquidGlassSurface(
    backdropState: LiquidGlassBackdropState?,
    shape: Shape,
    isDark: Boolean,
    baseTint: Color,
    accentTint: Color,
    blurRadius: Dp = 18.dp,
    lensCenterXProvider: () -> Float = { -1f },
    lensRadiusProvider: () -> Float = { 0f },
    lensZoomProvider: () -> Float = { 1f }
): Modifier = composed {
    val backdropFallbackColor = MaterialTheme.colorScheme.background
    var targetWindowOffset by remember { mutableStateOf(Offset.Zero) }
    val effectRenderNode = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            RenderNode("LiquidGlassSurfaceEffect")
        } else {
            null
        }
    }
    val runtimeShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(LIQUID_GLASS_AGSL_SHADER) }.getOrNull()
        } else {
            null
        }
    }

    this
        .onGloballyPositioned { coordinates ->
            targetWindowOffset = coordinates.positionInWindow()
        }
        .clip(shape)
        .drawWithCache {
            val blurPx = blurRadius.toPx().coerceAtLeast(1f)
            val padPx = ceil(blurPx).toInt().coerceIn(8, 64)
            val cornerRadiusPx = size.height / 2f
            val borderWidthPx = 1.25.dp.toPx()
            val innerHairlinePx = 0.75.dp.toPx()

            val specularSheenBrush = if (isDark) {
                Brush.verticalGradient(
                    0.0f to Color.White.copy(alpha = 0.24f),
                    0.26f to Color.White.copy(alpha = 0.06f),
                    0.72f to Color.Transparent,
                    1.0f to accentTint.copy(alpha = 0.14f)
                )
            } else {
                Brush.verticalGradient(
                    0.0f to Color.White.copy(alpha = 0.74f),
                    0.30f to Color.White.copy(alpha = 0.22f),
                    0.75f to Color.White.copy(alpha = 0.08f),
                    1.0f to accentTint.copy(alpha = 0.12f)
                )
            }

            val rimBorderBrush = if (isDark) {
                Brush.linearGradient(
                    colorStops = arrayOf(
                        0.0f to Color.White.copy(alpha = 0.46f),
                        0.34f to Color.White.copy(alpha = 0.14f),
                        0.68f to accentTint.copy(alpha = 0.18f),
                        1.0f to Color.White.copy(alpha = 0.30f)
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height)
                )
            } else {
                Brush.linearGradient(
                    colorStops = arrayOf(
                        0.0f to Color.White.copy(alpha = 0.96f),
                        0.36f to Color.Black.copy(alpha = 0.12f),
                        0.72f to accentTint.copy(alpha = 0.24f),
                        1.0f to Color.Black.copy(alpha = 0.10f)
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height)
                )
            }

            val innerShadowBorderColor = if (isDark) {
                Color.Black.copy(alpha = 0.26f)
            } else {
                Color.Black.copy(alpha = 0.09f)
            }

            onDrawWithContent {
                // Subscribe draw phase to backdrop scroll/route ticks without recomposing
                backdropState?.backdropTick

                val nativeCanvas = drawContext.canvas.nativeCanvas
                val sourceNode = backdropState?.sourceRenderNode
                val canRenderLiveBackdrop =
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        backdropState != null &&
                        !backdropState.isRecordingSource &&
                        backdropState.hasRecordedBackdrop &&
                        sourceNode != null &&
                        sourceNode.hasDisplayList() &&
                        effectRenderNode != null &&
                        nativeCanvas.isHardwareAccelerated &&
                        size.width > 1f &&
                        size.height > 1f

                if (canRenderLiveBackdrop) {
                    drawLiveRefractedBackdrop(
                        nativeCanvas = nativeCanvas,
                        sourceNode = sourceNode!!,
                        effectNode = effectRenderNode!!,
                        runtimeShader = runtimeShader,
                        sourceWindowOffset = backdropState!!.sourceWindowOffset,
                        targetWindowOffset = targetWindowOffset,
                        pillSize = size,
                        blurPx = blurPx,
                        padPx = padPx,
                        isDark = isDark,
                        backdropFallbackColor = backdropFallbackColor,
                        lensCenterX = lensCenterXProvider(),
                        lensRadius = lensRadiusProvider(),
                        lensZoom = lensZoomProvider()
                    )
                }

                // Adaptive translucent glass body tint
                val glassTintAlpha = when {
                    canRenderLiveBackdrop && isDark -> 0.42f
                    canRenderLiveBackdrop && !isDark -> 0.46f
                    isDark -> 0.80f
                    else -> 0.85f
                }
                drawRect(color = baseTint.copy(alpha = glassTintAlpha))

                // Top specular glass sheen + subtle bottom caustic bounce
                drawRect(brush = specularSheenBrush)

                // Draw inner floating control content
                drawContent()

                // Ultra-fine inner bevel for physical glass depth
                val innerInset = borderWidthPx + innerHairlinePx * 0.5f
                if (size.width > innerInset * 2f && size.height > innerInset * 2f) {
                    drawRoundRect(
                        color = innerShadowBorderColor,
                        topLeft = Offset(innerInset, innerInset),
                        size = Size(
                            width = size.width - innerInset * 2f,
                            height = size.height - innerInset * 2f
                        ),
                        cornerRadius = CornerRadius(
                            (cornerRadiusPx - innerInset).coerceAtLeast(0f),
                            (cornerRadiusPx - innerInset).coerceAtLeast(0f)
                        ),
                        style = Stroke(width = innerHairlinePx)
                    )
                }

                // Crisp outer specular glass rim highlight
                val halfStroke = borderWidthPx / 2f
                drawRoundRect(
                    brush = rimBorderBrush,
                    topLeft = Offset(halfStroke, halfStroke),
                    size = Size(
                        width = (size.width - borderWidthPx).coerceAtLeast(0f),
                        height = (size.height - borderWidthPx).coerceAtLeast(0f)
                    ),
                    cornerRadius = CornerRadius(
                        (cornerRadiusPx - halfStroke).coerceAtLeast(0f),
                        (cornerRadiusPx - halfStroke).coerceAtLeast(0f)
                    ),
                    style = Stroke(width = borderWidthPx)
                )
            }
        }
}

@RequiresApi(Build.VERSION_CODES.S)
private fun drawLiveRefractedBackdrop(
    nativeCanvas: android.graphics.Canvas,
    sourceNode: RenderNode,
    effectNode: RenderNode,
    runtimeShader: RuntimeShader?,
    sourceWindowOffset: Offset,
    targetWindowOffset: Offset,
    pillSize: Size,
    blurPx: Float,
    padPx: Int,
    isDark: Boolean,
    backdropFallbackColor: Color,
    lensCenterX: Float,
    lensRadius: Float,
    lensZoom: Float
) {
    val pillW = pillSize.width.roundToInt().coerceAtLeast(1)
    val pillH = pillSize.height.roundToInt().coerceAtLeast(1)
    val effectW = pillW + padPx * 2
    val effectH = pillH + padPx * 2

    val dx = targetWindowOffset.x - sourceWindowOffset.x
    val dy = targetWindowOffset.y - sourceWindowOffset.y

    effectNode.setPosition(0, 0, effectW, effectH)
    val recordingCanvas = effectNode.beginRecording()
    try {
        recordingCanvas.drawColor(backdropFallbackColor.toArgb())
        recordingCanvas.translate(-(dx - padPx), -(dy - padPx))
        recordingCanvas.drawRenderNode(sourceNode)
    } finally {
        effectNode.endRecording()
    }

    val blurEffect = RenderEffect.createBlurEffect(
        blurPx,
        blurPx,
        Shader.TileMode.CLAMP
    )

    val renderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && runtimeShader != null) {
        runCatching {
            runtimeShader.setFloatUniform("pillOrigin", padPx.toFloat(), padPx.toFloat())
            runtimeShader.setFloatUniform("pillSize", pillSize.width, pillSize.height)
            runtimeShader.setFloatUniform("cornerRadius", pillSize.height * 0.5f)
            runtimeShader.setFloatUniform(
                "lensCenter",
                if (lensCenterX >= 0f) padPx + lensCenterX else -1000f,
                padPx + pillSize.height * 0.5f
            )
            runtimeShader.setFloatUniform("lensRadius", lensRadius)
            runtimeShader.setFloatUniform("lensZoom", lensZoom)
            runtimeShader.setFloatUniform("isDark", if (isDark) 1f else 0f)
            RenderEffect.createChainEffect(
                RenderEffect.createRuntimeShaderEffect(runtimeShader, "content"),
                blurEffect
            )
        }.getOrElse { blurEffect }
    } else {
        blurEffect
    }

    effectNode.setRenderEffect(renderEffect)

    val saveCount = nativeCanvas.save()
    try {
        nativeCanvas.translate(-padPx.toFloat(), -padPx.toFloat())
        nativeCanvas.drawRenderNode(effectNode)
    } finally {
        nativeCanvas.restoreToCount(saveCount)
    }
}

private const val LIQUID_GLASS_AGSL_SHADER = """
uniform shader content;
uniform float2 pillOrigin;
uniform float2 pillSize;
uniform float cornerRadius;
uniform float2 lensCenter;
uniform float lensRadius;
uniform float lensZoom;
uniform float isDark;

float sdRoundedBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

half4 main(float2 fragCoord) {
    float2 halfSize = pillSize * 0.5;
    float2 center = pillOrigin + halfSize;
    float2 p = fragCoord - center;
    float r = min(cornerRadius, min(halfSize.x, halfSize.y));

    float dist = sdRoundedBox(p, halfSize, r);
    float edgeBand = max(min(halfSize.x, halfSize.y) * 0.56, 1.0);
    float edgeT = clamp(1.0 + dist / edgeBand, 0.0, 1.0);
    float lensCurve = edgeT * edgeT * (3.0 - 2.0 * edgeT);

    float2 innerHalf = max(halfSize - float2(r), float2(0.0));
    float2 clamped = clamp(p, -innerHalf, innerHalf);
    float2 delta = p - clamped;
    float deltaLen = max(length(delta), 0.001);
    float2 normal = delta / deltaLen;

    // Convex glass edge refraction pulls backdrop slightly inward along the curved bezel
    float2 samplePos = fragCoord - normal * (lensCurve * 11.5);

    // Local liquid droplet magnification under the active sliding selector
    if (lensRadius > 1.0) {
        float2 dLens = fragCoord - lensCenter;
        float lensDist = length(dLens);
        if (lensDist < lensRadius) {
            float u = lensDist / lensRadius;
            float dome = (1.0 - u * u) * clamp(lensZoom, 0.85, 1.45);
            samplePos -= dLens * (0.14 * dome);
        }
    }

    // Subtle chromatic dispersion near the curved perimeter
    float chromaPx = lensCurve * lensCurve * 2.1;
    half4 colR = content.eval(samplePos - normal * chromaPx);
    half4 colG = content.eval(samplePos);
    half4 colB = content.eval(samplePos + normal * chromaPx);
    float3 refracted = float3(colR.r, colG.g, colB.b);

    // Directional caustic specular light along top-left glass bezel + bottom bounce
    float2 lightDir = normalize(float2(-0.52, -0.85));
    float rimMask = smoothstep(0.62, 1.0, edgeT);
    float topSpec = pow(max(dot(normal, lightDir), 0.0), 2.1) * rimMask;
    float bottomBounce = pow(max(dot(normal, -lightDir), 0.0), 3.0) * rimMask * 0.42;
    float specular = (topSpec + bottomBounce) * (isDark > 0.5 ? 0.28 : 0.42);

    // Gentle vibrancy boost so colors refracting through glass feel alive
    float luma = dot(refracted, float3(0.299, 0.587, 0.114));
    float3 vibrant = mix(float3(luma), refracted, 1.22);
    float3 finalRgb = clamp(vibrant + float3(specular), float3(0.0), float3(1.0));

    return half4(finalRgb, 1.0);
}
"""
