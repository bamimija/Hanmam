package com.example.hanmamtest

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.NestedScrollView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.View

// ─────────────────────────────────────────────────────────────
// 키워드 필터 — 키워드를 여러 개 골라서 가게 거르기 (글자 없이 키워드만으로도, 글자 검색 결과를 좁힐 때도)
//
//  · 검색 첫 화면: 인기 검색 키워드 칩을 누르면 그 키워드 하나만 고른 상태로 바로 결과,
//    [키워드 고르기] 를 누르면 아래 필터 화면에서 여러 개 골라서 결과.
//  · 검색 결과 위 칩 줄의 [필터] 를 누르면 아래에서 필터 화면이 올라온다. (지도 화면 검색창의 필터 아이콘도 같은 화면)
//    분류(모양, 스타일, 캐릭터 …)마다 가게 태그에 실제로 있는 키워드를 칩으로 보여주고 여러 개 고른다.
//  · 같은 분류 안에서는 "하나라도" (도시락 또는 컵), 다른 분류끼리는 "모두" (도시락·컵 중 하나 + 귀여운).
//  · 검색창에 글자가 있으면 그 글자 검색 결과 안에서 거른다.
//  · 가게 목록(StoreRepository.stores)은 이미 폰에 다 받아져 있어서 파이어베이스 쿼리 없이 폰 안에서 거른다.
//  · 고른 키워드는 [필터] 옆에 "도시락 ✕" 칩으로 남고, 누르면 그 키워드만 빠진다. (칩 모양은 SearchCards.kt 의 SearchChips)
//  · SearchActivity 에서 쓰는 곳: openFilterSheet / onFilterChanged / renderResultChips / renderResults
// ─────────────────────────────────────────────────────────────

class KeywordFilter {

    // 필터 분류: 화면에 보이는 이름 + 가게에서 그 분류의 태그를 꺼내는 방법
    class Category(val key: String, val label: String, val tags: (CakeStore) -> List<String>)

    // 필터 화면의 한 덩어리: 분류 + 그 분류에 있는 키워드들 (가게가 많은 순)
    class Section(val category: Category, val options: List<String>)

    // 키워드 하나와 그 키워드가 있는 가게 수 (인기 검색 키워드 · 결과 위 키워드 칩에서 씀)
    class KeywordCount(val key: String, val value: String, val stores: Int)

    companion object {
        val CATEGORIES = listOf(
            Category("cakeTypes", "케이크 종류") { it.cakeTypes },
            Category("shapes", "모양") { it.shapes },
            Category("styles", "스타일") { it.styles },
            Category("characters", "캐릭터") { it.characters },
            Category("concepts", "컨셉") { it.concepts },
            Category("decorations", "데코") { it.decorations },
            Category("objects", "오브젝트") { it.objects },
            Category("anniversaries", "기념일") { it.anniversaries },
            Category("targets", "대상") { it.targets },
            Category("seasons", "시즌") { it.seasons },
            Category("tastes", "맛") { it.tastes },
            Category("particulars", "특이사항") { it.particularKeywords() }
        )

        // "레터링(문구만)" → "레터링" (자동완성 키워드와 같은 방식으로 괄호 설명을 뗀다)
        fun clean(tag: String): String = tag.substringBefore("(").substringBefore("（").trim()

        // 가게들이 가진 키워드를 가게가 많은 순으로 센다.
        // 같은 키워드가 여러 분류에 있으면 가게가 더 많은 분류 하나로 친다. skipKeys = 빼고 셀 분류
        fun countKeywords(stores: List<CakeStore>, skipKeys: Set<String> = emptySet()): List<KeywordCount> {
            val best = HashMap<String, KeywordCount>()
            for (category in CATEGORIES) {
                if (category.key in skipKeys) continue
                val counts = HashMap<String, Int>()
                for (store in stores) {
                    for (tag in category.tags(store).map { clean(it) }.filter { CakeStore.isRealTag(it) }.distinct()) {
                        counts[tag] = (counts[tag] ?: 0) + 1
                    }
                }
                for ((value, n) in counts) {
                    val old = best[value]
                    if (old == null || n > old.stores) best[value] = KeywordCount(category.key, value, n)
                }
            }
            return best.values.sortedWith(compareByDescending<KeywordCount> { it.stores }.thenBy { it.value })
        }
    }

    // 고른 키워드: 분류 key → 키워드들 (고른 순서 유지)
    private val selected = LinkedHashMap<String, LinkedHashSet<String>>()

    val size: Int get() = selected.values.sumOf { it.size }

    fun isEmpty(): Boolean = size == 0

    // 필터 화면에서 고치는 동안 쓸 복사본 (적용을 눌러야 진짜로 바뀐다)
    fun snapshot(): Map<String, Set<String>> = selected.mapValues { LinkedHashSet(it.value) }

    fun replaceWith(newSelection: Map<String, Set<String>>) {
        selected.clear()
        for ((key, values) in newSelection) {
            if (values.isNotEmpty()) selected[key] = LinkedHashSet(values)
        }
    }

    fun clear() {
        selected.clear()
    }

    // 키워드 하나 더 고르기 (인기 검색 키워드 · 결과 위 키워드 칩)
    fun add(categoryKey: String, value: String) {
        selected.getOrPut(categoryKey) { LinkedHashSet() }.add(value)
    }

    fun remove(categoryKey: String, value: String) {
        val set = selected[categoryKey] ?: return
        set.remove(value)
        if (set.isEmpty()) selected.remove(categoryKey)
    }

    // 고른 키워드 목록 (분류 key, 키워드) — 검색창 아래 칩으로 보여줄 때
    fun selectedPairs(): List<Pair<String, String>> =
        selected.flatMap { (key, values) -> values.map { key to it } }

    // 가게가 조건을 만족하는지 (같은 분류는 하나라도, 다른 분류끼리는 모두)
    fun matches(store: CakeStore, selection: Map<String, Set<String>> = selected): Boolean {
        for ((key, values) in selection) {
            if (values.isEmpty()) continue
            val category = CATEGORIES.firstOrNull { it.key == key } ?: continue
            val tags = category.tags(store).map { clean(it) }
            if (values.none { it in tags }) return false
        }
        return true
    }

    // 필터 화면에 보여줄 분류별 키워드 (가게 태그에 실제로 있는 것만, 그 키워드를 가진 가게가 많은 순)
    fun sections(stores: List<CakeStore>): List<Section> = CATEGORIES.mapNotNull { category ->
        val counts = HashMap<String, Int>()
        for (store in stores) {
            for (tag in category.tags(store).map { clean(it) }.filter { CakeStore.isRealTag(it) }.distinct()) {
                counts[tag] = (counts[tag] ?: 0) + 1
            }
        }
        val options = counts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key }
        if (options.isEmpty()) null else Section(category, options)
    }
}

// 아래에서 올라오는 필터 화면
//  · 칩을 누를 때마다 맨 아래 버튼에 "N곳 보기" 가 바로 바뀐다
//  · [N곳 보기] 를 눌러야 적용, 그냥 내리면 고친 게 취소된다
//  · 모양은 사진 고르기 창(sheet_photo_source.xml)과 맞춘다: 흰 바탕 + 위쪽 둥근 모서리 + 손잡이 + 분홍 버튼
class KeywordFilterSheet(
    private val activity: AppCompatActivity,
    private val filter: KeywordFilter,
    private val stores: List<CakeStore>,
    private val baseMatch: (CakeStore) -> Boolean,   // 검색창 글자 조건 (글자가 없으면 전부 true)
    private val onApply: () -> Unit
) {
    private val density = activity.resources.displayMetrics.density
    private fun px(dp: Int): Int = (dp * density).toInt()

    // 둥근 바탕 (손잡이 · 초기화 · [N곳 보기] 버튼)
    private fun rounded(fill: Int, radiusDp: Int, stroke: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = px(radiusDp).toFloat()
            setColor(fill)
            if (stroke != null) setStroke(px(1), stroke)
        }

    // 필터 칩: 검색 화면 칩과 같은 알약 모양.
    // 고르면 연한 분홍 바탕 + 분홍 테두리·글씨, 안 고르면 흰 바탕 + 회색 테두리.
    // 체크 아이콘은 뺀다 (고를 때마다 칩 너비가 바뀌어서 줄이 밀리지 않게)
    private fun styleChip(chip: Chip) {
        val checked = intArrayOf(android.R.attr.state_checked)
        fun colors(on: Int, off: Int) = ColorStateList(arrayOf(checked, intArrayOf()), intArrayOf(on, off))
        chip.chipBackgroundColor = colors(SearchColors.PINK_LIGHT, Color.WHITE)
        chip.chipStrokeColor = colors(SearchColors.PINK, SearchColors.LINE)
        chip.chipStrokeWidth = px(1).toFloat()
        chip.setTextColor(colors(SearchColors.PINK_TEXT, SearchColors.INK))
        chip.rippleColor = ColorStateList.valueOf(Color.parseColor("#33EC6F86"))
        chip.shapeAppearanceModel = chip.shapeAppearanceModel.withCornerSize(px(17).toFloat())
        chip.chipMinHeight = px(34).toFloat()
        chip.chipStartPadding = px(6).toFloat()
        chip.chipEndPadding = px(6).toFloat()
        chip.isCheckedIconVisible = false
        chip.setEnsureMinTouchTargetSize(false)
    }

    fun show() {
        if (stores.isEmpty()) {
            Toast.makeText(activity, "가게 정보를 불러오는 중이에요. 잠시 후 다시 눌러주세요", Toast.LENGTH_SHORT).show()
            return
        }

        // 고치는 동안 쓸 복사본
        val draft = LinkedHashMap<String, LinkedHashSet<String>>()
        for ((key, values) in filter.snapshot()) draft[key] = LinkedHashSet(values)

        val dialog = BottomSheetDialog(activity)
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_sheet_top)
            setPadding(px(20), px(12), px(20), px(20))
        }

        // 맨 위 손잡이
        val handle = View(activity).apply {
            background = rounded(Color.parseColor("#E0E0E0"), 2)
            layoutParams = LinearLayout.LayoutParams(px(36), px(4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            }
        }

        // 제목 + 초기화
        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = px(14) }
        }
        val title = TextView(activity).apply {
            text = "키워드 필터"
            textSize = 18f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(SearchColors.INK)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnReset = TextView(activity).apply {
            text = "초기화"
            textSize = 13f
            setTextColor(SearchColors.SUB)
            background = rounded(Color.WHITE, 16, SearchColors.LINE)
            setPadding(px(12), px(6), px(12), px(6))
        }
        header.addView(title)
        header.addView(btnReset)

        val hint = TextView(activity).apply {
            text = "같은 분류는 하나라도, 다른 분류끼리는 모두 맞는 가게를 보여줘요"
            textSize = 13f
            setTextColor(SearchColors.SUB)
            setPadding(0, px(6), 0, px(4))
        }

        // 가운데: 분류별 칩 (스크롤)
        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, px(12))
        }
        val allChips = mutableListOf<Chip>()

        // [N곳 보기] 버튼: 앱의 다른 분홍 버튼과 같은 모양 (못 누를 때는 연한 분홍)
        val btnApply = TextView(activity).apply {
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_enabled), rounded(SearchColors.PINK, 26))
                addState(intArrayOf(), rounded(Color.parseColor("#F3C3CD"), 26))
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                px(52)
            ).apply { topMargin = px(12) }
        }

        fun refreshCount() {
            val n = stores.count { baseMatch(it) && filter.matches(it, draft) }
            btnApply.text = if (n > 0) "${n}곳 보기" else "조건에 맞는 가게가 없어요"
            btnApply.isEnabled = n > 0
        }

        for (section in filter.sections(stores)) {
            val key = section.category.key
            content.addView(TextView(activity).apply {
                text = section.category.label
                textSize = 15f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(SearchColors.INK)
                setPadding(0, px(18), 0, px(10))
            })
            val group = ChipGroup(activity).apply {
                chipSpacingHorizontal = px(8)
                chipSpacingVertical = px(8)
            }
            for (option in section.options) {
                val chip = LayoutInflater.from(activity)
                    .inflate(R.layout.item_filter_chip, group, false) as Chip
                chip.text = option
                styleChip(chip)
                chip.isChecked = draft[key]?.contains(option) == true
                chip.setOnCheckedChangeListener { _, checked ->
                    val set = draft.getOrPut(key) { LinkedHashSet() }
                    if (checked) set.add(option) else set.remove(option)
                    if (set.isEmpty()) draft.remove(key)
                    refreshCount()
                }
                group.addView(chip)
                allChips.add(chip)
            }
            content.addView(group)
        }

        val scroll = NestedScrollView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (activity.resources.displayMetrics.heightPixels * 0.6f).toInt()
            )
            isVerticalScrollBarEnabled = false
            addView(content)
        }

        // 칩 목록과 버튼 사이 얇은 줄
        val divider = View(activity).apply {
            setBackgroundColor(Color.parseColor("#F2F2F2"))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(1))
        }

        btnReset.setOnClickListener {
            for (chip in allChips) chip.isChecked = false   // 칩 리스너가 복사본에서도 지운다
            draft.clear()
            refreshCount()
        }

        btnApply.setOnClickListener {
            filter.replaceWith(draft)
            dialog.dismiss()
            onApply()
        }

        root.addView(handle)
        root.addView(header)
        root.addView(hint)
        root.addView(scroll)
        root.addView(divider)
        root.addView(btnApply)
        refreshCount()

        dialog.setContentView(root)
        // 머티리얼3 기본 시트 바탕색이 비치지 않게 흰색으로 맞춘다
        (root.parent as? View)?.backgroundTintList = ColorStateList.valueOf(Color.WHITE)
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        dialog.behavior.skipCollapsed = true
        dialog.show()
    }
}

