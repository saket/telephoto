package me.saket.telephoto.zoomable

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.SemanticsModifierNode
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.TraversableNode.Companion.TraverseDescendantsAction
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateSemantics
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.node.traverseAncestors
import androidx.compose.ui.node.traverseDescendants
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.toSize
import kotlinx.coroutines.launch
import me.saket.telephoto.ExperimentalTelephotoApi
import me.saket.telephoto.zoomable.RealZoomableState.OverzoomBoundaryState
import me.saket.telephoto.zoomable.internal.HardwareShortcutsElement
import me.saket.telephoto.zoomable.internal.MutatePriorities
import me.saket.telephoto.zoomable.internal.PressInteractionElement
import me.saket.telephoto.zoomable.internal.TappableAndQuickZoomableElement
import me.saket.telephoto.zoomable.internal.TransformableElement
import me.saket.telephoto.zoomable.internal.isSpecifiedAndNonEmpty
import me.saket.telephoto.zoomable.internal.stopTransformation
import me.saket.telephoto.zoomable.spatial.CoordinateSpace
import me.saket.telephoto.zoomable.spatial.SpatialOffset

/**
 * A `Modifier` for handling pan & zoom gestures, designed to be shared across all your media
 * composables so that your users can use the same familiar gestures throughout your app. It offers,
 *
 * - Pinch to zoom and flings
 * - Double click to zoom
 * - Single finger zoom (double click and hold)
 * - Haptic feedback for over/under zoom
 * - Compatibility with nested scrolling
 * - Click listeners
 * - Keyboard and mouse shortcuts
 * - State preservation across config changes (including screen rotations)
 *
 * Because `Modifier.zoomable()` consumes all gestures including double-taps, [Modifier.clickable] and
 * [Modifier.combinedClickable] will not work on the composable this modifier is applied to.
 * As an alternative, [onClick] and [onLongClick] parameters can be used instead.
 *
 * @param clipToBounds defaults to true to act as a reminder that this layout should probably fill all
 * available space. Otherwise, gestures made outside the composable's layout bounds will not be registered.
 * */
fun Modifier.zoomable(
  state: ZoomableState,
  gestures: EnabledZoomGestures,
  onClick: ((clickedAt: Offset) -> Unit)? = null,
  onClickLabel: String? = null,
  onLongClick: ((clickedAt: Offset) -> Unit)? = null,
  onLongClickLabel: String? = null,
  onDoubleClick: DoubleClickToZoomListener? = DoubleClickToZoomListener.cycle(),
  clipToBounds: Boolean = true,
  interactionSource: MutableInteractionSource? = null,
): Modifier {
  return this.zoomableInternal(
    state = state,
    gestures = gestures,
    onClick = onClick,
    onClickLabel = onClickLabel,
    onLongClick = onLongClick,
    onLongClickLabel = onLongClickLabel,
    clipToBounds = clipToBounds,
    onDoubleClick = onDoubleClick,
    interactionSource = interactionSource,
  )
}

fun Modifier.zoomable(
  state: ZoomableState,
  onClick: ((clickedAt: Offset) -> Unit)? = null,
  onClickLabel: String? = null,
  onLongClick: ((clickedAt: Offset) -> Unit)? = null,
  onLongClickLabel: String? = null,
  clipToBounds: Boolean = true,
  onDoubleClick: DoubleClickToZoomListener? = DoubleClickToZoomListener.cycle(),
  interactionSource: MutableInteractionSource? = null,
): Modifier {
  return this.zoomable(
    state = state,
    gestures = EnabledZoomGestures.ZoomAndPan,
    onClick = onClick,
    onClickLabel = onClickLabel,
    onLongClick = onLongClick,
    onLongClickLabel = onLongClickLabel,
    onDoubleClick = onDoubleClick,
    clipToBounds = clipToBounds,
    interactionSource = interactionSource,
  )
}

@Deprecated("Kept for binary compatibility", level = DeprecationLevel.HIDDEN)
fun Modifier.zoomable(
  state: ZoomableState,
  onClick: ((clickedAt: Offset) -> Unit)? = null,
  onLongClick: ((clickedAt: Offset) -> Unit)? = null,
  clipToBounds: Boolean = true,
  onDoubleClick: DoubleClickToZoomListener? = DoubleClickToZoomListener.cycle(),
  interactionSource: MutableInteractionSource? = null,
): Modifier = zoomable(
  state = state,
  gestures = EnabledZoomGestures.ZoomAndPan,
  onClick = onClick,
  onClickLabel = null,
  onLongClick = onLongClick,
  onLongClickLabel = null,
  onDoubleClick = onDoubleClick,
  clipToBounds = clipToBounds,
  interactionSource = interactionSource,
)

/**
 * Customize accessibility labels announced by assistive technologies (such as TalkBack)
 * for click and long click gestures on zoomable content.
 *
 * This modifier can be applied to `ZoomableImage`, `ZoomableAsyncImage`, or any composable
 * using [Modifier.zoomable].
 */
fun Modifier.zoomableClickLabels(
  onClick: String? = null,
  onLongClick: String? = null,
): Modifier = this then ZoomableClickLabelsElement(
  onClickLabel = onClick,
  onLongClickLabel = onLongClick,
)

@Deprecated("Kept for binary compatibility", level = DeprecationLevel.HIDDEN)
fun Modifier.zoomable(
  state: ZoomableState,
  gestures: EnabledZoomGestures,
  onClick: ((clickedAt: Offset) -> Unit)? = null,
  onLongClick: ((clickedAt: Offset) -> Unit)? = null,
  onDoubleClick: DoubleClickToZoomListener? = DoubleClickToZoomListener.cycle(),
  clipToBounds: Boolean = true,
  interactionSource: MutableInteractionSource? = null,
): Modifier = zoomable(
  state = state,
  gestures = gestures,
  onClick = onClick,
  onClickLabel = null,
  onLongClick = onLongClick,
  onLongClickLabel = null,
  onDoubleClick = onDoubleClick,
  clipToBounds = clipToBounds,
  interactionSource = interactionSource,
)

@Deprecated(
  "Use the 'gestures' parameter instead. " +
    "Replace `enabled = true` with `gestures = ZoomInteractions.ZoomAndPan`, " +
    "or `enabled = false` with `gestures = ZoomInteractions.None`.",
)
fun Modifier.zoomable(
  state: ZoomableState,
  enabled: Boolean = true,
  onClick: ((clickedAt: Offset) -> Unit)? = null,
  onClickLabel: String? = null,
  onLongClick: ((clickedAt: Offset) -> Unit)? = null,
  onLongClickLabel: String? = null,
  clipToBounds: Boolean = true,
  onDoubleClick: DoubleClickToZoomListener? = DoubleClickToZoomListener.cycle(),
  interactionSource: MutableInteractionSource? = null,
): Modifier {
  return this.zoomable(
    state = state,
    gestures = if (enabled) EnabledZoomGestures.ZoomAndPan else EnabledZoomGestures.None,
    onClick = onClick,
    onClickLabel = onClickLabel,
    onLongClick = onLongClick,
    onLongClickLabel = onLongClickLabel,
    clipToBounds = clipToBounds,
    onDoubleClick = onDoubleClick,
    interactionSource = interactionSource,
  )
}

@Deprecated("Kept for binary compatibility", level = DeprecationLevel.HIDDEN)
fun Modifier.zoomable(
  state: ZoomableState,
  enabled: Boolean = true,
  onClick: ((clickedAt: Offset) -> Unit)? = null,
  onLongClick: ((clickedAt: Offset) -> Unit)? = null,
  clipToBounds: Boolean = true,
  onDoubleClick: DoubleClickToZoomListener? = DoubleClickToZoomListener.cycle(),
  interactionSource: MutableInteractionSource? = null,
): Modifier {
  return this.zoomable(
    state = state,
    gestures = if (enabled) EnabledZoomGestures.ZoomAndPan else EnabledZoomGestures.None,
    onClick = onClick,
    onClickLabel = null,
    onLongClick = onLongClick,
    onLongClickLabel = null,
    clipToBounds = clipToBounds,
    onDoubleClick = onDoubleClick,
    interactionSource = interactionSource,
  )
}

@Deprecated("Kept for binary compatibility", level = DeprecationLevel.HIDDEN)
fun Modifier.zoomable(
  state: ZoomableState,
  enabled: Boolean = true,
  onClick: ((clickedAt: Offset) -> Unit)? = null,
  onLongClick: ((clickedAt: Offset) -> Unit)? = null,
  clipToBounds: Boolean = true,
  onDoubleClick: DoubleClickToZoomListener? = DoubleClickToZoomListener.cycle(),
): Modifier {
  return this.zoomable(
    state = state,
    gestures = if (enabled) EnabledZoomGestures.ZoomAndPan else EnabledZoomGestures.None,
    onClick = onClick,
    onClickLabel = null,
    onLongClick = onLongClick,
    onLongClickLabel = null,
    clipToBounds = clipToBounds,
    onDoubleClick = onDoubleClick,
    interactionSource = null,
  )
}

@OptIn(ExperimentalTelephotoApi::class)
private fun Modifier.zoomableInternal(
  state: ZoomableState,
  gestures: EnabledZoomGestures,
  onClick: ((clickedAt: Offset) -> Unit)? = null,
  onClickLabel: String? = null,
  onLongClick: ((clickedAt: Offset) -> Unit)? = null,
  onLongClickLabel: String? = null,
  clipToBounds: Boolean = true,
  onDoubleClick: DoubleClickToZoomListener? = DoubleClickToZoomListener.cycle(),
  interactionSource: MutableInteractionSource? = null,
): Modifier {
  if (gestures.pinchToZoom && !gestures.quickZoom) {
    // Note to self: this function isn't public because it feels weird to
    // have click listeners that will only work when quick zoom is enabled.
    check(onClick == null)
    check(onLongClick == null)
  }

  check(state is RealZoomableState)
  return this
    .thenIf(clipToBounds) {
      Modifier.clipToBounds()
    }
    .onSizeChanged { state.viewportSize = it.toSize() }
    .then(
      ZoomableElement(
        state = state,
        gestures = gestures,
        onClick = onClick,
        onClickLabel = onClickLabel,
        onLongClick = onLongClick,
        onLongClickLabel = onLongClickLabel,
        onDoubleClick = onDoubleClick,
        interactionSource = interactionSource,
      )
    )
    .thenIf(state.hardwareShortcutsSpec.enabled) {
      Modifier
        .then(HardwareShortcutsElement(state, state.hardwareShortcutsSpec))
        .focusable()
    }
    .thenIf(state.autoApplyTransformations) {
      Modifier.applyTransformation { state.contentTransformation }
    }
}

@Deprecated("Kept for binary compatibility", level = DeprecationLevel.HIDDEN)
fun Modifier.zoomable(
  state: ZoomableState,
  enabled: Boolean = true,
  onClick: ((clickedAt: Offset) -> Unit)? = null,
  onLongClick: ((clickedAt: Offset) -> Unit)? = null,
  clipToBounds: Boolean = true,
): Modifier {
  return this.zoomable(
    state = state,
    gestures = if (enabled) EnabledZoomGestures.ZoomAndPan else EnabledZoomGestures.None,
    onClick = onClick,
    onLongClick = onLongClick,
    clipToBounds = clipToBounds,
    onDoubleClick = DoubleClickToZoomListener.cycle(),
  )
}

@Deprecated("Kept for binary compatibility", level = DeprecationLevel.HIDDEN)
fun Modifier.zoomable(
  state: ZoomableState,
  gestures: EnabledZoomGestures,
  onClick: ((clickedAt: Offset) -> Unit)? = null,
  onLongClick: ((clickedAt: Offset) -> Unit)? = null,
  onDoubleClick: DoubleClickToZoomListener? = DoubleClickToZoomListener.cycle(),
  clipToBounds: Boolean = true,
): Modifier {
  return this.zoomable(
    state = state,
    gestures = gestures,
    onClick = onClick,
    onClickLabel = null,
    onLongClick = onLongClick,
    onLongClickLabel = null,
    onDoubleClick = onDoubleClick,
    clipToBounds = clipToBounds,
    interactionSource = null,
  )
}

@Deprecated("Kept for binary compatibility", level = DeprecationLevel.HIDDEN)
fun Modifier.zoomable(
  state: ZoomableState,
  onClick: ((clickedAt: Offset) -> Unit)? = null,
  onLongClick: ((clickedAt: Offset) -> Unit)? = null,
  clipToBounds: Boolean = true,
  onDoubleClick: DoubleClickToZoomListener? = DoubleClickToZoomListener.cycle(),
): Modifier {
  return this.zoomable(
    state = state,
    gestures = EnabledZoomGestures.ZoomAndPan,
    onClick = onClick,
    onClickLabel = null,
    onLongClick = onLongClick,
    onLongClickLabel = null,
    clipToBounds = clipToBounds,
    onDoubleClick = onDoubleClick,
    interactionSource = null,
  )
}

@OptIn(ExperimentalTelephotoApi::class)
private data class ZoomableElement(
  private val state: RealZoomableState,
  private val gestures: EnabledZoomGestures,
  private val onClick: ((clickedAt: Offset) -> Unit)?,
  private val onClickLabel: String?,
  private val onLongClick: ((clickedAt: Offset) -> Unit)?,
  private val onLongClickLabel: String?,
  private val onDoubleClick: DoubleClickToZoomListener?,
  private val interactionSource: MutableInteractionSource?,
) : ModifierNodeElement<ZoomableNode>() {

  override fun create(): ZoomableNode = ZoomableNode(
    state = state,
    gestures = gestures,
    onClick = onClick,
    onClickLabel = onClickLabel,
    onLongClick = onLongClick,
    onLongClickLabel = onLongClickLabel,
    onDoubleClick = onDoubleClick,
    interactionSource = interactionSource,
  )

  override fun update(node: ZoomableNode) {
    node.update(
      state = state,
      gestures = gestures,
      onClick = onClick,
      onClickLabel = onClickLabel,
      onLongClick = onLongClick,
      onLongClickLabel = onLongClickLabel,
      onDoubleClick = onDoubleClick,
      interactionSource = interactionSource,
    )
  }

  override fun InspectorInfo.inspectableProperties() {
    name = "zoomable"
    properties["state"] = state
    properties["gestures"] = gestures
    properties["onClick"] = onClick
    properties["onClickLabel"] = onClickLabel
    properties["onLongClick"] = onLongClick
    properties["onLongClickLabel"] = onLongClickLabel
    properties["onDoubleClick"] = onDoubleClick
    properties["interactionSource"] = interactionSource
  }
}

private data class ZoomableClickLabelsElement(
  private val onClickLabel: String?,
  private val onLongClickLabel: String?,
) : ModifierNodeElement<ZoomableClickLabelsNode>() {
  override fun create(): ZoomableClickLabelsNode = ZoomableClickLabelsNode(
    onClickLabel = onClickLabel,
    onLongClickLabel = onLongClickLabel,
  )

  override fun update(node: ZoomableClickLabelsNode) {
    node.update(
      onClickLabel = onClickLabel,
      onLongClickLabel = onLongClickLabel,
    )
  }

  override fun InspectorInfo.inspectableProperties() {
    name = "zoomableClickLabels"
    properties["onClick"] = onClickLabel
    properties["onLongClick"] = onLongClickLabel
  }
}

private class ZoomableClickLabelsNode(
  var onClickLabel: String?,
  var onLongClickLabel: String?,
) : Modifier.Node(), TraversableNode {

  override val traverseKey: Any get() = TraverseKey

  var isDetaching: Boolean = false
    private set

  override fun onAttach() {
    super.onAttach()
    isDetaching = false
    notifyAffectedZoomableNodes()
  }

  override fun onDetach() {
    isDetaching = true
    notifyAffectedZoomableNodes()
    super.onDetach()
  }

  override fun onReset() {
    isDetaching = false
    super.onReset()
  }

  fun update(
    onClickLabel: String?,
    onLongClickLabel: String?,
  ) {
    if (this.onClickLabel != onClickLabel || this.onLongClickLabel != onLongClickLabel) {
      this.onClickLabel = onClickLabel
      this.onLongClickLabel = onLongClickLabel
      notifyAffectedZoomableNodes()
    }
  }

  private fun notifyAffectedZoomableNodes() {
    if (!isAttached) return
    val canCheckLayoutNode = requireLayoutCoordinates().isAttached
    traverseAncestors(ZoomableNode.TraverseKey) { node ->
      val zoomableNode = node as ZoomableNode
      val isSameLayoutNode = !canCheckLayoutNode || zoomableNode.isSameLayoutNodeAs(this)
      if (zoomableNode.isAttached && !zoomableNode.isDetaching && isSameLayoutNode) {
        zoomableNode.invalidateSemantics()
      }
      isSameLayoutNode
    }
    traverseDescendants(ZoomableNode.TraverseKey) { node ->
      val zoomableNode = node as ZoomableNode
      if (zoomableNode.isAttached && !zoomableNode.isDetaching) {
        zoomableNode.invalidateSemantics()
      }
      TraverseDescendantsAction.ContinueTraversal
    }
  }

  companion object {
    val TraverseKey = Any()
  }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalTelephotoApi::class)
private class ZoomableNode(
  private var state: RealZoomableState,
  gestures: EnabledZoomGestures,
  private var onClick: ((clickedAt: Offset) -> Unit)?,
  private var onClickLabel: String?,
  private var onLongClick: ((clickedAt: Offset) -> Unit)?,
  private var onLongClickLabel: String?,
  onDoubleClick: DoubleClickToZoomListener?,
  interactionSource: MutableInteractionSource?,
) : DelegatingNode(), CompositionLocalConsumerModifierNode, SemanticsModifierNode, TraversableNode {

  override val traverseKey: Any get() = TraverseKey

  var isDetaching: Boolean = false
    private set

  private val onTapCallback: (SpatialOffset) -> Unit = { offset ->
    val viewportOffset = with(state.coordinateSystem) {
      offset.offsetIn(CoordinateSpace.Viewport)
    }
    onClick?.invoke(viewportOffset)
  }

  private val onLongPressCallback: (SpatialOffset) -> Unit = { offset ->
    val viewportOffset = with(state.coordinateSystem) {
      offset.offsetIn(CoordinateSpace.Viewport)
    }
    onLongClick?.invoke(viewportOffset)
  }

  override fun onAttach() {
    super.onAttach()
    isDetaching = false
  }

  override fun onDetach() {
    isDetaching = true
    super.onDetach()
  }

  override fun onReset() {
    isDetaching = false
    super.onReset()
  }

  override fun SemanticsPropertyReceiver.applySemantics() {
    val hasClickHandler = onClick != null
    val hasLongClickHandler = onLongClick != null
    if (!hasClickHandler && !hasLongClickHandler) {
      return
    }

    val (resolvedOnClickLabel, resolvedOnLongClickLabel) = resolveClickLabels()

    if (hasClickHandler) {
      onClick(label = resolvedOnClickLabel) {
        onClick?.invoke(semanticClickCenter(state.transformedContentBounds, state.viewportSize))
        true
      }
    }
    if (hasLongClickHandler) {
      onLongClick(label = resolvedOnLongClickLabel) {
        onLongClick?.invoke(semanticClickCenter(state.transformedContentBounds, state.viewportSize))
        true
      }
    }
  }

  private fun resolveClickLabels(): Pair<String?, String?> {
    var resolvedOnClickLabel = onClickLabel
    var resolvedOnLongClickLabel = onLongClickLabel

    if (resolvedOnClickLabel == null || resolvedOnLongClickLabel == null) {
      traverseDescendants(ZoomableClickLabelsNode.TraverseKey) { node ->
        val labelsNode = node as ZoomableClickLabelsNode
        if (!labelsNode.isSameLayoutNodeAs(this)) {
          TraverseDescendantsAction.CancelTraversal
        } else {
          if (!labelsNode.isDetaching) {
            if (resolvedOnClickLabel == null) {
              resolvedOnClickLabel = labelsNode.onClickLabel
            }
            if (resolvedOnLongClickLabel == null) {
              resolvedOnLongClickLabel = labelsNode.onLongClickLabel
            }
          }
          if (resolvedOnClickLabel == null || resolvedOnLongClickLabel == null) {
            TraverseDescendantsAction.ContinueTraversal
          } else {
            TraverseDescendantsAction.CancelTraversal
          }
        }
      }
    }

    if (resolvedOnClickLabel == null || resolvedOnLongClickLabel == null) {
      traverseAncestors(ZoomableClickLabelsNode.TraverseKey) { node ->
        val labelsNode = node as ZoomableClickLabelsNode
        if (!labelsNode.isDetaching) {
          if (resolvedOnClickLabel == null) {
            resolvedOnClickLabel = labelsNode.onClickLabel
          }
          if (resolvedOnLongClickLabel == null) {
            resolvedOnLongClickLabel = labelsNode.onLongClickLabel
          }
        }
        resolvedOnClickLabel == null || resolvedOnLongClickLabel == null
      }
    }

    return resolvedOnClickLabel to resolvedOnLongClickLabel
  }

  companion object {
    val TraverseKey = Any()
  }

  private val hapticFeedback: HapticFeedback
    get() = currentValueOf(LocalHapticFeedback)

  val onPress: () -> Unit = {
    coroutineScope.launch {
      state.transformableState.stopTransformation(MutatePriorities.FlingAnimation)
    }
  }
  val onQuickZoomStopped = {
    if (state.overzoomBoundaryState().isUnderOrOverZoomed) {
      coroutineScope.launch {
        hapticFeedback.performHapticFeedback(HapticFeedbackType.Reject)
        state.animateSettlingOfZoomOnGestureEnd()
      }
    }
  }
  val onTransformStopped: (velocity: Velocity) -> Unit = { velocity ->
    if (state.isReadyForInteraction) {
      coroutineScope.launch {
        val boundaryState = state.overzoomBoundaryState()
        if (boundaryState is OverzoomBoundaryState.WithinBounds) {
          state.fling(velocity = velocity, density = requireDensity())
        } else {
          val hapticType = when (boundaryState) {
            OverzoomBoundaryState.OverZoomed -> state.zoomSpec.maximum.overzoomEffect.hapticFeedbackType()
            OverzoomBoundaryState.UnderZoomed -> state.zoomSpec.minimum.overzoomEffect.hapticFeedbackType()
            OverzoomBoundaryState.WithinBounds -> {
              // https://kotlinlang.org/docs/whatsnew2220.html#data-flow-based-exhaustiveness-checks-for-when-expressions
              error("will no longer be needed in a future kotlin release")
            }
          }
          hapticFeedback.performHapticFeedback(hapticType)
          state.animateSettlingOfZoomOnGestureEnd()
        }
      }
    }
  }

  private val tappableAndQuickZoomableNode = TappableAndQuickZoomableElement(
    quickZoomEnabled = gestures.quickZoom,
    transformableState = state.transformableState,
    onPress = onPress,
    onTap = onClick?.let { onTapCallback },
    onLongPress = onLongClick?.let { onLongPressCallback },
    onDoubleTap = onDoubleClick?.withCoroutineScope(),
    onQuickZoomStopped = onQuickZoomStopped,
  ).create()

  private val transformableNode = TransformableElement(
    state = state.transformableState,
    canPan = { gestures.pan && state.canConsumePanChange(it) },
    enabled = gestures.pinchToZoom,
    onTransformStopped = onTransformStopped,
    lockRotationOnZoomPan = false,
  ).create()

  private val pressInteractionNode = PressInteractionElement(
    interactionSource = interactionSource,
  ).create()

  init {
    // Note to self: the order in which these nodes are delegated is important.
    delegate(tappableAndQuickZoomableNode)
    delegate(transformableNode)
    delegate(pressInteractionNode)
  }

  fun update(
    state: RealZoomableState,
    gestures: EnabledZoomGestures,
    onClick: ((clickedAt: Offset) -> Unit)?,
    onClickLabel: String?,
    onLongClick: ((clickedAt: Offset) -> Unit)?,
    onLongClickLabel: String?,
    onDoubleClick: DoubleClickToZoomListener?,
    interactionSource: MutableInteractionSource?,
  ) {
    if (this.state != state) {
      // Note to self: when the state is updated, the delegated
      // nodes are implicitly reset in the following update() calls.
      this.state = state
    }
    val semanticsChanged = (this.onClick == null) != (onClick == null) ||
      this.onClickLabel != onClickLabel ||
      (this.onLongClick == null) != (onLongClick == null) ||
      this.onLongClickLabel != onLongClickLabel

    this.onClick = onClick
    this.onClickLabel = onClickLabel
    this.onLongClick = onLongClick
    this.onLongClickLabel = onLongClickLabel

    if (semanticsChanged) {
      invalidateSemantics()
    }

    transformableNode.update(
      state = state.transformableState,
      canPan = { gestures.pan && state.canConsumePanChange(it) },
      lockRotationOnZoomPan = false,
      enabled = gestures.pinchToZoom,
      onTransformStopped = onTransformStopped,
    )
    tappableAndQuickZoomableNode.update(
      onPress = onPress,
      onTap = onClick?.let { onTapCallback },
      onLongPress = onLongClick?.let { onLongPressCallback },
      onDoubleTap = onDoubleClick?.withCoroutineScope(),
      onQuickZoomStopped = onQuickZoomStopped,
      transformableState = state.transformableState,
      quickZoomEnabled = gestures.quickZoom,
    )
    pressInteractionNode.update(
      interactionSource = interactionSource,
    )
  }

  private fun DoubleClickToZoomListener.withCoroutineScope(): (centroid: SpatialOffset) -> Unit {
    val delegate = this
    return { centroid: SpatialOffset ->
      coroutineScope.launch {
        with(delegate) {
          state.coordinateSystem.onDoubleClick(state, centroid)
        }
      }
    }
  }
}

private fun DelegatableNode.isSameLayoutNodeAs(other: DelegatableNode): Boolean {
  if (!node.isAttached || !other.node.isAttached) return false
  val selfCoords = requireLayoutCoordinates()
  val otherCoords = other.requireLayoutCoordinates()
  if (!selfCoords.isAttached || !otherCoords.isAttached) return false
  return selfCoords.parentLayoutCoordinates === otherCoords.parentLayoutCoordinates
}

internal fun semanticClickCenter(
  transformedContentBounds: Rect,
  viewportSize: Size,
): Offset {
  return transformedContentBounds
    .takeIf { it.width > 0f && it.height > 0f }
    ?.center
    ?.takeIf { it.isSpecified && !it.x.isNaN() && !it.y.isNaN() }
    ?: viewportSize
      .takeIf { it.isSpecifiedAndNonEmpty }
      ?.center
      ?.takeIf { it.isSpecified && !it.x.isNaN() && !it.y.isNaN() }
    ?: Offset.Zero
}

private inline fun Modifier.thenIf(predicate: Boolean, other: () -> Modifier): Modifier {
  return if (predicate) this.then(other()) else this
}

private fun OverzoomEffect.hapticFeedbackType(): HapticFeedbackType {
  return when (this) {
    OverzoomEffect.NoLimits -> HapticFeedbackType.GestureEnd
    else -> HapticFeedbackType.Reject
  }
}
