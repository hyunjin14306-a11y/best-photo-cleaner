package com.bestphoto.cleaner.data

/**
 * 📦 v1.8.1 '빠진 사진' 그리드·배지 레이아웃 규칙 (순수 Kotlin · 자가 점검 가능).
 *
 * v1.8.0의 화면 깨짐 원인:
 *  1) `LazyVerticalGrid(GridCells.Fixed(3))` 안에 `items(shown.chunked(3))`로 3장 `Row`를 또 넣어
 *     3×3 = 9열이 되고, 타일이 ~33dp로 쪼그라들었다.
 *  2) 그 33dp 타일 안에 `softWrap=false` 배지(사유·선택·용량·포함, 9sp + 패딩 + 999dp 둥근 모서리)를
 *     Box로 겹쳐 놓아 배지가 타일보다 커져 사진 중앙을 회색 원형 블롭으로 덮었다.
 *
 * v1.8.1 규칙: 그리드는 단일 단계(사진 1장 = 그리드 아이템 1개), 열 수는 2/3/4(기본 3)만 허용,
 * 체크 배지는 우상단 24dp 원, 사진 위 정보는 하단 얇은 캡션(용량·사유 아이콘)만 —
 * 사진 면적의 85% 이상이 깨끗하게 보여야 한다.
 */
object MissingGridRules {
    /** 보기 전환 칩으로 고를 수 있는 열 수 (기본 3열) */
    val COLUMN_OPTIONS = listOf(2, 3, 4)
    const val DEFAULT_COLUMNS = 3

    /** 그리드 좌우 여백·타일 간격(홈 화면 기준) */
    const val GRID_H_PADDING_DP = 10f
    const val GRID_GAP_DP = 5f

    /** 우상단 체크 배지 원의 지름(20~24dp 범위) — 터치 영역은 34dp이지만 보이는 원은 24dp */
    const val CHECK_BADGE_DP = 24f
    /** 하단 얇은 캡션 바의 고정dp 높이(글꼴 배율과 무관하게 dp로 고정) */
    const val CAPTION_HEIGHT_DP = 13f

    /** 사진이 깨끗하게 남아 있어야 하는 최소 면적 비율(배지·캡션이 덮는 면적 ≤ 15%) */
    const val MIN_PHOTO_VISIBLE_RATIO = 0.85f

    fun normalizeColumns(columns: Int): Int =
        if (columns in COLUMN_OPTIONS) columns else DEFAULT_COLUMNS

    /** 한 타일의 한 변(dp). 예: 393dp 화면 · 3열 → (393-20-10)/3 ≈ 121dp */
    fun tileSizeDp(
        screenWidthDp: Float,
        columns: Int,
        hPadDp: Float = GRID_H_PADDING_DP,
        gapDp: Float = GRID_GAP_DP
    ): Float {
        val c = normalizeColumns(columns)
        return ((screenWidthDp - hPadDp * 2f - gapDp * (c - 1)) / c).coerceAtLeast(0f)
    }

    /** 하단 캡션 바의 최대 너비 추정(dp) — 큰 글꼴 배율에서도 dp 고정 글자라 타일보다 커지지 않는다 */
    fun captionWidthDp(columns: Int): Float = when (normalizeColumns(columns)) {
        2 -> 62f
        3 -> 56f
        else -> 52f
    }

    /** 체크 배지(원) + 하단 캡션이 타일에서 덮는 면적 비율 */
    fun overlayCoverageRatio(tileDp: Float, columns: Int): Float {
        val tile = tileDp.coerceAtLeast(1f)
        val r = CHECK_BADGE_DP / 2f
        val badgeArea = Math.PI.toFloat() * r * r
        val captionArea = captionWidthDp(columns) * CAPTION_HEIGHT_DP
        return ((badgeArea + captionArea) / (tile * tile)).coerceIn(0f, 1f)
    }

    /** 사진이 보이는 면적 비율 (1.0 = 100%) */
    fun photoVisibleRatio(tileDp: Float, columns: Int): Float = 1f - overlayCoverageRatio(tileDp, columns)

    fun isPhotoMostlyVisible(tileDp: Float, columns: Int): Boolean =
        photoVisibleRatio(tileDp, columns) >= MIN_PHOTO_VISIBLE_RATIO

    /** 1,753 처럼 천 단위 쉼표 — 큰 글꼴에서도 요약이 잘리지 않도록 전체 문구를 보여 줄 때 쓴다 */
    fun formatCount(n: Int): String = String.format(java.util.Locale.US, "%,d", n)

    /** 헤더·요약 문구 예: "보이는 1,753장 · 5.83 GB" */
    fun visibleSummary(count: Int, bytesLabel: String): String =
        "보이는 ${formatCount(count)}장 · $bytesLabel"

    /** v1.8.0처럼 3열 그리드 안에 3장 Row를 또 넣으면 몇 열이 되는지(회귀 방지용 계산) */
    fun nestedColumns(gridColumns: Int, rowTiles: Int): Int =
        normalizeColumns(gridColumns) * rowTiles.coerceAtLeast(1)

    /** 큰 글꼴 배율에서 상단 앱바를 두 줄로 나눌 기준(1.15배 이상이면 제목이 '베스트 ...'로 잘리던 문제) */
    const val TOP_BAR_STACK_FONT_SCALE = 1.15f

    fun shouldStackTopBar(fontScale: Float): Boolean = fontScale >= TOP_BAR_STACK_FONT_SCALE

    // ── 📸 전체 화면 뷰어 상태 계산 ───────────────────────────────────────

    /** 뷰어를 시작할 사진의 페이지(없으면 0) */
    fun viewerStartIndex(ids: List<Long>, photoId: Long): Int =
        ids.indexOf(photoId).let { if (it < 0) 0 else it }

    /** 뷰어 상단 카운터 예: "3 / 1,753" */
    fun viewerCounter(page: Int, total: Int): String =
        "${(page + 1).coerceAtLeast(1)} / ${formatCount(total)}"

    fun canViewerPrev(page: Int): Boolean = page > 0

    fun canViewerNext(page: Int, total: Int): Boolean = page in 0 until (total - 1)

    /** 사유 필터로 목록이 줄어 현재 페이지가 범위를 넘었을 때 이동할 페이지 */
    fun clampViewerPage(page: Int, total: Int): Int = when {
        total <= 0 -> 0
        page > total - 1 -> total - 1
        page < 0 -> 0
        else -> page
    }
}
