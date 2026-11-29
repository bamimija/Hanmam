package com.example.hanmamtest

import android.content.Context
import android.content.Intent
import android.location.Location
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

// 북마크한 가게 화면.
// 북마크는 예전과 똑같이 폰(SharedPreferences "bookmark" / "stores")에 가게 이름으로 저장돼 있고,
// 여기서는 그 이름으로 Firestore 가게 정보를 찾아서 리스트 뷰 화면과 같은 카드 모양으로 보여준다.
class FavoriteActivity : AppCompatActivity() {

    private lateinit var adapter: NearbyCardAdapter
    private lateinit var txtCount: TextView
    private lateinit var txtEmpty: TextView

    // 가게 목록을 다 불러온 뒤에야 목록을 그린다 (불러오는 중에 "비어 있음"이 깜빡이지 않게)
    private var storesLoaded = false

    // 내 위치 (지도 화면에서 넘겨준다. 못 잡았으면 0,0)
    private var myLat = 0.0
    private var myLng = 0.0
    private var hasLocation = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_favorite)

        // 상태바 / 내비게이션바에 가리지 않게 위아래 여백을 맞춘다.
        val root = findViewById<View>(R.id.layoutFavoriteRoot)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }

        findViewById<ImageView>(R.id.btnBackFavorite).setOnClickListener { finish() }

        txtCount = findViewById(R.id.txtFavoriteCount)
        txtEmpty = findViewById(R.id.txtFavoriteEmpty)

        myLat = intent.getDoubleExtra("userLat", 0.0)
        myLng = intent.getDoubleExtra("userLng", 0.0)
        hasLocation = !(myLat == 0.0 && myLng == 0.0)

        val recyclerView = findViewById<RecyclerView>(R.id.recyclerViewFavorite)
        recyclerView.layoutManager = LinearLayoutManager(this)

        // 가게를 누르거나 ">" 를 누르면 가게 상세 화면 (예전과 같은 동작)
        val openDetail = { store: CakeStore ->
            val intent = Intent(this, StoreDetailActivity::class.java)
            intent.putExtra("storeName", store.name)
            startActivity(intent)
        }

        adapter = NearbyCardAdapter(
            items = emptyList(),
            onItemClick = { store -> openDetail(store) },
            onDetailClick = { store -> openDetail(store) },
            // 북마크 아이콘을 눌러 해제하면 목록에서도 바로 사라지게 다시 그린다.
            onBookmarkChanged = { refreshList() }
        )
        recyclerView.adapter = adapter

        StoreRepository.loadStores(
            onComplete = {
                storesLoaded = true
                refreshList()
                loadRatings()
            },
            onError = { e ->
                Toast.makeText(this, "가게 목록 불러오기 실패: ${e.message}", Toast.LENGTH_LONG).show()
            }
        )
    }

    // 상세 화면에서 북마크를 바꾸고 돌아왔을 때도 목록이 맞도록 다시 그린다.
    override fun onResume() {
        super.onResume()
        if (storesLoaded) refreshList()
    }

    // 폰에 저장된 북마크 이름으로 가게를 찾아서 목록을 그린다.
    // 내 위치를 알면 가까운 순, 모르면 이름순.
    private fun refreshList() {
        val saved = getSharedPreferences("bookmark", Context.MODE_PRIVATE)
            .getStringSet("stores", emptySet()) ?: emptySet()

        val items = StoreRepository.stores
            .filter { saved.contains(it.name) }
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
            .sortedWith(
                compareBy<NearbyItem> { it.distanceMeter ?: Float.MAX_VALUE }
                    .thenBy { it.store.name }
            )

        adapter.updateItems(items)

        txtCount.text = "저장한 가게 ${items.size}곳"
        txtEmpty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
    }

    // 가게별 평균 별점은 모든 리뷰를 한 번에 불러와서 채운다.
    private fun loadRatings() {
        ReviewRepository.loadRatingSummaries(
            onComplete = { ratings -> adapter.updateRatings(ratings) },
            onError = { }
        )
    }
}