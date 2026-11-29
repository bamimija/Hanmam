package com.example.hanmamtest

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.util.Locale

// 리스트 뷰 화면에 나오는 가게 한 개 + 내 위치에서의 거리(미터, 내 위치를 모르면 null)
data class NearbyItem(
    val store: CakeStore,
    val distanceMeter: Float?
)

// 리스트 뷰 화면(내 근처 케이크 맛집)의 가게 목록 어댑터
class NearbyCardAdapter(
    private var items: List<NearbyItem>,
    private val onItemClick: (CakeStore) -> Unit,      // 가게를 누르면: 지도로 돌아가서 그 가게로 이동
    private val onDetailClick: (CakeStore) -> Unit,    // ">" 를 누르면: 가게 상세 화면
    private val onBookmarkChanged: (() -> Unit)? = null  // 북마크를 눌러 저장/해제했을 때 (북마크 화면에서 목록을 다시 그릴 때 씀)
) : RecyclerView.Adapter<NearbyCardAdapter.ViewHolder>() {

    // 가게 이름 -> (평균 별점, 리뷰 개수). 리뷰를 다 불러온 뒤에 채워진다.
    private var ratings: Map<String, Pair<Double, Int>> = emptyMap()

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val ivPhoto: ImageView = view.findViewById(R.id.ivNearbyPhoto)
        val tvName: TextView = view.findViewById(R.id.tvNearbyName)
        val tvRating: TextView = view.findViewById(R.id.tvNearbyRating)
        val tvMeta: TextView = view.findViewById(R.id.tvNearbyMeta)
        val layoutTags: LinearLayout = view.findViewById(R.id.layoutNearbyTags)
        val layoutInsta: View = view.findViewById(R.id.layoutNearbyInsta)
        val btnBookmark: ImageView = view.findViewById(R.id.btnNearbyBookmark)
        val btnDetail: ImageView = view.findViewById(R.id.btnNearbyDetail)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_nearby_card, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        val store = item.store
        val context = holder.itemView.context

        holder.tvName.text = store.name

        // 가게 사진 (imageUrl이 있을 때만. 없으면 임시 아이콘이 그대로 보인다)
        if (store.imageUrl.isNotBlank()) {
            holder.ivPhoto.visibility = View.VISIBLE
            RemoteImage.load(holder.ivPhoto, store.imageUrl)
        } else {
            holder.ivPhoto.visibility = View.GONE
        }

        // 평균 별점: "★ 4.6 (177)" (별만 주황색)
        val rating = ratings[store.name]
        if (rating == null) {
            holder.tvRating.setTextColor(Color.parseColor("#AAAAAA"))
            holder.tvRating.text = "아직 리뷰가 없어요"
        } else {
            val builder = SpannableStringBuilder("★")
            builder.setSpan(
                ForegroundColorSpan(Color.parseColor("#F5A623")),
                0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            builder.append(String.format(Locale.US, " %.1f (%d)", rating.first, rating.second))
            holder.tvRating.setTextColor(Color.parseColor("#888888"))
            holder.tvRating.text = builder
        }

        // "110m | 성동구" (거리는 내 위치를 알 때만, 동네는 주소에서 "○○구"를 뽑는다)
        val parts = mutableListOf<String>()
        val distance = item.distanceMeter
        if (distance != null) {
            parts.add(
                if (distance < 1000f) "${distance.toInt()}m"
                else String.format(Locale.US, "%.1fkm", distance / 1000f)
            )
        }
        val district = store.address.split(" ").firstOrNull { it.endsWith("구") }
        if (district != null) parts.add(district)

        holder.tvMeta.text = parts.joinToString("  |  ")
        holder.tvMeta.visibility = if (parts.isEmpty()) View.GONE else View.VISIBLE

        // #태그 칩 (줄이 넘치지 않게 최대 3개)
        holder.layoutTags.removeAllViews()
        val tags = pickTags(store)
        for (tag in tags) {
            holder.layoutTags.addView(makeTagChip(context, "#$tag"))
        }
        holder.layoutTags.visibility = if (tags.isEmpty()) View.GONE else View.VISIBLE

        // 인스타 바로가기: 주소가 없으면 숨긴다.
        if (store.instagramUrl.isBlank()) {
            holder.layoutInsta.visibility = View.GONE
        } else {
            holder.layoutInsta.visibility = View.VISIBLE
            holder.layoutInsta.setOnClickListener {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(store.instagramUrl)))
            }
        }

        // 북마크: 누를 때마다 저장 / 해제 (상세 화면, 지도 정보창과 같은 저장소)
        val prefs = context.getSharedPreferences("bookmark", Context.MODE_PRIVATE)
        val isSaved = prefs.getStringSet("stores", emptySet())?.contains(store.name) == true
        holder.btnBookmark.setImageResource(
            if (isSaved) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark_outline
        )
        holder.btnBookmark.setOnClickListener {
            val saved = prefs.getStringSet("stores", mutableSetOf())
                ?.toMutableSet() ?: mutableSetOf()

            if (saved.contains(store.name)) saved.remove(store.name) else saved.add(store.name)
            prefs.edit().putStringSet("stores", saved).apply()

            holder.btnBookmark.setImageResource(
                if (saved.contains(store.name)) R.drawable.ic_bookmark_filled
                else R.drawable.ic_bookmark_outline
            )

            onBookmarkChanged?.invoke()
        }

        holder.btnDetail.setOnClickListener { onDetailClick(store) }
        holder.itemView.setOnClickListener { onItemClick(store) }
    }

    override fun getItemCount(): Int = items.size

    // 보여줄 가게 목록을 바꾼다 (칩을 눌러서 걸렀을 때 등)
    fun updateItems(newItems: List<NearbyItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    // 가게별 평균 별점을 채운다
    fun updateRatings(newRatings: Map<String, Pair<Double, Int>>) {
        ratings = newRatings
        notifyDataSetChanged()
    }

    // 태그 중 "레터링(문구만)" 처럼 괄호가 붙은 건 괄호 앞부분만 쓰고,
    // 최대 3개, 글자 수 합이 너무 길지 않게 고른다.
    private fun pickTags(store: CakeStore): List<String> {
        val cleaned = store.allTags()
            .map { it.substringBefore("(").substringBefore("（").trim() }
            .filter { it.isNotEmpty() }
            .distinct()

        val picked = mutableListOf<String>()
        var total = 0
        for (tag in cleaned) {
            if (picked.size >= 3) break
            if (total + tag.length + 1 > 16) continue
            picked.add(tag)
            total += tag.length + 1
        }
        return picked
    }

    // #태그 칩 하나 (연한 분홍 배경 + 분홍 글씨)
    private fun makeTagChip(context: Context, label: String): TextView {
        val density = context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        return TextView(context).apply {
            text = label
            textSize = 11f
            setTextColor(Color.parseColor("#E8566F"))
            setBackgroundResource(R.drawable.bg_tag_chip)
            setPadding(dp(8), dp(4), dp(8), dp(4))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(4) }
        }
    }
}