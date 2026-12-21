package com.minlauncher.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minlauncher.app.model.BookFormat
import com.minlauncher.app.model.BookProgress
import com.minlauncher.app.model.ReaderPreferences
import com.minlauncher.app.reader.EpubBlock
import com.minlauncher.app.reader.EpubBookIndex
import com.minlauncher.app.reader.EpubChapter
import com.minlauncher.app.reader.PdfDocumentSession
import com.minlauncher.app.ui.theme.LocalMinPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.util.Locale

private val InvertColorMatrix = ColorMatrix(
    floatArrayOf(
        -1f, 0f, 0f, 0f, 255f,
        0f, -1f, 0f, 0f, 255f,
        0f, 0f, -1f, 0f, 255f,
        0f, 0f, 0f, 1f, 0f
    )
)

@Composable
fun ReaderScreen(
    loadState: ReaderLoadState,
    readerPrefs: ReaderPreferences,
    onPickBookFile: () -> Unit,
    onSelectRecentBook: (BookProgress) -> Unit,
    onRemoveRecentBook: (String) -> Unit,
    onUpdateBookPosition: (uriString: String, pageIndex: Int, scrollItemIndex: Int, scrollItemOffset: Int, totalPages: Int) -> Unit,
    onSetFontSize: (Int) -> Unit,
    onTogglePdfInvert: (Boolean) -> Unit,
    onPagerSwipeLockChanged: (Boolean) -> Unit
) {
    val palette = LocalMinPalette.current
    var showBooksSheet by remember { mutableStateOf(false) }
    var showChaptersSheet by remember { mutableStateOf(false) }
    var pdfZoomScale by remember { mutableFloatStateOf(1f) }
    var resetZoomTick by remember { mutableIntStateOf(0) }

    val activeBook = remember(readerPrefs) {
        readerPrefs.recentBooks.firstOrNull { it.uriString == readerPrefs.currentBookUri }
    }

    LaunchedEffect(loadState) {
        if (loadState !is ReaderLoadState.LoadedPdf) {
            pdfZoomScale = 1f
            onPagerSwipeLockChanged(false)
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = palette.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
        ) {
            ReaderTopBar(
                loadState = loadState,
                activeBook = activeBook,
                fontSizeSp = readerPrefs.fontSizeSp,
                pdfInvertInDark = readerPrefs.pdfInvertInDark,
                pdfZoomScale = pdfZoomScale,
                onOpenBooks = { showBooksSheet = true },
                onOpenChapters = { showChaptersSheet = true },
                onDecreaseFont = { onSetFontSize(readerPrefs.fontSizeSp - 1) },
                onIncreaseFont = { onSetFontSize(readerPrefs.fontSizeSp + 1) },
                onTogglePdfInvert = { onTogglePdfInvert(!readerPrefs.pdfInvertInDark) },
                onResetPdfZoom = { resetZoomTick += 1 }
            )

            HorizontalDivider(thickness = 1.dp, color = palette.divider)

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (loadState) {
                    ReaderLoadState.Empty -> {
                        EmptyReaderView(onPickBookFile = onPickBookFile)
                    }

                    is ReaderLoadState.Loading -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "Opening ${loadState.title}...",
                                color = palette.secondaryText,
                                fontSize = 14.sp
                            )
                        }
                    }

                    is ReaderLoadState.Error -> {
                        ErrorReaderView(
                            title = loadState.title,
                            message = loadState.message,
                            onPickBookFile = onPickBookFile,
                            onRemoveBook = { onRemoveRecentBook(loadState.uriString) }
                        )
                    }

                    is ReaderLoadState.LoadedEpub -> {
                        val currentProgress = activeBook ?: loadState.progress
                        EpubReaderBody(
                            uriString = currentProgress.uriString,
                            chapterIndex = loadState.chapterIndex,
                            totalChapters = loadState.index.chapters.size,
                            chapter = loadState.chapter,
                            isLoadingChapter = loadState.isLoadingChapter,
                            savedScrollItemIndex = if (currentProgress.pageIndex == loadState.chapterIndex) {
                                currentProgress.scrollItemIndex
                            } else {
                                0
                            },
                            savedScrollItemOffset = if (currentProgress.pageIndex == loadState.chapterIndex) {
                                currentProgress.scrollItemOffset
                            } else {
                                0
                            },
                            fontSizeSp = readerPrefs.fontSizeSp,
                            onUpdatePosition = { chapterIndex, itemIdx, itemOffset ->
                                onUpdateBookPosition(
                                    currentProgress.uriString,
                                    chapterIndex,
                                    itemIdx,
                                    itemOffset,
                                    loadState.index.chapters.size
                                )
                            }
                        )
                    }

                    is ReaderLoadState.LoadedPdf -> {
                        val currentProgress = activeBook ?: loadState.progress
                        PdfReaderBody(
                            uriString = currentProgress.uriString,
                            session = loadState.session,
                            initialPageIndex = currentProgress.pageIndex,
                            initialScrollOffset = currentProgress.scrollItemOffset,
                            invertColors = palette.isDark && readerPrefs.pdfInvertInDark,
                            resetZoomTick = resetZoomTick,
                            onZoomChanged = { scale ->
                                pdfZoomScale = scale
                                onPagerSwipeLockChanged(scale > 1.01f)
                            },
                            onUpdatePosition = { pageIdx, itemOffset ->
                                onUpdateBookPosition(
                                    currentProgress.uriString,
                                    pageIdx,
                                    pageIdx,
                                    itemOffset,
                                    loadState.session.pageCount
                                )
                            }
                        )
                    }
                }
            }
        }
    }

    if (showBooksSheet) {
        BooksLibrarySheet(
            recentBooks = readerPrefs.recentBooks,
            currentUri = readerPrefs.currentBookUri,
            onDismiss = { showBooksSheet = false },
            onPickNewFile = {
                showBooksSheet = false
                onPickBookFile()
            },
            onSelectBook = { book ->
                showBooksSheet = false
                onSelectRecentBook(book)
            },
            onRemoveBook = onRemoveRecentBook
        )
    }

    if (showChaptersSheet && loadState is ReaderLoadState.LoadedEpub) {
        val currentProgress = activeBook ?: loadState.progress
        ChapterPickerSheet(
            index = loadState.index,
            currentChapterIndex = loadState.chapterIndex,
            onDismiss = { showChaptersSheet = false },
            onSelectChapter = { idx ->
                showChaptersSheet = false
                onUpdateBookPosition(
                    currentProgress.uriString,
                    idx,
                    0,
                    0,
                    loadState.index.chapters.size
                )
            }
        )
    }
}

@Composable
private fun ReaderTopBar(
    loadState: ReaderLoadState,
    activeBook: BookProgress?,
    fontSizeSp: Int,
    pdfInvertInDark: Boolean,
    pdfZoomScale: Float,
    onOpenBooks: () -> Unit,
    onOpenChapters: () -> Unit,
    onDecreaseFont: () -> Unit,
    onIncreaseFont: () -> Unit,
    onTogglePdfInvert: () -> Unit,
    onResetPdfZoom: () -> Unit
) {
    val palette = LocalMinPalette.current

    val titleText = when (loadState) {
        is ReaderLoadState.LoadedEpub -> loadState.index.title
        is ReaderLoadState.LoadedPdf -> activeBook?.title ?: loadState.progress.title
        is ReaderLoadState.Loading -> loadState.title
        is ReaderLoadState.Error -> loadState.title
        ReaderLoadState.Empty -> "Reader"
    }

    val subtitleText = when (loadState) {
        is ReaderLoadState.LoadedEpub -> {
            val chIdx = loadState.chapterIndex.coerceIn(0, loadState.index.chapters.lastIndex)
            val chTitle = loadState.chapter?.title ?: loadState.index.chapters[chIdx].title
            "Ch ${chIdx + 1}/${loadState.index.chapters.size} · $chTitle"
        }
        is ReaderLoadState.LoadedPdf -> {
            val page = (activeBook?.pageIndex ?: 0).coerceIn(0, (loadState.session.pageCount - 1).coerceAtLeast(0))
            "Page ${page + 1} / ${loadState.session.pageCount}"
        }
        else -> null
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                text = titleText,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = palette.primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitleText != null) {
                Text(
                    text = subtitleText,
                    fontSize = 12.sp,
                    color = palette.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (loadState is ReaderLoadState.LoadedEpub) {
                Text(
                    text = "A-",
                    fontSize = 13.sp,
                    color = if (fontSizeSp > 12) palette.secondaryText else palette.mutedText,
                    modifier = Modifier.clickable(enabled = fontSizeSp > 12, onClick = onDecreaseFont)
                )
                Text(
                    text = "A+",
                    fontSize = 13.sp,
                    color = if (fontSizeSp < 28) palette.secondaryText else palette.mutedText,
                    modifier = Modifier.clickable(enabled = fontSizeSp < 28, onClick = onIncreaseFont)
                )
                Text(
                    text = "Ch",
                    fontSize = 13.sp,
                    color = palette.secondaryText,
                    modifier = Modifier.clickable(onClick = onOpenChapters)
                )
            } else if (loadState is ReaderLoadState.LoadedPdf) {
                if (pdfZoomScale > 1.01f) {
                    Text(
                        text = String.format(Locale.US, "[%.1fx]", pdfZoomScale),
                        fontSize = 13.sp,
                        color = palette.primaryText,
                        modifier = Modifier.clickable(onClick = onResetPdfZoom)
                    )
                }
                if (palette.isDark) {
                    Text(
                        text = if (pdfInvertInDark) "[Inv]" else "Inv",
                        fontSize = 13.sp,
                        color = if (pdfInvertInDark) palette.primaryText else palette.mutedText,
                        modifier = Modifier.clickable(onClick = onTogglePdfInvert)
                    )
                }
            }

            Text(
                text = "Books",
                fontSize = 13.sp,
                color = palette.primaryText,
                modifier = Modifier.clickable(onClick = onOpenBooks)
            )
        }
    }
}

@Composable
private fun EmptyReaderView(onPickBookFile: () -> Unit) {
    val palette = LocalMinPalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "No book open",
            fontSize = 16.sp,
            color = palette.secondaryText
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Pick a PDF or EPUB from your phone. Your page and scroll position save automatically.",
            fontSize = 13.sp,
            color = palette.mutedText
        )
        Spacer(modifier = Modifier.height(16.dp))
        TextButton(onClick = onPickBookFile) {
            Text("+ Open PDF or EPUB", color = palette.primaryText, fontSize = 15.sp)
        }
    }
}

@Composable
private fun ErrorReaderView(
    title: String,
    message: String,
    onPickBookFile: () -> Unit,
    onRemoveBook: () -> Unit
) {
    val palette = LocalMinPalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = "Couldn't open $title", fontSize = 16.sp, color = palette.primaryText)
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = message, fontSize = 13.sp, color = palette.mutedText)
        Spacer(modifier = Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(onClick = onPickBookFile) {
                Text("Open another book", color = palette.primaryText)
            }
            TextButton(onClick = onRemoveBook) {
                Text("Remove", color = palette.mutedText)
            }
        }
    }
}

@Composable
private fun EpubReaderBody(
    uriString: String,
    chapterIndex: Int,
    totalChapters: Int,
    chapter: EpubChapter?,
    isLoadingChapter: Boolean,
    savedScrollItemIndex: Int,
    savedScrollItemOffset: Int,
    fontSizeSp: Int,
    onUpdatePosition: (chapterIndex: Int, itemIndex: Int, itemOffset: Int) -> Unit
) {
    val palette = LocalMinPalette.current

    if (isLoadingChapter || chapter == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "Loading chapter ${chapterIndex + 1}...",
                color = palette.secondaryText,
                fontSize = 14.sp
            )
        }
        return
    }

    key(uriString, chapterIndex) {
        val listState = remember {
            LazyListState(
                firstVisibleItemIndex = savedScrollItemIndex.coerceIn(0, chapter.blocks.size),
                firstVisibleItemScrollOffset = savedScrollItemOffset.coerceAtLeast(0)
            )
        }

        LaunchedEffect(listState, uriString, chapterIndex) {
            snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
                .distinctUntilChanged()
                .drop(1)
                .collectLatest { (idx, offset) ->
                    delay(150)
                    onUpdatePosition(chapterIndex, idx, offset)
                }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            itemsIndexed(
                items = chapter.blocks,
                key = { index, _ -> "${chapterIndex}_$index" }
            ) { _, block ->
                when (block) {
                    is EpubBlock.Heading -> {
                        Text(
                            text = block.text,
                            fontSize = (fontSizeSp + 4).sp,
                            lineHeight = ((fontSizeSp + 4) * 1.35f).sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.primaryText,
                            modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                        )
                    }
                    is EpubBlock.Paragraph -> {
                        Text(
                            text = block.text,
                            fontSize = fontSizeSp.sp,
                            lineHeight = (fontSizeSp * 1.5f).sp,
                            color = palette.primaryText
                        )
                    }
                }
            }

            item(key = "${chapterIndex}_nav") {
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = palette.divider)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (chapterIndex > 0) {
                        TextButton(onClick = { onUpdatePosition(chapterIndex - 1, 0, 0) }) {
                            Text("← Prev chapter", color = palette.secondaryText)
                        }
                    } else {
                        Spacer(modifier = Modifier.height(1.dp))
                    }

                    if (chapterIndex < totalChapters - 1) {
                        TextButton(onClick = { onUpdatePosition(chapterIndex + 1, 0, 0) }) {
                            Text("Next chapter →", color = palette.primaryText)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfReaderBody(
    uriString: String,
    session: PdfDocumentSession,
    initialPageIndex: Int,
    initialScrollOffset: Int,
    invertColors: Boolean,
    resetZoomTick: Int,
    onZoomChanged: (Float) -> Unit,
    onUpdatePosition: (pageIndex: Int, itemOffset: Int) -> Unit
) {
    val palette = LocalMinPalette.current
    val coroutineScope = rememberCoroutineScope()
    val safeStartPage = initialPageIndex.coerceIn(0, (session.pageCount - 1).coerceAtLeast(0))

    var zoomScale by remember(uriString) { mutableFloatStateOf(1f) }
    var panOffsetX by remember(uriString) { mutableFloatStateOf(0f) }

    LaunchedEffect(zoomScale) {
        onZoomChanged(zoomScale)
    }

    LaunchedEffect(resetZoomTick) {
        if (resetZoomTick > 0) {
            zoomScale = 1f
            panOffsetX = 0f
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            onZoomChanged(1f)
        }
    }

    val listState = remember(uriString, session) {
        LazyListState(
            firstVisibleItemIndex = safeStartPage,
            firstVisibleItemScrollOffset = initialScrollOffset.coerceAtLeast(0)
        )
    }

    LaunchedEffect(listState, uriString, session) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .distinctUntilChanged()
            .drop(1)
            .collectLatest { (idx, offset) ->
                delay(150)
                onUpdatePosition(idx, offset)
            }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val containerWidthDp = maxWidth
        val containerWidthPx = with(density) { containerWidthDp.toPx() }.coerceAtLeast(480f)
        val pageWidthDp: Dp = containerWidthDp * zoomScale
        val renderWidthPx = if (zoomScale > 1.35f) {
            (containerWidthPx * 2f).toInt().coerceAtMost(2160)
        } else {
            containerWidthPx.toInt().coerceAtLeast(480)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(uriString, containerWidthPx) {
                    detectTapGestures(
                        onDoubleTap = { tapOffset ->
                            if (zoomScale > 1.01f) {
                                zoomScale = 1f
                                panOffsetX = 0f
                            } else {
                                val nextScale = 2.2f
                                val maxOffX = (containerWidthPx * (nextScale - 1f)) / 2f
                                zoomScale = nextScale
                                panOffsetX = ((containerWidthPx / 2f - tapOffset.x) * (nextScale - 1f))
                                    .coerceIn(-maxOffX, maxOffX)
                            }
                        }
                    )
                }
                .pointerInput(uriString, containerWidthPx) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.size >= 2) {
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                if (zoomChange != 1f || panChange.x != 0f || panChange.y != 0f) {
                                    val nextScale = (zoomScale * zoomChange).coerceIn(1f, 4f)
                                    val snappedScale = if (nextScale <= 1.02f) 1f else nextScale
                                    val maxOffX = (containerWidthPx * (snappedScale - 1f)) / 2f
                                    zoomScale = snappedScale
                                    panOffsetX = if (snappedScale == 1f) {
                                        0f
                                    } else {
                                        (panOffsetX + panChange.x).coerceIn(-maxOffX, maxOffX)
                                    }
                                    if (panChange.y != 0f) {
                                        coroutineScope.launch {
                                            listState.dispatchRawDelta(-panChange.y)
                                        }
                                    }
                                }
                                event.changes.forEach { it.consume() }
                            } else if (pressed.size == 1 && zoomScale > 1.01f) {
                                val deltaX = pressed[0].positionChange().x
                                if (deltaX != 0f) {
                                    val maxOffX = (containerWidthPx * (zoomScale - 1f)) / 2f
                                    panOffsetX = (panOffsetX + deltaX).coerceIn(-maxOffX, maxOffX)
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(session.pageCount, key = { it }) { pageIndex ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clipToBounds(),
                        contentAlignment = Alignment.Center
                    ) {
                        PdfPageItem(
                            session = session,
                            pageIndex = pageIndex,
                            targetWidthPx = renderWidthPx,
                            invertColors = invertColors,
                            placeholderBg = palette.surface,
                            placeholderTextColor = palette.mutedText,
                            modifier = Modifier
                                .requiredWidth(pageWidthDp)
                                .graphicsLayer { translationX = panOffsetX }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfPageItem(
    session: PdfDocumentSession,
    pageIndex: Int,
    targetWidthPx: Int,
    invertColors: Boolean,
    placeholderBg: androidx.compose.ui.graphics.Color,
    placeholderTextColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    var bitmap by remember(session, pageIndex) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(session, pageIndex, targetWidthPx) {
        val rendered = session.renderPage(pageIndex, targetWidthPx)
        if (rendered != null) {
            bitmap = rendered
        }
    }

    val bmp = bitmap
    if (bmp == null) {
        Box(
            modifier = modifier
                .aspectRatio(0.707f)
                .background(placeholderBg),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Page ${pageIndex + 1}",
                fontSize = 12.sp,
                color = placeholderTextColor
            )
        }
    } else {
        val aspect = bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = "Page ${pageIndex + 1}",
            contentScale = ContentScale.FillWidth,
            colorFilter = if (invertColors) ColorFilter.colorMatrix(InvertColorMatrix) else null,
            modifier = modifier.aspectRatio(aspect)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BooksLibrarySheet(
    recentBooks: List<BookProgress>,
    currentUri: String?,
    onDismiss: () -> Unit,
    onPickNewFile: () -> Unit,
    onSelectBook: (BookProgress) -> Unit,
    onRemoveBook: (String) -> Unit
) {
    val palette = LocalMinPalette.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        contentColor = palette.primaryText
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Books",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.primaryText
                )
                TextButton(onClick = onPickNewFile) {
                    Text("+ Open PDF / EPUB", color = palette.primaryText)
                }
            }

            if (recentBooks.isEmpty()) {
                Text(
                    text = "No recent books yet.",
                    fontSize = 13.sp,
                    color = palette.mutedText,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                ) {
                    items(recentBooks, key = { it.uriString }) { book ->
                        val isCurrent = book.uriString == currentUri
                        val posText = when (book.format) {
                            BookFormat.PDF -> if (book.totalPages > 0) "p. ${book.pageIndex + 1}/${book.totalPages}" else "PDF"
                            BookFormat.EPUB -> if (book.totalPages > 0) "Ch ${book.pageIndex + 1}/${book.totalPages}" else "EPUB"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectBook(book) }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isCurrent) "· ${book.title}" else book.title,
                                    fontSize = 15.sp,
                                    fontWeight = if (isCurrent) FontWeight.Medium else FontWeight.Normal,
                                    color = palette.primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${book.format.name} · $posText",
                                    fontSize = 12.sp,
                                    color = palette.mutedText
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Remove book",
                                tint = palette.mutedText,
                                modifier = Modifier
                                    .padding(start = 12.dp)
                                    .clickable { onRemoveBook(book.uriString) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChapterPickerSheet(
    index: EpubBookIndex,
    currentChapterIndex: Int,
    onDismiss: () -> Unit,
    onSelectChapter: (Int) -> Unit
) {
    val palette = LocalMinPalette.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        contentColor = palette.primaryText
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "Chapters",
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
                color = palette.primaryText
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
            ) {
                itemsIndexed(index.chapters) { idx, chapter ->
                    val active = idx == currentChapterIndex
                    Text(
                        text = "${idx + 1}. ${chapter.title}",
                        fontSize = 14.sp,
                        fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                        color = if (active) palette.primaryText else palette.secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectChapter(idx) }
                            .padding(vertical = 10.dp)
                    )
                }
            }
        }
    }
}
