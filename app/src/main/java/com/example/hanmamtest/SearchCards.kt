package com.example.hanmamtest

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Locale

// ─────────────────────────────────────────────────────────────
// 검색 화면에서 같이 쓰는 것들 (SearchActivity · PhotoSearch 결과 카드)
//  · SearchColors    : 검색 화면 색 (지도·상세 화면과 같은 분홍)
//  · StoreArea       : 주소 → 동네 이름 ("성수동", 확실하지 않으면 "성동구"까지)
//  · StoreRatings    : 앱 리뷰 평균 별점 (리뷰가 있는 가게만 카드에 보여줌)
//  · Bookmarks       : 북마크 저장 / 해제 (상세 화면·지도 바텀시트와 같은 저장소)
//  · SearchChips     : 최근 검색어 · 인기 검색 키워드 · 연관 검색어 · 필터 · #태그 칩
//  · StoreCardHolder : 가게 카드 한 장 (item_search_result.xml). 누르면 상세 화면
// ─────────────────────────────────────────────────────────────

object SearchColors {
    val PINK = Color.parseColor("#EC6F86")        // 버튼·강조 (지도·상세 화면과 같은 분홍)
    val PINK_TEXT = Color.parseColor("#E8566F")   // #태그 글씨
    val PINK_LIGHT = Color.parseColor("#FDE9ED")  // #태그 · 고른 필터 바탕
    val INK = Color.parseColor("#1A1A1A")
    val SUB = Color.parseColor("#8C8C8C")
    val LINE = Color.parseColor("#D9D9D9")
    val BAR = Color.parseColor("#C4C4C4")
    val STAR = Color.parseColor("#F5A623")
}

// 내 위치에서의 거리: 1km 미만은 "320m", 이상은 "1.1km"
fun formatDistance(meter: Float): String =
    if (meter < 1000f) "${meter.toInt()}m" else String.format(Locale.US, "%.1fkm", meter / 1000f)

// 주소 → 동네 이름
//  "서울 성동구 성수동2가 289-5"            → "성수동"  (구 바로 다음 칸이 ○○동)
//  "서울 성동구 아차산로 17 (성수동1가)"     → "성수동"  (도로명 주소 뒤 괄호)
//  "서울 성동구 성수이로 7길 20"            → "성동구"  (동을 확실히 못 찾으면 구까지)
//  "경기 하남시 미사동 ..."                → "미사동"  (구가 없는 시)
object StoreArea {
    private val DONG = Regex("^[가-힣]+\\d*동(\\d+가)?$")   // 성수동, 성수동2가, 역삼1동 ("101동" 같은 건물 동은 안 맞음)
    private val ADMIN = Regex("^[가-힣]+(시|군|구)$")       // 서울특별시, 성남시, 양평군, 성동구

    fun of(address: String): String {
        val text = address.trim()
        if (text.isEmpty()) return ""

        // 시·구·동은 주소 앞쪽에만 있으니 앞의 네 칸만 본다 (뒤쪽 "3번 출구" 같은 글자를 구로 잘못 읽지 않게)
        val words = text.split(Regex("[\\s,]+")).map { it.trim('(', ')') }.filter { it.isNotEmpty() }.take(4)
        var gu = ""
        var siGun = ""
        for ((i, w) in words.withIndex()) {
            if (!ADMIN.matches(w)) continue
            if (w.endsWith("구")) gu = w else if (gu.isEmpty()) siGun = w
            val next = words.getOrNull(i + 1) ?: continue
            if (DONG.matches(next)) return clean(next)
        }

        // 도로명 주소 뒤 괄호 안 참고항목 "(성수동1가, ○○빌딩)"
        for (m in Regex("\\(([^)]*)\\)").findAll(text)) {
            val dong = m.groupValues[1].split(Regex("[\\s,]+")).firstOrNull { DONG.matches(it) }
            if (dong != null) return clean(dong)
        }
        return gu.ifEmpty { siGun }
    }

    // "성수동2가" → "성수동", "역삼1동" → "역삼동"
    private fun clean(dong: String): String =
        dong.replace(Regex("\\d+가$"), "").replace(Regex("\\d+동$"), "동")
}

// 앱 리뷰 평균 별점. 리뷰가 하나도 없는 가게는 null (카드에서 별점 줄을 숨긴다).
// 리뷰는 팀원이 만든 Firestore "reviews" 컬렉션을 그대로 읽기만 한다 (상세 화면과 같은 계산: 평균 · 개수).
object StoreRatings {
    private var summary: Map<String, Pair<Double, Int>> = emptyMap()
    private var loading = false

    fun get(storeName: String): Pair<Double, Int>? = summary[storeName]

    // 검색 화면이 보일 때마다 한 번씩 새로 받는다 (상세에서 리뷰를 쓰고 돌아와도 맞게)
    fun load(onDone: () -> Unit) {
        if (loading) return
        loading = true
        FirebaseFirestore.getInstance().collection("reviews")
            .get()
            .addOnSuccessListener { snapshot ->
                val ratings = HashMap<String, MutableList<Int>>()
                for (doc in snapshot.documents) {
                    val name = doc.getString("storeName") ?: continue
                    val rating = (doc.get("rating") as? Number)?.toInt() ?: 0
                    ratings.getOrPut(name) { mutableListOf() }.add(rating)
                }
                summary = ratings.mapValues { (_, list) -> list.average() to list.size }
                loading = false
                onDone()
            }
            .addOnFailureListener { loading = false }
    }
}

// 북마크 (SharedPreferences "bookmark" 의 "stores" 목록. 상세 화면·지도 바텀시트와 같은 곳)
object Bookmarks {
    private const val PREFS = "bookmark"
    private const val KEY = "stores"

    fun isSaved(context: Context, storeName: String): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY, emptySet())?.contains(storeName) == true

    // 누를 때마다 저장 / 해제. 바뀐 뒤 상태(저장됐으면 true)를 돌려준다.
    fun toggle(context: Context, storeName: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val saved = prefs.getStringSet(KEY, emptySet())?.toMutableSet() ?: mutableSetOf()
        val nowSaved = if (saved.contains(storeName)) {
            saved.remove(storeName)
            false
        } else {
            saved.add(storeName)
            true
        }
        prefs.edit().putStringSet(KEY, saved).apply()
        return nowSaved
    }
}

// 검색 화면의 칩들 (둥근 알약 모양). 칩 사이 간격은 넣는 쪽(ChipGroup 간격, 결과 칩 줄 여백)에서 정한다.
object SearchChips {

    private fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()

    private fun pill(context: Context, fill: Int, stroke: Int?): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(context, 20).toFloat()
            setColor(fill)
            if (stroke != null) setStroke(dp(context, 1), stroke)
        }

    private fun text(context: Context, label: String, color: Int, sizeSp: Float): TextView =
        TextView(context).apply {
            text = label
            textSize = sizeSp
            setTextColor(color)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_VERTICAL
        }

    // 글자만 있는 칩 (인기 키워드, 연관 검색어, 필터)
    private fun chip(context: Context, label: String, color: Int, fill: Int, stroke: Int?): TextView =
        text(context, label, color, 14f).apply {
            background = pill(context, fill, stroke)
            setPadding(dp(context, 14), dp(context, 7), dp(context, 14), dp(context, 7))
            isClickable = true
            isFocusable = true
        }

    // 최근 검색어: 흰 바탕 + 회색 테두리 + 오른쪽 X (X 만 누르면 그 검색어만 지움)
    fun recent(context: Context, keyword: String, onClick: () -> Unit, onRemove: () -> Unit): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = pill(context, Color.WHITE, SearchColors.LINE)
            setPadding(dp(context, 14), 0, dp(context, 4), 0)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
        val label = text(context, keyword, SearchColors.INK, 14f).apply {
            maxWidth = dp(context, 180)
            setPadding(0, dp(context, 7), dp(context, 2), dp(context, 7))
        }
        val close = ImageView(context).apply {
            setImageResource(R.drawable.ic_close_small)
            scaleType = ImageView.ScaleType.CENTER
            contentDescription = "$keyword 지우기"
            layoutParams = LinearLayout.LayoutParams(dp(context, 28), dp(context, 28))
            setOnClickListener { onRemove() }
        }
        row.addView(label)
        row.addView(close)
        return row
    }

    // 인기 검색 키워드: 분홍 테두리 + 굵은 글씨 "#도시락"
    fun keyword(context: Context, keyword: String, onClick: () -> Unit): View =
        chip(context, "#$keyword", SearchColors.INK, Color.TRANSPARENT, SearchColors.PINK).apply {
            setTypeface(typeface, Typeface.BOLD)
            setOnClickListener { onClick() }
        }

    // 연관 검색어: 흰 바탕 + 회색 테두리
    fun related(context: Context, keyword: String, onClick: () -> Unit): View =
        chip(context, keyword, SearchColors.INK, Color.WHITE, SearchColors.LINE).apply {
            setOnClickListener { onClick() }
        }

    // [필터] : 고른 게 있으면 분홍 바탕 + 개수 ("필터 2"). 검색 첫 화면에서는 label = "키워드 고르기"
    fun filter(context: Context, count: Int, label: String = "필터", onClick: () -> Unit): View {
        val on = count > 0
        val color = if (on) Color.WHITE else SearchColors.INK
        val view = chip(
            context, if (on) "$label $count" else label, color,
            if (on) SearchColors.PINK else Color.WHITE, if (on) null else SearchColors.LINE
        )
        context.getDrawable(R.drawable.ic_filter_tune)?.mutate()?.let { icon ->
            val size = dp(context, 16)
            icon.setBounds(0, 0, size, size)
            icon.setTint(color)
            view.setCompoundDrawablesRelative(icon, null, null, null)
            view.compoundDrawablePadding = dp(context, 4)
        }
        view.setOnClickListener { onClick() }
        return view
    }

    // 고른 필터 키워드 "도시락 ✕" : 누르면 그 키워드만 빠진다
    fun selectedFilter(context: Context, value: String, onRemove: () -> Unit): View =
        chip(context, "$value ✕", SearchColors.PINK_TEXT, SearchColors.PINK_LIGHT, null).apply {
            setOnClickListener { onRemove() }
        }

    // 카드 안 #태그 (연한 분홍 바탕 + 분홍 글씨). bold = 찍은 케이크와 겹치는 키워드 (사진 검색)
    fun tag(context: Context, label: String, bold: Boolean): TextView =
        text(context, label, SearchColors.PINK_TEXT, 12f).apply {
            setBackgroundResource(R.drawable.bg_tag_chip)
            setPadding(dp(context, 9), dp(context, 4), dp(context, 9), dp(context, 4))
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }
}

// 가게 카드 한 장 (item_search_result.xml). 글자 검색 · 사진 검색 결과가 같이 쓴다.
class StoreCardHolder(view: View) : RecyclerView.ViewHolder(view) {

    private val ivPhoto: ImageView = view.findViewById(R.id.ivPhoto)
    private val tvName: TextView = view.findViewById(R.id.tvResultName)
    private val tvRating: TextView = view.findViewById(R.id.tvResultRating)
    private val tvPlace: TextView = view.findViewById(R.id.tvResultPlace)
    private val tagGroup: ViewGroup = view.findViewById(R.id.layoutResultTags)
    private val btnBookmark: ImageView = view.findViewById(R.id.btnResultBookmark)

    init {
        // 둥근 모서리 밖으로 사진·눌림 효과가 안 삐져나오게 (XML 의 clipToOutline 은 안드로이드 12부터라 코드로도)
        view.clipToOutline = true
        view.findViewById<View>(R.id.layoutResultPhoto).clipToOutline = true
    }

    companion object {
        fun create(parent: ViewGroup): StoreCardHolder =
            StoreCardHolder(
                LayoutInflater.from(parent.context).inflate(R.layout.item_search_result, parent, false)
            )

        // 카드에 보여줄 #태그 (최대 3개): 검색어·고른 필터와 맞는 태그를 먼저, 그다음 대표 태그
        // ("레터링(문구만)" 처럼 괄호가 붙은 태그는 괄호 앞부분만)
        fun storeTags(
            store: CakeStore,
            query: String = "",
            prefer: Set<String> = emptySet(),
            max: Int = 3
        ): List<String> {
            val all = store.allTags().map { KeywordFilter.clean(it) }.filter { CakeStore.isRealTag(it) }.distinct()
            val q = query.replace(" ", "")
            val hits = all.filter { tag ->
                tag in prefer || (q.isNotEmpty() && tag.replace(" ", "").contains(q, ignoreCase = true))
            }
            val main = store.displayTags().map { KeywordFilter.clean(it) }.filter { CakeStore.isRealTag(it) }
            return (hits + main + all).distinct().take(max)
        }
    }

    // name     : 카드 이름 (앱 가게가 아니면 서버 가게 이름)
    // store    : 앱 가게 (사진 검색에서 앱 목록에 없는 가게면 null → 별점·동네·북마크 없음)
    // photoUrl : 카드 사진 (글자 검색 = 대표 사진, 사진 검색 = 제일 비슷한 사진)
    // distance : 내 위치에서의 거리(미터). 모르면 null
    // dim      : 사진 검색에서 비슷한 정도가 컷에 못 미친 가게 (흐리게)
    fun bind(
        name: String,
        store: CakeStore?,
        photoUrl: String,
        tags: List<String>,
        boldTags: Set<String> = emptySet(),
        distance: Float? = null,
        dim: Boolean = false,
        onClick: () -> Unit
    ) {
        val context = itemView.context
        tvName.text = name

        // 사진 (없으면 회색 칸 + 임시 아이콘. 칸이 재활용될 때 다른 가게 사진이 늦게 들어오지 않게 태그도 지운다)
        if (photoUrl.isBlank()) {
            ivPhoto.setTag(R.id.ivPhoto, null)
            ivPhoto.setImageDrawable(null)
            ivPhoto.visibility = View.GONE
        } else {
            ivPhoto.visibility = View.VISIBLE
            RemoteImage.load(ivPhoto, photoUrl)
        }

        // ★ 4.6 (3) : 앱 리뷰가 있을 때만
        val rating = store?.let { StoreRatings.get(it.name) }
        if (rating == null) {
            tvRating.visibility = View.GONE
        } else {
            tvRating.visibility = View.VISIBLE
            tvRating.text = ratingText(rating.first, rating.second)
        }

        // 1.1km | 성수동
        val parts = listOfNotNull(
            distance?.let { formatDistance(it) },
            store?.let { StoreArea.of(it.address) }?.takeIf { it.isNotEmpty() }
        )
        if (parts.isEmpty()) {
            tvPlace.visibility = View.GONE
        } else {
            tvPlace.visibility = View.VISIBLE
            tvPlace.text = placeText(parts)
        }

        // #태그
        tagGroup.removeAllViews()
        for (tag in tags) tagGroup.addView(SearchChips.tag(context, "#$tag", tag in boldTags))
        tagGroup.visibility = if (tags.isEmpty()) View.GONE else View.VISIBLE

        // 북마크 (앱 가게일 때만)
        if (store == null) {
            btnBookmark.visibility = View.GONE
            btnBookmark.setOnClickListener(null)
        } else {
            btnBookmark.visibility = View.VISIBLE
            showBookmark(Bookmarks.isSaved(context, store.name))
            btnBookmark.setOnClickListener {
                val saved = Bookmarks.toggle(context, store.name)
                showBookmark(saved)
                Toast.makeText(context, if (saved) "북마크 저장 완료" else "북마크 해제", Toast.LENGTH_SHORT).show()
            }
        }

        itemView.alpha = if (dim) 0.55f else 1f
        itemView.setOnClickListener { onClick() }
    }

    private fun showBookmark(saved: Boolean) {
        btnBookmark.setImageResource(if (saved) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark_outline)
    }

    // "★ 4.6 (3)" — 별만 노란색
    private fun ratingText(average: Double, count: Int): CharSequence {
        val sb = SpannableStringBuilder("★ ")
        sb.setSpan(ForegroundColorSpan(SearchColors.STAR), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.append(String.format(Locale.US, "%.1f (%d)", average, count))
        return sb
    }

    // "1.1km | 성수동" — 가운데 막대만 연한 회색
    private fun placeText(parts: List<String>): CharSequence {
        val sb = SpannableStringBuilder()
        parts.forEachIndexed { i, part ->
            if (i > 0) {
                val start = sb.length
                sb.append("  |  ")
                sb.setSpan(ForegroundColorSpan(SearchColors.BAR), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            sb.append(part)
        }
        return sb
    }
}
