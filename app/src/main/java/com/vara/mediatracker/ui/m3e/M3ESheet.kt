package com.vara.mediatracker.ui.m3e

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * The one secondary sheet.
 *
 * M3's `ModalBottomSheet` already handles predictive back, drag-to-dismiss and scrim behaviour;
 * this wrapper adds the app's shape/colour tokens and the pinned-footer layout. The content
 * scrolls; the footer does not, so a Save/Delete row cannot disappear under a long list.
 *
 * The detail screen deliberately does **not** use this: its hero-poster flight and collapsing
 * header are a different interaction, and replacing that window with a sheet would fight the
 * animation rather than simplify it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun M3ESheet(
    onDismiss: () -> Unit,
    cancelable: Boolean = true,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != androidx.compose.material3.SheetValue.Hidden || cancelable }
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f),
        sheetGesturesEnabled = cancelable,
        dragHandle = if (cancelable) {
            { BottomSheetDefaults.DragHandle() }
        } else {
            null
        },
        contentWindowInsets = { WindowInsets.statusBars },
        properties = ModalBottomSheetProperties(
            shouldDismissOnBackPress = cancelable,
            shouldDismissOnClickOutside = cancelable
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(bottom = M3ESpacing.sectionGap)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = M3ESpacing.page)
            ) {
                content()
            }
            if (footer != null) {
                Spacer(Modifier.height(M3ESpacing.tightGap))
                Column(modifier = Modifier.padding(horizontal = M3ESpacing.page)) {
                    footer()
                }
            }
        }
    }
}
