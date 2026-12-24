package com.vara.mediatracker.ui.m3e

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Widest a modal form gets when it is presented as a dialog on a larger window. */
private val SheetDialogWidth = 560.dp

/**
 * The one secondary sheet.
 *
 * On compact windows this is M3's `ModalBottomSheet`, which already handles predictive back,
 * drag-to-dismiss and scrim behaviour. On medium windows and up, Material's layout guidance swaps
 * a bottom sheet for a centered dialog so the modal does not stretch edge to edge across a
 * tablet or desktop-sized window; the content and footer are the same in both presentations.
 *
 * The detail screen deliberately does **not** use this: on compact and medium windows its
 * hero-poster flight and collapsing header are a different interaction, and at expanded and wider
 * it lives in the supporting pane of the list-detail layout instead of a modal at all.
 */
@Composable
fun M3ESheet(
    onDismiss: () -> Unit,
    cancelable: Boolean = true,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    if (usesDialogSheet(LocalWindowSizeClass.current)) {
        Dialog(
            onDismissRequest = { if (cancelable) onDismiss() },
            properties = DialogProperties(
                dismissOnBackPress = cancelable,
                dismissOnClickOutside = cancelable,
                usePlatformDefaultWidth = false
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = M3ESpacing.page, vertical = M3ESpacing.sectionGap),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier
                        .widthIn(max = SheetDialogWidth)
                        .fillMaxWidth(),
                    shape = M3EShape.hero(),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    tonalElevation = 3.dp,
                    shadowElevation = 6.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .imePadding()
                            .padding(top = M3ESpacing.page)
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
                        Spacer(Modifier.height(M3ESpacing.page))
                    }
                }
            }
        }
        return
    }

    M3EBottomSheet(onDismiss = onDismiss, cancelable = cancelable, footer = footer, content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun M3EBottomSheet(
    onDismiss: () -> Unit,
    cancelable: Boolean,
    footer: (@Composable () -> Unit)?,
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
