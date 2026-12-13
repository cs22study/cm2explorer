package com.cs22study.cm2explorer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cs22study.cm2explorer.core.explorer.ClipboardMode
import com.cs22study.cm2explorer.core.explorer.ClipboardPayload
import com.cs22study.cm2explorer.core.explorer.SortField
import com.cs22study.cm2explorer.core.gesture.GestureMatchResult
import com.cs22study.cm2explorer.core.gesture.GesturePoint
import com.cs22study.cm2explorer.core.gesture.GestureRecognizer
import com.cs22study.cm2explorer.core.security.PathSanitizer
import com.cs22study.cm2explorer.core.storage.FileEntry
import java.io.File

data class ExplorerTab(
    val id: String,
    val title: String,
    val path: String,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileExplorerScreen(
    tabs: List<ExplorerTab>,
    activeTabIndex: Int,
    entries: List<FileEntry>,
    selectedPaths: Set<String>,
    clipboard: ClipboardPayload?,
    sortField: SortField,
    sortAscending: Boolean,
    isGridView: Boolean,
    showPastePromptBanner: Boolean,
    recognizer: GestureRecognizer,
    onSelectTab: (Int) -> Unit,
    onAddTab: () -> Unit,
    onCloseTab: (Int) -> Unit,
    onNavigateTo: (String) -> Unit,
    onGoUp: () -> Unit,
    onGoHome: () -> Unit,
    onRefresh: () -> Unit,
    onToggleGridView: () -> Unit,
    onChangeSort: (SortField, Boolean) -> Unit,
    onToggleSelect: (String) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onCopySelected: () -> Unit,
    onCutSelected: () -> Unit,
    onSoftDeleteSelected: () -> Unit,
    onDirectDeleteSelected: () -> Unit,
    onInstallApk: (FileEntry) -> Unit,
    onRenameEntry: (FileEntry, String) -> Unit,
    onCreateFolder: (String) -> Unit,
    onPasteHere: (overwrite: Boolean) -> Unit,
    onClearClipboard: () -> Unit,
    onDismissPastePrompt: () -> Unit,
    onOpenGesturePad: () -> Unit,
    onGestureMatched: (GestureMatchResult) -> Unit,
    onGestureUnrecognized: () -> Unit,
    onCenterDotGestureActiveChanged: (Boolean) -> Unit,
) {
    val currentPath = tabs.getOrNull(activeTabIndex)?.path ?: ""
    val selectionMode = selectedPaths.isNotEmpty()
    var searchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showSortMenu by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<FileEntry?>(null) }
    var showPasteConfirmDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showDirectDeleteConfirmDialog by remember { mutableStateOf(false) }

    val dotStrokePoints = remember { mutableStateListOf<GesturePoint>() }
    var isDrawingFromDot by remember { mutableStateOf(false) }
    var dotTopLeftInBox by remember { mutableStateOf(Offset.Zero) }

    val displayedEntries = remember(entries, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) entries else entries.filter { it.name.lowercase().contains(q) }
    }

    val selectedApkEntry = remember(displayedEntries, selectedPaths) {
        if (selectedPaths.size != 1) {
            null
        } else {
            displayedEntries.firstOrNull {
                it.path in selectedPaths && !it.isDirectory && it.name.endsWith(".apk", ignoreCase = true)
            }
        }
    }

    val allDisplayedSelected = displayedEntries.isNotEmpty() &&
        displayedEntries.all { it.path in selectedPaths }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // ES-style Tab Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IconButton(onClick = onGoHome, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Filled.Home, contentDescription = "回母資料夾", tint = Cm2Colors.PrimaryBlue)
                }
                tabs.forEachIndexed { index, tab ->
                    val active = index == activeTabIndex
                    Surface(
                        color = if (active) Cm2Colors.PrimaryBlue else Color.White,
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, if (active) Cm2Colors.PrimaryBlue else Color(0xFFD0D7DE)),
                        modifier = Modifier.clickable { onSelectTab(index) },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = tab.title,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) Color.White else Color.DarkGray,
                                maxLines = 1,
                            )
                            if (tabs.size > 1) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "關閉分頁",
                                    tint = if (active) Color.White else Color.Gray,
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clickable { onCloseTab(index) },
                                )
                            }
                        }
                    }
                }
                IconButton(onClick = onAddTab, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Filled.Add, contentDescription = "新增分頁", tint = Cm2Colors.PrimaryBlue)
                }
            }

            // Selection Top Header OR Breadcrumb Bar
            if (selectionMode) {
                Surface(color = Cm2Colors.PrimaryBlue, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "已選取 ${selectedPaths.size}/${displayedEntries.size}",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                        Row {
                            TextButton(onClick = onSelectAll) {
                                Icon(Icons.Filled.SelectAll, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("全選", color = Color.White)
                            }
                            TextButton(onClick = onClearSelection) {
                                Text("取消", color = Color.White)
                            }
                        }
                    }
                }
            } else {
                Surface(color = Color.White, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onGoUp, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "上一層")
                        }
                        Text(
                            text = if (PathSanitizer.isSafContentUri(currentPath)) {
                                "SAF > ${PathSanitizer.extractDisplayName(currentPath)}"
                            } else {
                                currentPath.ifBlank { "/" }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Box {
                            IconButton(onClick = { showSortMenu = true }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "排序")
                            }
                            DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                                SortField.entries.forEach { field ->
                                    val label = when (field) {
                                        SortField.NAME -> "依名稱"
                                        SortField.MODIFIED_TIME -> "依修改時間"
                                        SortField.SIZE -> "依檔案大小"
                                    }
                                    DropdownMenuItem(
                                        text = {
                                            val mark = if (sortField == field) (if (sortAscending) " ↑" else " ↓") else ""
                                            Text("$label$mark")
                                        },
                                        onClick = {
                                            showSortMenu = false
                                            val nextAsc = if (sortField == field) !sortAscending else true
                                            onChangeSort(field, nextAsc)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (searchVisible) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("過濾目前目錄檔案...") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = {
                            searchQuery = ""
                            searchVisible = false
                        }) {
                            Icon(Icons.Filled.Close, contentDescription = "關閉搜尋")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }

            // Gesture 'O' Paste Banner when clipboard has items
            if (showPastePromptBanner && clipboard != null) {
                Surface(color = Cm2Colors.SuccessBg, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "手勢「O」已到達目標資料夾，是否貼上覆蓋 ${clipboard.items.size} 項目？",
                            style = MaterialTheme.typography.bodySmall,
                            color = Cm2Colors.SuccessGreen,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        Row {
                            Button(
                                onClick = {
                                    onDismissPastePrompt()
                                    showPasteConfirmDialog = true
                                },
                            ) {
                                Text("一鍵貼上")
                            }
                            IconButton(onClick = onDismissPastePrompt) {
                                Icon(Icons.Filled.Close, contentDescription = "忽略")
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            // File List / Grid + Center Dark Dot Gesture Zone
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (displayedEntries.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("此資料夾是空的", color = Color.Gray)
                    }
                } else if (isGridView) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 105.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(10.dp),
                    ) {
                        items(displayedEntries, key = { it.path }) { entry ->
                            val selected = entry.path in selectedPaths
                            ExplorerGridItem(
                                entry = entry,
                                selected = selected,
                                onClick = {
                                    if (selectionMode) {
                                        onToggleSelect(entry.path)
                                    } else if (entry.isDirectory) {
                                        onNavigateTo(entry.path)
                                    } else {
                                        onToggleSelect(entry.path)
                                    }
                                },
                                onLongClick = { onToggleSelect(entry.path) },
                            )
                        }
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(displayedEntries, key = { it.path }) { entry ->
                            val selected = entry.path in selectedPaths
                            ExplorerListItem(
                                entry = entry,
                                selected = selected,
                                onClick = {
                                    if (selectionMode) {
                                        onToggleSelect(entry.path)
                                    } else if (entry.isDirectory) {
                                        onNavigateTo(entry.path)
                                    } else {
                                        onToggleSelect(entry.path)
                                    }
                                },
                                onLongClick = { onToggleSelect(entry.path) },
                            )
                            HorizontalDivider(thickness = 0.5.dp)
                        }
                    }
                }

                // Live gesture stroke overlay when drawing from center dot
                if (isDrawingFromDot && dotStrokePoints.size >= 2) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val path = Path().apply {
                            moveTo(dotStrokePoints.first().x, dotStrokePoints.first().y)
                            for (i in 1 until dotStrokePoints.size) {
                                lineTo(dotStrokePoints[i].x, dotStrokePoints[i].y)
                            }
                        }
                        drawPath(
                            path = path,
                            color = Color(0x88FFFFFF),
                            style = Stroke(width = 18f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                        drawPath(
                            path = path,
                            color = Cm2Colors.PrimaryBlue,
                            style = Stroke(width = 11f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }
                    Surface(
                        color = Color(0xCC102A43),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp),
                    ) {
                        Text(
                            text = "手勢繪製中… 畫「一」回母資料夾 ｜ 畫「O」去目標 files",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }

                // (6) Center slightly-dark circular dot for gesture drawing
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .onGloballyPositioned { coords ->
                            dotTopLeftInBox = coords.positionInParent()
                        }
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(
                            if (isDrawingFromDot) Color(0xCC1565C0) else Color(0x8C263238),
                        )
                        .border(
                            width = 2.dp,
                            color = if (isDrawingFromDot) Color(0xFFFFCA28) else Color(0xBB607D8B),
                            shape = CircleShape,
                        )
                        .pointerInput(recognizer) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                onCenterDotGestureActiveChanged(true)
                                try {
                                    dotStrokePoints.clear()
                                    val slopChange = awaitTouchSlopOrCancellation(down.id) { change, _ ->
                                        change.consume()
                                        isDrawingFromDot = true
                                        dotStrokePoints.add(
                                            GesturePoint(
                                                dotTopLeftInBox.x + down.position.x,
                                                dotTopLeftInBox.y + down.position.y,
                                            ),
                                        )
                                        dotStrokePoints.add(
                                            GesturePoint(
                                                dotTopLeftInBox.x + change.position.x,
                                                dotTopLeftInBox.y + change.position.y,
                                            ),
                                        )
                                    }
                                    if (slopChange == null) {
                                        val liftedCleanly = currentEvent.changes.firstOrNull { it.id == down.id }?.pressed == false
                                        if (liftedCleanly) {
                                            onOpenGesturePad()
                                        }
                                    } else {
                                        while (true) {
                                            val event = awaitPointerEvent(PointerEventPass.Main)
                                            val activeChange = event.changes.firstOrNull { it.id == down.id }
                                            if (activeChange == null || !activeChange.pressed) {
                                                break
                                            }
                                            activeChange.consume()
                                            dotStrokePoints.add(
                                                GesturePoint(
                                                    dotTopLeftInBox.x + activeChange.position.x,
                                                    dotTopLeftInBox.y + activeChange.position.y,
                                                ),
                                            )
                                        }
                                        if (dotStrokePoints.size >= 2) {
                                            when (val result = recognizer.recognize(dotStrokePoints.toList())) {
                                                is GestureMatchResult.BuiltIn,
                                                is GestureMatchResult.Custom -> onGestureMatched(result)
                                                GestureMatchResult.Unrecognized -> onGestureUnrecognized()
                                            }
                                        }
                                    }
                                } finally {
                                    isDrawingFromDot = false
                                    dotStrokePoints.clear()
                                    onCenterDotGestureActiveChanged(false)
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Gesture,
                        contentDescription = "中間手勢圓點（按住拖曳畫「一」或「O」）",
                        tint = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            // Bottom Action Bar (ES Explorer style: Normal vs Selection vs Paste)
            Surface(color = Color.White, shadowElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
                if (selectionMode) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ToolbarAction(
                            icon = Icons.Filled.SelectAll,
                            label = if (allDisplayedSelected) "全不選" else "全選",
                            onClick = { if (allDisplayedSelected) onClearSelection() else onSelectAll() },
                            modifier = Modifier.weight(1f),
                            compact = true,
                        )
                        ToolbarAction(
                            icon = Icons.Filled.ContentCopy,
                            label = "複製",
                            onClick = onCopySelected,
                            modifier = Modifier.weight(1f),
                            compact = true,
                        )
                        ToolbarAction(
                            icon = Icons.Filled.ContentCut,
                            label = "剪下",
                            onClick = onCutSelected,
                            modifier = Modifier.weight(1f),
                            compact = true,
                        )
                        ToolbarAction(
                            icon = Icons.Filled.DriveFileRenameOutline,
                            label = "更名",
                            onClick = { renameTarget = displayedEntries.firstOrNull { it.path in selectedPaths } },
                            enabled = selectedPaths.size == 1,
                            modifier = Modifier.weight(1f),
                            compact = true,
                        )
                        if (selectedApkEntry != null) {
                            ToolbarAction(
                                icon = Icons.Filled.InstallMobile,
                                label = "安裝",
                                onClick = { onInstallApk(selectedApkEntry) },
                                tintColor = Cm2Colors.AccentTeal,
                                modifier = Modifier.weight(1f),
                                compact = true,
                            )
                        }
                        ToolbarAction(
                            icon = Icons.Filled.Delete,
                            label = "軟刪除",
                            onClick = { showDeleteConfirmDialog = true },
                            modifier = Modifier.weight(1f),
                            compact = true,
                        )
                        ToolbarAction(
                            icon = Icons.Filled.DeleteForever,
                            label = "直接刪除",
                            onClick = { showDirectDeleteConfirmDialog = true },
                            tintColor = Cm2Colors.DangerRed,
                            modifier = Modifier.weight(1f),
                            compact = true,
                        )
                    }
                } else if (clipboard != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        val modeLabel = if (clipboard.mode == ClipboardMode.COPY) "貼上" else "移動貼上"
                        ToolbarAction(
                            Icons.Filled.ContentPaste,
                            "$modeLabel(${clipboard.items.size})",
                            onClick = { showPasteConfirmDialog = true },
                        )
                        ToolbarAction(Icons.Filled.CreateNewFolder, "新增", onClick = { showNewFolderDialog = true })
                        ToolbarAction(Icons.Filled.Close, "取消剪貼", onClearClipboard)
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        ToolbarAction(
                            Icons.Filled.SelectAll,
                            "全選",
                            onClick = onSelectAll,
                            enabled = displayedEntries.isNotEmpty(),
                        )
                        ToolbarAction(Icons.Filled.CreateNewFolder, "新增", onClick = { showNewFolderDialog = true })
                        ToolbarAction(Icons.Filled.Search, "搜尋", onClick = { searchVisible = !searchVisible })
                        ToolbarAction(Icons.Filled.Refresh, "重新整理", onRefresh)
                        ToolbarAction(
                            if (isGridView) Icons.AutoMirrored.Filled.ViewList else Icons.Filled.GridView,
                            if (isGridView) "列表" else "圖示",
                            onToggleGridView,
                        )
                    }
                }
            }
        }
    }

    if (showNewFolderDialog) {
        var folderName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("新增資料夾") },
            text = {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    label = { Text("資料夾名稱") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (folderName.isNotBlank()) {
                            onCreateFolder(folderName)
                            showNewFolderDialog = false
                        }
                    },
                ) { Text("建立") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text("取消") }
            },
        )
    }

    renameTarget?.let { target ->
        var newName by remember(target.path) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("重新命名") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("新名稱") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newName.isNotBlank()) {
                            onRenameEntry(target, newName)
                            renameTarget = null
                        }
                    },
                ) { Text("確認") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("取消") }
            },
        )
    }

    if (showPasteConfirmDialog && clipboard != null) {
        AlertDialog(
            onDismissRequest = { showPasteConfirmDialog = false },
            title = { Text("貼上確認") },
            text = {
                Text(
                    "即將貼上 ${clipboard.items.size} 個項目至：\n" +
                        "${PathSanitizer.extractDisplayName(currentPath)}\n\n" +
                        "若遇到同名檔案，建議選擇「覆蓋（含自動快照）」。",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPasteConfirmDialog = false
                        onPasteHere(true)
                    },
                ) { Text("貼上並覆蓋") }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            showPasteConfirmDialog = false
                            onPasteHere(false)
                        },
                    ) { Text("跳過同名") }
                    TextButton(onClick = { showPasteConfirmDialog = false }) { Text("取消") }
                }
            },
        )
    }

    if (showDeleteConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            title = { Text("移至軟刪除回收筒？") },
            text = { Text("已選 ${selectedPaths.size} 個項目將移至安全回收筒（可於「紀錄與備份」分頁隨時還原）。") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirmDialog = false
                        onSoftDeleteSelected()
                    },
                ) { Text("移至回收筒") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) { Text("取消") }
            },
        )
    }

    if (showDirectDeleteConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDirectDeleteConfirmDialog = false },
            title = { Text("確認永久直接刪除？", fontWeight = FontWeight.Bold, color = Cm2Colors.DangerRed) },
            text = {
                Text("已選 ${selectedPaths.size} 個項目將從裝置永久刪除並立即釋放磁碟空間，無法從回收筒還原！")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDirectDeleteConfirmDialog = false
                        onDirectDeleteSelected()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Cm2Colors.DangerRed),
                ) { Text("永久刪除") }
            },
            dismissButton = {
                TextButton(onClick = { showDirectDeleteConfirmDialog = false }) { Text("取消") }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ExplorerGridItem(
    entry: FileEntry,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (selected) Cm2Colors.LightBlueSurface else Color.White,
        ),
        border = BorderStroke(if (selected) 1.5.dp else 0.5.dp, if (selected) Cm2Colors.PrimaryBlue else Color(0xFFE0E6ED)),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = if (entry.isDirectory) Icons.Filled.Folder else Icons.AutoMirrored.Filled.InsertDriveFile,
                contentDescription = null,
                tint = if (entry.isDirectory) Cm2Colors.FolderBlue else Color(0xFF78909C),
                modifier = Modifier.size(38.dp),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = entry.name,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ExplorerListItem(
    entry: FileEntry,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Surface(
        color = if (selected) Cm2Colors.LightBlueSurface else Color.White,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (entry.isDirectory) Icons.Filled.Folder else Icons.AutoMirrored.Filled.InsertDriveFile,
                contentDescription = null,
                tint = if (entry.isDirectory) Cm2Colors.FolderBlue else Color(0xFF78909C),
                modifier = Modifier.size(28.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (entry.isDirectory) {
                        formatEpochMs(entry.lastModifiedEpochMs)
                    } else {
                        "${formatBytes(entry.sizeBytes)} · ${formatEpochMs(entry.lastModifiedEpochMs)}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.Gray,
                )
            }
            Icon(
                imageVector = if (selected) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                contentDescription = null,
                tint = if (selected) Cm2Colors.PrimaryBlue else Color.LightGray,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun ToolbarAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tintColor: Color = Cm2Colors.PrimaryBlue,
    compact: Boolean = false,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = if (compact) 2.dp else 8.dp, vertical = 2.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (enabled) tintColor else Color.LightGray,
            modifier = Modifier.size(if (compact) 20.dp else 22.dp),
        )
        Text(
            text = label,
            fontSize = if (compact) 10.sp else 11.sp,
            color = if (enabled) {
                if (tintColor == Cm2Colors.DangerRed) Cm2Colors.DangerRed else Color.DarkGray
            } else {
                Color.LightGray
            },
            maxLines = 1,
            softWrap = false,
        )
    }
}
