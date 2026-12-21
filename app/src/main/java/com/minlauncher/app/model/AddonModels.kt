package com.minlauncher.app.model

import kotlinx.serialization.Serializable

@Serializable
enum class AddonId {
    READER
}

@Serializable
enum class SwipeSide {
    LEFT,
    RIGHT
}

@Serializable
data class InstalledAddon(
    val id: AddonId,
    val side: SwipeSide
)

data class AddonDescriptor(
    val id: AddonId,
    val title: String,
    val description: String
)

object AddonCatalog {
    val all: List<AddonDescriptor> = listOf(
        AddonDescriptor(
            id = AddonId.READER,
            title = "Book Reader",
            description = "Open PDF and EPUB books directly on a swipe page and resume where you left off."
        )
    )
}

@Serializable
enum class BookFormat {
    PDF,
    EPUB
}

@Serializable
data class BookProgress(
    val uriString: String,
    val title: String,
    val format: BookFormat,
    val pageIndex: Int = 0,
    val scrollItemIndex: Int = 0,
    val scrollItemOffset: Int = 0,
    val totalPages: Int = 0,
    val lastOpenedAt: Long = 0L
)

@Serializable
data class ReaderPreferences(
    val currentBookUri: String? = null,
    val recentBooks: List<BookProgress> = emptyList(),
    val fontSizeSp: Int = 17,
    val pdfInvertInDark: Boolean = true
)

sealed interface LauncherPage {
    data object Home : LauncherPage
    data class Addon(val addon: InstalledAddon) : LauncherPage
}

data class ResolvedPagerLayout(
    val pages: List<LauncherPage>,
    val homeIndex: Int
)

fun resolveLauncherPages(installedAddons: List<InstalledAddon>): ResolvedPagerLayout {
    val left = installedAddons.firstOrNull { it.side == SwipeSide.LEFT }
    val right = installedAddons.firstOrNull { it.side == SwipeSide.RIGHT }
    val pages = buildList {
        if (left != null) add(LauncherPage.Addon(left))
        add(LauncherPage.Home)
        if (right != null) add(LauncherPage.Addon(right))
    }
    val homeIndex = if (left != null) 1 else 0
    return ResolvedPagerLayout(pages = pages, homeIndex = homeIndex)
}
