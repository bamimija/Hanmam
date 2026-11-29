package com.example.hanmamtest

import android.content.Intent
import android.graphics.Color
import android.location.Location
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

// 리스트 뷰 화면 (내 근처 케이크 맛집): 내 위치에서 가까운 순으로 가게를 보여준다.
// 가게 목록은 예전처럼 코드 안에 적어두지 않고 Firestore(StoreRepository)에서 불러온다.
class NearbyStoresActivity : AppCompatActivity() {

    private lateinit var adapter: NearbyCardAdapter
    private lateinit var layoutChips: LinearLayout
    private lateinit var txtEmpty: TextView

    // 거리순으로 정렬해 둔 전체 가게 (칩으로 거를 때 여기서 거른다)
    private var allItems: List<NearbyItem> = emptyList()

    // 위쪽 칩 (맨 앞 "전체"는 거르지 않는 칩)
    private val categories = listOf("전체", "레터링", "생일", "디자인")
    private var selectedCategory = "전체"

    // 내 위치 (지도 화면에서 넘겨준다. 못 잡았으면 0,0)
    private var myLat = 0.0
    private var myLng = 0.0
    private var hasLocation = false

    // "검색하러 가기" 로 검색 화면에 갔다가 가게를 골라서 돌아왔을 때:
    // 지도 화면이 원래 받던 형태(targetLat, targetLng, storeName) 그대로 이어서 돌려준다.
    private val searchLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                val storeName = result.data?.getStringExtra("storeName")
                    ?: return@registerForActivityResult
                val store = StoreRepository.stores.find { it.name == storeName }
                    ?: return@registerForActivityResult

                finishWithStore(store)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_nearby_stores)

        // 상태바 / 내비게이션바에 가리지 않게 위아래 여백을 맞춘다.
        val root = findViewById<View>(R.id.layoutNearbyRoot)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }

        findViewById<ImageView>(R.id.btnBackNearby).setOnClickListener { finish() }

        layoutChips = findViewById(R.id.layoutNearbyChips)
        txtEmpty = findViewById(R.id.txtNearbyEmpty)

        myLat = intent.getDoubleExtra("userLat", 0.0)
        myLng = intent.getDoubleExtra("userLng", 0.0)
        hasLocation = !(myLat == 0.0 && myLng == 0.0)

        val recyclerView = findViewById<RecyclerView>(R.id.recyclerViewStores)
        recyclerView.layoutManager = LinearLayoutManager(this)

        adapter = NearbyCardAdapter(
            items = emptyList(),
            onItemClick = { store -> finishWithStore(store) },
            onDetailClick = { store ->
                val intent = Intent(this, StoreDetailActivity::class.java)
                intent.putExtra("storeName", store.name)
                startActivity(intent)
            }
        )
        recyclerView.adapter = adapter

        renderChips()

        // 가게 목록 불러오기 (Firestore. 이미 지도 화면에서 불러왔으면 캐시를 바로 쓴다)
        StoreRepository.loadStores(
            onComplete = { stores ->
                buildItems(stores)
                applyFilter()
                loadRatings()
            },
            onError = { e ->
                Toast.makeText(this, "가게 목록 불러오기 실패: ${e.message}", Toast.LENGTH_LONG).show()
            }
        )
    }

    // 가게마다 내 위치에서의 거리를 구해서, 가까운 순으로 정렬해 둔다.
    // (내 위치를 모르면 거리 없이 불러온 순서 그대로)
    private fun buildItems(stores: List<CakeStore>) {
        allItems = stores
            .map { store ->
                var distance: Float? = null
                if (hasLocation) {
                    val results = FloatArray(1)
                    Location.distanceBetween(
                        myLat, myLng,
                        store.latitude, store.longitude,
                        results
                    )
                    distance = results[0]
                }
                NearbyItem(store, distance)
            }
            .sortedBy { it.distanceMeter ?: Float.MAX_VALUE }
    }

    // 고른 칩에 맞게 목록을 거른다. ("전체"는 그대로, 나머지는 이름/태그/설명에 그 글자가 들어간 가게)
    private fun applyFilter() {
        val shown =
            if (selectedCategory == "전체") allItems
            else allItems.filter { it.store.matchesKeyword(selectedCategory) }

        adapter.updateItems(shown)
        txtEmpty.visibility = if (shown.isEmpty()) View.VISIBLE else View.GONE
    }

    // 가게별 평균 별점은 모든 리뷰를 한 번에 불러와서 채운다.
    private fun loadRatings() {
        ReviewRepository.loadRatingSummaries(
            onComplete = { ratings -> adapter.updateRatings(ratings) },
            onError = { }
        )
    }

    // 위쪽 칩 줄을 다시 그린다. 고른 칩은 분홍 꽉 찬 모양, 나머지는 흰색 테두리 모양.
    private fun renderChips() {
        layoutChips.removeAllViews()

        for (category in categories) {
            layoutChips.addView(
                makeChip(category, category == selectedCategory) {
                    selectedCategory = category
                    renderChips()
                    applyFilter()
                }
            )
        }

        // 마지막 칩: 검색 화면으로 이동
        layoutChips.addView(
            makeChip("검색하러 가기", false) { openSearch() }
        )
    }

    private fun makeChip(label: String, selected: Boolean, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            textSize = 13f
            gravity = android.view.Gravity.CENTER
            setPadding(dp(16), dp(8), dp(16), dp(8))
            if (selected) {
                setBackgroundResource(R.drawable.bg_btn_fill_pink)
                setTextColor(Color.WHITE)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            } else {
                setBackgroundResource(R.drawable.bg_chip_outline)
                setTextColor(Color.parseColor("#333333"))
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(8) }
            setOnClickListener { onClick() }
        }
    }

    // "검색하러 가기": 검색 화면을 열고, 거기서 고른 가게를 지도 화면에 이어서 돌려준다.
    private fun openSearch() {
        val intent = Intent(this, SearchActivity::class.java)
        if (hasLocation) {
            intent.putExtra("userLat", myLat)
            intent.putExtra("userLng", myLng)
        }
        searchLauncher.launch(intent)
    }

    // 가게를 골랐을 때: 지도 화면이 받는 형태(targetLat, targetLng, storeName)로 돌려주고 닫는다.
    private fun finishWithStore(store: CakeStore) {
        val intent = Intent()
        intent.putExtra("targetLat", store.latitude)
        intent.putExtra("targetLng", store.longitude)
        intent.putExtra("storeName", store.name)
        setResult(RESULT_OK, intent)
        finish()
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }
}