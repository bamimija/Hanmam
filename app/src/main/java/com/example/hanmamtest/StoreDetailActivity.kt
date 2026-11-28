package com.example.hanmamtest

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.util.Locale

class StoreDetailActivity : AppCompatActivity() {

    // 리뷰를 다시 불러올 때(onResume) 쓰기 위해 가게 이름을 들고 있는다.
    private var currentStoreName: String? = null

    private var isBookmarked = false

    private lateinit var reviewAdapter: ReviewAdapter

    private lateinit var txtName: TextView
    private lateinit var txtAddress: TextView
    private lateinit var txtDesc: TextView
    private lateinit var txtRating: TextView
    private lateinit var txtReview: TextView
    private lateinit var txtRatingSummary: TextView
    private lateinit var imgStore: ImageView
    private lateinit var scrollTags: HorizontalScrollView
    private lateinit var layoutTags: LinearLayout
    private lateinit var btnBookmark: TextView
    private lateinit var btnInstagram: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_store_detail)

        val storeName = intent.getStringExtra("storeName")
        currentStoreName = storeName

        txtName = findViewById(R.id.txtName)
        txtAddress = findViewById(R.id.txtAddress)
        txtDesc = findViewById(R.id.txtDesc)
        txtRating = findViewById(R.id.txtRating)
        txtReview = findViewById(R.id.txtReview)
        txtRatingSummary = findViewById(R.id.txtRatingSummary)
        imgStore = findViewById(R.id.imgStore)
        scrollTags = findViewById(R.id.scrollTags)
        layoutTags = findViewById(R.id.layoutTags)
        btnBookmark = findViewById(R.id.btnBookmark)
        btnInstagram = findViewById(R.id.btnInstagram)

        val btnBack = findViewById<ImageView>(R.id.btnBackDetail)
        val btnWriteReview = findViewById<TextView>(R.id.btnWriteReview)

        // 상태바/내비게이션바 영역을 피해서 뒤로가기 버튼과 스크롤 아래쪽 여백을 맞춘다.
        val root = findViewById<View>(R.id.layoutRoot)
        val scroll = findViewById<ScrollView>(R.id.scrollDetail)
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())

            val lp = btnBack.layoutParams as ViewGroup.MarginLayoutParams
            lp.topMargin = bars.top + dp(16)
            btnBack.layoutParams = lp

            scroll.setPadding(0, 0, 0, bars.bottom)
            insets
        }

        btnBack.setOnClickListener { finish() }

        // 이름은 인텐트로 받은 걸 먼저 바로 보여주고,
        // 나머지는 Firestore에서 불러온 가게 목록(StoreRepository)에서 찾아서 채운다.
        // (이미 지도 화면에서 불러온 적이 있으면 캐시를 바로 쓴다)
        txtName.text = storeName

        StoreRepository.loadStores(
            onComplete = { loadedStores ->
                val store = loadedStores.find { it.name == storeName }
                if (store != null) bindStore(store)
            },
            onError = { e ->
                Toast.makeText(
                    this,
                    "가게 정보 불러오기 실패: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        )

        // 리뷰 목록 설정
        val rvReviews = findViewById<RecyclerView>(R.id.rvReviews)
        reviewAdapter = ReviewAdapter(emptyList())
        rvReviews.layoutManager = LinearLayoutManager(this)
        rvReviews.adapter = reviewAdapter

        // 북마크: 누를 때마다 저장 / 해제
        if (storeName != null) {
            isBookmarked = readBookmarked(storeName)
        }
        updateBookmarkButton()

        btnBookmark.setOnClickListener {

            if (storeName == null) return@setOnClickListener

            val prefs = getSharedPreferences(
                "bookmark",
                Context.MODE_PRIVATE
            )

            val oldList = prefs.getStringSet(
                "stores",
                mutableSetOf()
            )?.toMutableSet() ?: mutableSetOf()

            if (isBookmarked) {
                oldList.remove(storeName)
            } else {
                oldList.add(storeName)
            }

            prefs.edit()
                .putStringSet(
                    "stores",
                    oldList
                )
                .apply()

            isBookmarked = !isBookmarked
            updateBookmarkButton()

            Toast.makeText(
                this,
                if (isBookmarked) "북마크 저장 완료" else "북마크 해제",
                Toast.LENGTH_SHORT
            ).show()
        }

        // 리뷰 작성
        btnWriteReview.setOnClickListener {

            val intent = Intent(
                this,
                WriteReviewActivity::class.java
            )

            intent.putExtra(
                "storeName",
                storeName
            )

            startActivity(intent)
        }
    }

    // 리뷰 작성 화면에서 돌아왔을 때도 새 리뷰가 바로 보이도록 onResume에서 불러온다.
    override fun onResume() {
        super.onResume()
        loadReviews()
    }

    // 불러온 가게 정보를 화면에 채운다.
    private fun bindStore(store: CakeStore) {
        txtName.text = store.name
        txtAddress.text = store.address

        txtDesc.text = store.description
        txtDesc.visibility = if (store.description.isBlank()) View.GONE else View.VISIBLE

        // 가게 사진: imageUrl이 있으면 보여주고, 없으면 임시 아이콘(레이아웃의 회색 칸)이 그대로 보인다.
        // (사진 받는 건 PhotoSearch.kt 의 RemoteImage 를 같이 쓴다)
        if (store.imageUrl.isNotBlank()) {
            imgStore.visibility = View.VISIBLE
            RemoteImage.load(imgStore, store.imageUrl)
        } else {
            imgStore.visibility = View.GONE
        }

        // 작은 사진 줄 (photoUrls 가 있는 가게만) + 사진을 누르면 원본 비율로 크게 보기. (StorePhotoStrip.kt)
        StorePhotoStrip.bind(findViewById<View>(R.id.storePhotos), store.photoUrls, imgStore, store.imageUrl)

        // #태그 칩: "레터링(문구만)" 처럼 괄호가 붙은 태그는 괄호 앞부분만 보여준다.
        val tags = store.allTags()
            .map { it.substringBefore("(").substringBefore("（").trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(12)

        layoutTags.removeAllViews()
        for (tag in tags) {
            layoutTags.addView(makeTagChip("#$tag"))
        }
        scrollTags.visibility = if (tags.isEmpty()) View.GONE else View.VISIBLE

        // 인스타 바로가기: 인스타 주소가 있는 가게만 보인다.
        if (store.instagramUrl.isBlank()) {
            btnInstagram.visibility = View.GONE
        } else {
            btnInstagram.visibility = View.VISIBLE
            btnInstagram.setOnClickListener {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(store.instagramUrl)))
            }
        }
    }

    // 이 가게의 리뷰를 Firestore에서 불러와 목록과 평균 별점을 갱신한다.
    private fun loadReviews() {
        val storeName = currentStoreName ?: return

        ReviewRepository.loadReviews(
            storeName = storeName,
            onComplete = { reviews ->
                reviewAdapter.updateItems(reviews)

                if (reviews.isEmpty()) {
                    txtReview.visibility = View.VISIBLE
                    txtRatingSummary.visibility = View.GONE

                    txtRating.setTextColor(Color.parseColor("#AAAAAA"))
                    txtRating.text = "아직 리뷰가 없어요"
                } else {
                    txtReview.visibility = View.GONE

                    val average = reviews.map { it.rating }.average()

                    txtRatingSummary.text =
                        String.format(Locale.US, "★ %.1f · 리뷰 %d개", average, reviews.size)
                    txtRatingSummary.visibility = View.VISIBLE

                    txtRating.setTextColor(Color.parseColor("#F5A623"))
                    txtRating.text = String.format(Locale.US, "★ %.1f (%d)", average, reviews.size)
                }
            },
            onError = { e ->
                Toast.makeText(
                    this,
                    "리뷰 불러오기 실패: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        )
    }

    // #태그 칩 하나 만들기 (연한 분홍 배경 + 분홍 글씨)
    private fun makeTagChip(label: String): TextView {
        return TextView(this).apply {
            text = label
            textSize = 12f
            setTextColor(Color.parseColor("#E8566F"))
            setBackgroundResource(R.drawable.bg_tag_chip)
            setPadding(dp(10), dp(5), dp(10), dp(5))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(6) }
        }
    }

    // 북마크 버튼 모양: 저장된 상태면 연한 분홍 채움 + "북마크됨", 아니면 테두리만 있는 "북마크"
    private fun updateBookmarkButton() {
        if (isBookmarked) {
            btnBookmark.setBackgroundResource(R.drawable.bg_btn_pink_light)
            btnBookmark.text = "★ 북마크됨"
        } else {
            btnBookmark.setBackgroundResource(R.drawable.bg_btn_outline_pink)
            btnBookmark.text = "북마크"
        }
    }

    private fun readBookmarked(storeName: String): Boolean {
        val saved = getSharedPreferences("bookmark", Context.MODE_PRIVATE)
            .getStringSet("stores", emptySet())
        return saved?.contains(storeName) == true
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }
}