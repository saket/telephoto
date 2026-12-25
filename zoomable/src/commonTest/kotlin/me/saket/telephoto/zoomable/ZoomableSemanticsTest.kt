package me.saket.telephoto.zoomable

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNotEqualTo
import kotlin.test.Test
import me.saket.telephoto.zoomable.internal.SavedZoomableState

class ZoomableSemanticsTest {
  @Test fun `semantic click center prefers non-empty content bounds over viewport center`() {
    assertThat(
      semanticClickCenter(
        transformedContentBounds = Rect(left = 10f, top = 20f, right = 110f, bottom = 220f),
        viewportSize = Size(500f, 800f),
      )
    ).isEqualTo(Offset(60f, 120f))
  }

  @Test fun `semantic click center falls back to viewport center when content bounds are empty`() {
    val viewportSize = Size(200f, 300f)

    assertThat(
      semanticClickCenter(
        transformedContentBounds = Rect.Zero,
        viewportSize = viewportSize,
      )
    ).isEqualTo(Offset(100f, 150f))

    assertThat(
      semanticClickCenter(
        transformedContentBounds = Rect(left = 40f, top = 50f, right = 40f, bottom = 250f),
        viewportSize = viewportSize,
      )
    ).isEqualTo(Offset(100f, 150f))

    assertThat(
      semanticClickCenter(
        transformedContentBounds = Rect(left = Float.NaN, top = 0f, right = 100f, bottom = 100f),
        viewportSize = viewportSize,
      )
    ).isEqualTo(Offset(100f, 150f))
  }

  @Test fun `semantic click center falls back to zero when bounds and viewport are unready`() {
    assertThat(
      semanticClickCenter(
        transformedContentBounds = Rect.Zero,
        viewportSize = Size.Unspecified,
      )
    ).isEqualTo(Offset.Zero)

    assertThat(
      semanticClickCenter(
        transformedContentBounds = Rect.Zero,
        viewportSize = Size.Zero,
      )
    ).isEqualTo(Offset.Zero)
  }

  @Test fun `zoomable element preserves callback equality across calls`() {
    val state = RealZoomableState(SavedZoomableState(autoApplyTransformations = true))
    val onClick: (Offset) -> Unit = {}
    val onLongClick: (Offset) -> Unit = {}
    val onDoubleClick = DoubleClickToZoomListener.cycle()

    val first = Modifier.zoomable(
      state = state,
      onClick = onClick,
      onClickLabel = "Open",
      onLongClick = onLongClick,
      onLongClickLabel = "Menu",
      onDoubleClick = onDoubleClick,
    ).findZoomableElement()

    val second = Modifier.zoomable(
      state = state,
      onClick = onClick,
      onClickLabel = "Open",
      onLongClick = onLongClick,
      onLongClickLabel = "Menu",
      onDoubleClick = onDoubleClick,
    ).findZoomableElement()

    val differentLabel = Modifier.zoomable(
      state = state,
      onClick = onClick,
      onClickLabel = "Inspect",
      onLongClick = onLongClick,
      onLongClickLabel = "Menu",
      onDoubleClick = onDoubleClick,
    ).findZoomableElement()

    assertThat(first).isEqualTo(second)
    assertThat(first).isNotEqualTo(differentLabel)
  }

  @Test fun `zoomableClickLabels decorator modifier compares by labels`() {
    assertThat(Modifier.zoomableClickLabels(onClick = "Open", onLongClick = "Options"))
      .isEqualTo(Modifier.zoomableClickLabels(onClick = "Open", onLongClick = "Options"))
    assertThat(Modifier.zoomableClickLabels(onClick = "Open", onLongClick = "Options"))
      .isNotEqualTo(Modifier.zoomableClickLabels(onClick = "Close", onLongClick = "Options"))
  }

  private fun Modifier.findZoomableElement(): Any {
    return foldIn<Any?>(null) { found, element ->
      found ?: element.takeIf { it::class.simpleName == "ZoomableElement" }
    } ?: error("ZoomableElement not found")
  }
}
