package com.example.ui.components

import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity

/**
 * Nested scroll connection that consumes only leftover downward scroll
 * (when the user drags upward past the bottom of a list, available.y < 0).
 *
 * This prevents bottom-edge overscroll/drag fighting inside a Material 3
 * [androidx.compose.material3.ModalBottomSheet] while preserving natural
 * pull-down dismissal (available.y > 0) when scrolled to the top.
 */
@Composable
fun rememberSheetDownwardScrollConsumer(): NestedScrollConnection {
  return remember {
    object : NestedScrollConnection {
      override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource
      ): Offset {
        return if (available.y < 0f) {
          Offset(x = 0f, y = available.y)
        } else {
          Offset.Zero
        }
      }

      override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        return if (available.y < 0f) {
          Velocity(x = 0f, y = available.y)
        } else {
          Velocity.Zero
        }
      }
    }
  }
}

/**
 * Disables Compose stretch overscroll inside ModalBottomSheet content and provides a
 * [NestedScrollConnection] modifier that consumes leftover downward scroll/fling.
 */
@Composable
fun SheetScrollContainer(
  content: @Composable (sheetScrollModifier: Modifier) -> Unit
) {
  val connection = rememberSheetDownwardScrollConsumer()
  CompositionLocalProvider(LocalOverscrollFactory provides null) {
    content(Modifier.nestedScroll(connection))
  }
}
