// Adapted from LiquidDroid Portable (Apache-2.0). Glowpath uses a separate dock renderer.
package dev.liquiddroid.portable

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.IntSize
import kotlin.math.ceil

/** A single source shared by glass surfaces in the same Compose window. */
@Stable
public class RuneBackdrop internal constructor(internal val layer: GraphicsLayer?) {
    internal var owner: Modifier.Node? = null
    internal var origin: Offset? by mutableStateOf(null)
    internal var recording = false
}

@Composable
public fun rememberRuneBackdrop(): RuneBackdrop {
    val layer = if (Build.VERSION.SDK_INT >= 31) rememberGraphicsLayer() else null
    return remember(layer) { RuneBackdrop(layer) }
}

/** Record only the content behind the glass. Place foreground controls in a separate sibling. */
public fun Modifier.runeSource(backdrop: RuneBackdrop): Modifier =
    if (backdrop.layer == null) this else then(SourceElement(backdrop))

private data class SourceElement(val backdrop: RuneBackdrop) : ModifierNodeElement<SourceNode>() {
    override fun create() = SourceNode(backdrop)
    override fun update(node: SourceNode) = node.replace(backdrop)
    override fun InspectorInfo.inspectableProperties() {
        name = "runeSource"
        properties["backdrop"] = backdrop
    }
}

private class SourceNode(private var backdrop: RuneBackdrop) :
    Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {
    private var position: Offset? = null
    private var ready = false

    fun replace(next: RuneBackdrop) {
        clear()
        backdrop = next
    }

    private fun clear() {
        if (backdrop.owner === this) {
            backdrop.origin = null
            backdrop.owner = null
        }
        ready = false
    }

    private fun release() {
        clear()
        position = null
    }

    override fun onReset() = release()
    override fun onDetach() = release()

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        position = coordinates.positionInWindow()
        if (ready && backdrop.owner === this) backdrop.origin = position
    }

    override fun ContentDrawScope.draw() {
        val source = backdrop.layer
        // An auxiliary View.draw(Canvas(bitmap)) must not detach the live hardware
        // source. The next frame may reuse its display list without drawing this node.
        if (!drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
            drawContent()
            return
        }
        if (source == null || size.isEmpty()) {
            clear()
            drawContent()
            return
        }
        check(backdrop.owner == null || backdrop.owner === this@SourceNode) { "A RuneBackdrop needs a single runeSource" }
        backdrop.owner = this@SourceNode
        backdrop.recording = true
        try {
            source.record { this@draw.drawContent() }
        } finally {
            backdrop.recording = false
        }
        drawLayer(source)
        // Later frames reuse the recorded layer reference, even when only a list child changes.
        if (!ready) {
            ready = true
            backdrop.origin = position
        }
    }
}

// Keep a fine grid for clear glass. For frosted surfaces the blur suppresses fine detail
// before compositing. Only the intermediate image and its shader use this smaller grid.
internal class GlassSample(width: Float, height: Float, radius: Float) {
    val step = when {
        radius >= 24f -> 3f
        radius >= 8f -> 2f
        else -> 1f
    }
    val blur = radius / step
    val pad = ceil(blur * 1.5f).toInt()
    val size = IntSize(ceil(width / step).toInt() + 2 * pad, ceil(height / step).toInt() + 2 * pad)
    private var lastOffset = Offset.Unspecified

    fun sourcePosition(offset: Offset) = Offset(offset.x / step + pad, offset.y / step + pad)

    // A nested display list holds a live reference to its source. Re-record only when
    // the alignment changes. A size or effect change creates a new sample via drawWithCache.
    inline fun recordAt(offset: Offset, record: () -> Unit) {
        if (lastOffset != offset) {
            record()
            lastOffset = offset
        }
    }

    fun invalidate() { lastOffset = Offset.Unspecified }
}
