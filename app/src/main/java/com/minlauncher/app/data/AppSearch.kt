package com.minlauncher.app.data

import com.minlauncher.app.model.AppEntry
import java.util.Locale

/**
 * Ranks installed apps using exact prefix, word-boundary acronyms, common abbreviations, and fuzzy subsequences.
 */
object AppSearch {

    private val COMMON_ALIASES: Map<String, List<String>> = mapOf(
        "ig" to listOf("instagram"),
        "fb" to listOf("facebook"),
        "yt" to listOf("youtube"),
        "wa" to listOf("whatsapp"),
        "tg" to listOf("telegram"),
        "tt" to listOf("tiktok"),
        "sc" to listOf("snapchat"),
        "dc" to listOf("discord"),
        "gh" to listOf("github"),
        "gm" to listOf("gmail")
    )

    fun filterAndRank(
        allApps: List<AppEntry>,
        hiddenApps: Set<String>,
        query: String
    ): List<AppEntry> {
        val visible = allApps.filterNot { it.componentKey in hiddenApps }
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return visible

        return visible
            .mapNotNull { app ->
                scoreMatch(app.label, trimmed)?.let { score -> app to score }
            }
            .sortedWith(
                compareByDescending<Pair<AppEntry, Int>> { it.second }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.first.label }
            )
            .map { it.first }
    }

    fun scoreMatch(label: String, query: String): Int? {
        val rawQuery = query.trim().lowercase(Locale.US)
        if (rawQuery.isEmpty()) return 0

        val text = label.trim()
        if (text.isEmpty()) return null
        val lower = text.lowercase(Locale.US)

        val directScore = scoreDirect(lower, rawQuery)
        val aliasScore = scoreAlias(lower, rawQuery)
        val compactQuery = rawQuery.filterNot { it.isWhitespace() }
        val fuzzyScore = if (compactQuery.isNotEmpty()) {
            scoreFuzzySubsequence(text, lower, compactQuery)
        } else {
            null
        }

        return listOfNotNull(directScore, aliasScore, fuzzyScore).maxOrNull()
    }

    private fun scoreDirect(lower: String, query: String): Int? {
        if (lower == query) return 10_000
        if (lower.startsWith(query)) return 8_000 - lower.length

        val wordMatchIdx = findWordStartMatch(lower, query)
        if (wordMatchIdx != null) {
            return 6_500 - wordMatchIdx * 20 - lower.length
        }

        val substringIdx = lower.indexOf(query)
        if (substringIdx >= 0) {
            return 5_000 - substringIdx * 10 - lower.length
        }
        return null
    }

    private fun findWordStartMatch(lower: String, query: String): Int? {
        var idx = 0
        while (idx < lower.length) {
            val isWordStart = idx == 0 || !lower[idx - 1].isLetterOrDigit()
            if (isWordStart && lower.startsWith(query, startIndex = idx)) {
                return idx
            }
            idx++
        }
        return null
    }

    private fun scoreAlias(lower: String, query: String): Int? {
        val targets = COMMON_ALIASES[query] ?: return null
        var best: Int? = null
        for (target in targets) {
            val score = when {
                lower == target -> 9_000
                lower.startsWith(target) -> 8_500 - lower.length
                lower.contains(target) -> 7_200 - lower.length
                else -> null
            }
            if (score != null && (best == null || score > best)) {
                best = score
            }
        }
        return best
    }

    private fun scoreFuzzySubsequence(text: String, lower: String, query: String): Int? {
        if (query.length > lower.length) return null

        // Quick rejection before allocating DP state.
        var qiCheck = 0
        for (ti in lower.indices) {
            if (lower[ti] == query[qiCheck]) {
                qiCheck++
                if (qiCheck == query.length) break
            }
        }
        if (qiCheck < query.length) return null

        val boundaries = BooleanArray(text.length) { i ->
            i == 0 || !text[i - 1].isLetterOrDigit() ||
                (text[i].isUpperCase() && text[i - 1].isLowerCase())
        }

        val n = lower.length
        val m = query.length
        val negInf = Int.MIN_VALUE / 4

        var prevScores = IntArray(n) { negInf }
        var prevAllBoundary = BooleanArray(n) { false }

        for (ti in 0 until n) {
            if (lower[ti] == query[0]) {
                val startBonus = if (ti == 0) 45 else 0
                val boundaryBonus = if (boundaries[ti]) 35 else 0
                prevScores[ti] = startBonus + boundaryBonus - ti * 2
                prevAllBoundary[ti] = boundaries[ti]
            }
        }

        for (qi in 1 until m) {
            val currScores = IntArray(n) { negInf }
            val currAllBoundary = BooleanArray(n) { false }
            val targetChar = query[qi]

            for (ti in qi until n) {
                if (lower[ti] != targetChar) continue
                var bestForTi = negInf
                var bestBoundaryChain = false

                for (prevTi in (qi - 1) until ti) {
                    val prevScore = prevScores[prevTi]
                    if (prevScore <= negInf / 2) continue

                    val gap = ti - prevTi - 1
                    val consecutiveOrGap = if (gap == 0) 30 else -gap * 2
                    val boundaryBonus = if (boundaries[ti]) 35 else 0
                    val candidate = prevScore + consecutiveOrGap + boundaryBonus
                    val candidateBoundaryChain = prevAllBoundary[prevTi] && boundaries[ti]

                    if (candidate > bestForTi ||
                        (candidate == bestForTi && candidateBoundaryChain && !bestBoundaryChain)
                    ) {
                        bestForTi = candidate
                        bestBoundaryChain = candidateBoundaryChain
                    }
                }

                currScores[ti] = bestForTi
                currAllBoundary[ti] = bestBoundaryChain
            }

            prevScores = currScores
            prevAllBoundary = currAllBoundary
        }

        var bestOverall = negInf
        for (ti in (m - 1) until n) {
            val base = prevScores[ti]
            if (base <= negInf / 2) continue
            val acronymBonus = if (m >= 2 && prevAllBoundary[ti]) 500 else 0
            val total = base + acronymBonus - text.length
            if (total > bestOverall) {
                bestOverall = total
            }
        }

        return if (bestOverall <= negInf / 2) null else bestOverall
    }
}
