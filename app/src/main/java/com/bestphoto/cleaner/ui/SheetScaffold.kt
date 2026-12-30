package com.bestphoto.cleaner.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * 🪶 v1.8.6 시트 공통 뼈대 — 다섯 시트가 각자 복사하던 Dialog+Surface+Column 을 한 곳으로 모았다.
 *  - compact(기본): Dialog + Surface(24dp 라운드 · surface · tonalElevation 2dp · fillMaxWidth) + Column(14dp 여백 · 8dp 간격)
 *  - fullScreen: Dialog(usePlatformDefaultWidth=false · decorFitsSystemWindows=false) + Surface(fillMaxSize · background) + Column(fillMaxSize · safeDrawingPadding)
 * 제목·닫기 행은 [header], 본문은 [content] 로 넘긴다. 동작·모양·문구는 시트마다 쓰던 그대로다.
 */
@Composable
internal fun SheetScaffold(
    onDismiss: () -> Unit,
    fullScreen: Boolean = false,
    dismissEnabled: Boolean = true,
    header: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    if (fullScreen) {
        Dialog(
            onDismissRequest = { if (dismissEnabled) onDismiss() },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .safeDrawingPadding()
                ) {
                    header()
                    content()
                }
            }
        }
    } else {
        Dialog(onDismissRequest = { if (dismissEnabled) onDismiss() }) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    header()
                    content()
                }
            }
        }
    }
}
