package com.example.hanmamtest

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.naver.maps.map.LocationTrackingMode
import com.naver.maps.map.MapFragment
import com.naver.maps.map.NaverMap
import com.naver.maps.map.OnMapReadyCallback
import com.naver.maps.map.util.FusedLocationSource
import com.naver.maps.map.overlay.Marker
import com.naver.maps.geometry.LatLng
import android.widget.TextView
import android.widget.Toast
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomnavigation.BottomNavigationView
import android.location.Location
import android.widget.Button
import android.widget.LinearLayout
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContracts
import android.net.Uri
import android.view.View
import com.naver.maps.map.CameraUpdate
import android.widget.EditText
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.AutoCompleteTextView
import android.widget.ArrayAdapter
import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import com.example.hanmamtest.R
import android.util.Log
import android.graphics.Color
import android.content.res.ColorStateList
import android.view.ViewGroup
import android.widget.ImageView
import java.util.Locale


// 지도 화면 위쪽 검색창의 자동완성 한 줄
// - 키워드: 누르면 검색 화면이 열리면서 그 키워드의 검색 결과가 나온다.
// - 가게 이름: 누르면 지도에서 그 가게로 바로 이동한다.
data class SearchBarItem(val text: String, val isKeyword: Boolean) {
    // ArrayAdapter가 글자를 걸러낼 때 toString()을 쓰므로 순수한 글자만 돌려준다.
    override fun toString(): String = text
}

class SearchBarAdapter(context: Context, items: List<SearchBarItem>) :
    ArrayAdapter<SearchBarItem>(context, android.R.layout.simple_dropdown_item_1line, items) {

    // 키워드는 돋보기, 가게 이름은 핀 모양을 앞에 붙여서 구분해서 보여준다.
    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val view = super.getView(position, convertView, parent) as TextView
        val item = getItem(position)
        if (item != null) {
            view.text = (if (item.isKeyword) "🔍  " else "📍  ") + item.text
        }
        return view
    }
}


class MainActivity : AppCompatActivity(), OnMapReadyCallback {

    private lateinit var naverMap: NaverMap
    private lateinit var locationSource: FusedLocationSource

    //간단한 검색창
    private lateinit var searchBar: AutoCompleteTextView

    // 지도 준비 여부 (Firestore 로딩과 순서를 맞추기 위한 플래그)
    private var isMapReady = false

    companion object {
        // 위치 권한 요청 코드
        private const val LOCATION_PERMISSION_REQUEST_CODE = 1000
    }

    private val nearbyLauncher =
        registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->

            if (result.resultCode == RESULT_OK) {

                val lat =
                    result.data?.getDoubleExtra(
                        "targetLat",
                        0.0
                    ) ?: return@registerForActivityResult

                val lng =
                    result.data?.getDoubleExtra(
                        "targetLng",
                        0.0
                    ) ?: return@registerForActivityResult

                val storeName =
                    result.data?.getStringExtra(
                        "storeName"
                    ) ?: return@registerForActivityResult

                val selectedStore =
                    stores.find {
                        it.name == storeName
                    }

                selectedStore?.let {

                    naverMap.moveCamera(
                        CameraUpdate.scrollTo(
                            LatLng(
                                it.latitude,
                                it.longitude
                            )
                        )
                    )

                    showBottomSheet(
                        it.name,
                        it.address,
                        it.description,
                        it.instagramUrl
                    )
                }

                naverMap.moveCamera(
                    com.naver.maps.map.CameraUpdate.scrollTo(
                        LatLng(lat, lng)
                    )
                )
            }
        }

    // SearchActivity에서 가게를 선택하고 돌아왔을 때 결과를 받는 launcher
    private val searchLauncher =
        registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->

            if (result.resultCode == RESULT_OK) {

                val storeName =
                    result.data?.getStringExtra("storeName")
                        ?: return@registerForActivityResult

                val store =
                    stores.find { it.name == storeName }

                store?.let {

                    naverMap.moveCamera(
                        CameraUpdate.scrollTo(
                            LatLng(
                                it.latitude,
                                it.longitude
                            )
                        )
                    )

                    showBottomSheet(
                        it.name,
                        it.address,
                        it.description,
                        it.instagramUrl
                    )
                }
            }
        }

    // 케이크 가게 목록 - 더 이상 하드코딩하지 않고 Firestore에서 불러온다.
    // 앱 시작 시에는 비어 있다가, loadStoresFromFirestore() 완료 후 채워진다.
    private var stores: List<CakeStore> = listOf()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        //다크모드 설정 유지
        val prefs = getSharedPreferences(
            "setting",
            Context.MODE_PRIVATE
        )

        if (prefs.getBoolean("darkMode", false)) {
            AppCompatDelegate.setDefaultNightMode(
                AppCompatDelegate.MODE_NIGHT_YES
            )
        } else {
            AppCompatDelegate.setDefaultNightMode(
                AppCompatDelegate.MODE_NIGHT_NO
            )
        }

        setContentView(R.layout.activity_main)

        // 지도 위에 떠 있는 검색창/리스트 뷰 버튼이 상태바(시계, 배터리 줄)에 가리지 않게
        // 위쪽 여백을 상태바 높이만큼 더해준다.
        val topOverlay = findViewById<View>(R.id.layoutTopOverlay)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.layoutMainRoot)) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            topOverlay.setPadding(dp(16), bars.top + dp(12), dp(16), 0)
            insets
        }

        val storeName =
            intent.getStringExtra("storeName")

        //검색바
        searchBar = findViewById(R.id.searchBar)

        // 키보드의 검색(엔터)을 누르면, 입력한 글자로 검색 결과 화면을 연다.
        searchBar.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH ||
                actionId == EditorInfo.IME_ACTION_DONE ||
                actionId == EditorInfo.IME_ACTION_GO
            ) {
                openSearchResult(searchBar.text.toString())
                true
            } else {
                false
            }
        }

        //하단 바
        val bottomNav = findViewById<BottomNavigationView>(R.id.bottomNavigation)

        // 하단 메뉴 색: 선택된 메뉴는 분홍, 나머지는 회색. (선택 표시 알약 모양은 끈다)
        val navColors = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(Color.parseColor("#EC6F86"), Color.parseColor("#9A9A9A"))
        )
        bottomNav.itemIconTintList = navColors
        bottomNav.itemTextColor = navColors
        bottomNav.isItemActiveIndicatorEnabled = false

        bottomNav.setOnItemSelectedListener {

            when (it.itemId) {

                R.id.nav_home -> {
                    true
                }

                R.id.nav_search -> {
                    val intent = Intent(this, SearchActivity::class.java)

                    // 검색 화면의 "내 거리순" 정렬에 쓰도록 내 위치를 같이 넘겨준다.
                    // (내 위치를 아직 못 잡았으면 넘기지 않고, 검색 화면에서 거리순이 꺼진다)
                    if (::naverMap.isInitialized && naverMap.locationOverlay.isVisible) {
                        val userLocation = naverMap.locationOverlay.position
                        intent.putExtra("userLat", userLocation.latitude)
                        intent.putExtra("userLng", userLocation.longitude)
                    }

                    searchLauncher.launch(intent)
                    false
                }

                R.id.nav_favorite -> {

                    val favoriteIntent = Intent(this, FavoriteActivity::class.java)

                    // 북마크 목록에 거리를 보여주고 가까운 순으로 정렬하려고 내 위치를 같이 넘겨준다.
                    if (::naverMap.isInitialized && naverMap.locationOverlay.isVisible) {
                        val userLocation = naverMap.locationOverlay.position
                        favoriteIntent.putExtra("userLat", userLocation.latitude)
                        favoriteIntent.putExtra("userLng", userLocation.longitude)
                    }

                    startActivity(favoriteIntent)

                    false
                }

                R.id.nav_profile -> {
                    startActivity(
                        Intent(this, MyPageActivity::class.java)
                    )
                    false
                }

                else -> false

            }
        }

        val btnNearby = findViewById<View>(R.id.btnNearby)

        btnNearby.setOnClickListener {

            if (!::naverMap.isInitialized) return@setOnClickListener

            val userLocation = naverMap.locationOverlay.position

            val intent = Intent(
                this,
                NearbyStoresActivity::class.java
            )

            intent.putExtra(
                "userLat",
                userLocation.latitude
            )

            intent.putExtra(
                "userLng",
                userLocation.longitude
            )

            nearbyLauncher.launch(intent)
        }



        // 검색창 오른쪽 필터 아이콘: 검색 화면을 열고 키워드 필터를 바로 띄운다.
        findViewById<View>(R.id.btnMainFilter).setOnClickListener {
            openFilterScreen()
        }

        // 1. 위치 소스 초기화
        locationSource = FusedLocationSource(this, LOCATION_PERMISSION_REQUEST_CODE)

        // 2. 지도 프래그먼트 초기화 및 비동기로 지도 객체 호출
        val mapFragment = supportFragmentManager.findFragmentById(R.id.map_fragment) as MapFragment?
            ?: MapFragment.newInstance().also {
                supportFragmentManager.beginTransaction().add(R.id.map_fragment, it).commit()
            }
        mapFragment.getMapAsync(this)

        // 3. 파이어스토어에서 가게 목록 불러오기
        //    (업로드 코드는 삭제했고, 이제 읽기만 한다)
        loadStoresFromFirestore()
    }

    // 파이어스토어에서 "stores" 컬렉션을 읽어와 stores 리스트를 채운다.
    // 실제 로딩/파싱 로직은 StoreRepository가 담당하고(한 번 불러오면 캐싱해서
    // SearchActivity 등 다른 화면에서도 재사용), 여기서는 결과를 받아 화면만 갱신한다.
    private fun loadStoresFromFirestore() {
        StoreRepository.loadStores(
            onComplete = { loadedStores ->
                stores = loadedStores

                Log.d("Firestore", "Loaded ${stores.size} stores")

                // 검색창 자동완성 설정 (데이터가 준비된 후)
                setupSearchBar()

                // 지도가 이미 준비되어 있으면 마커를 지금 찍는다.
                if (isMapReady) {
                    addMarkersToMap()
                }
            },
            onError = { e ->
                Log.e("Firestore", "Error loading stores", e)
                Toast.makeText(this, "가게 목록 불러오기 실패: ${e.message}", Toast.LENGTH_LONG).show()
            }
        )
    }

    private fun setupSearchBar() {
        // 키워드: 가게 태그(캐릭터, 컨셉 등)에서 괄호 설명을 뗀 단어들 ("당일 예약" 포함)
        val keywords = stores
            .flatMap { it.allTags() }
            .map { it.substringBefore("(").substringBefore("（").trim() }
            .filter { it.isNotEmpty() }
            .distinct()

        // 키워드를 먼저, 그 아래에 가게 이름을 보여준다.
        val items = keywords.map { SearchBarItem(it, true) } +
                stores.map { SearchBarItem(it.name, false) }

        searchBar.setAdapter(SearchBarAdapter(this, items))

        searchBar.setOnItemClickListener { parent, _, position, _ ->

            // position은 "걸러진 목록" 기준 순서라서 전체 목록에서 찾으면 엉뚱한 항목이 나온다.
            // 눌린 항목을 어댑터에서 직접 가져온다.
            val item = parent.getItemAtPosition(position) as SearchBarItem

            if (item.isKeyword) {
                // 키워드: 검색 화면을 열어서 그 키워드의 검색 결과를 보여준다.
                openSearchResult(item.text)
            } else {
                // 가게 이름: 지도에서 그 가게로 이동하고 정보창을 띄운다.
                val store = stores.find { it.name == item.text }

                if (store != null && ::naverMap.isInitialized) {

                    naverMap.moveCamera(
                        CameraUpdate.scrollTo(
                            LatLng(
                                store.latitude,
                                store.longitude
                            )
                        )
                    )

                    showBottomSheet(
                        store.name,
                        store.address,
                        store.description,
                        store.instagramUrl
                    )
                }
            }
        }
    }

    // 검색 화면을 열고, 키워드 필터 화면을 바로 띄운다.
    private fun openFilterScreen() {
        val intent = Intent(this, SearchActivity::class.java)
        intent.putExtra("openFilter", true)

        if (::naverMap.isInitialized && naverMap.locationOverlay.isVisible) {
            val userLocation = naverMap.locationOverlay.position
            intent.putExtra("userLat", userLocation.latitude)
            intent.putExtra("userLng", userLocation.longitude)
        }

        searchLauncher.launch(intent)
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    // 검색 화면을 열어서 keyword 의 검색 결과를 바로 보여준다.
    // (검색 화면에서 가게를 고르면 searchLauncher 가 받아서 지도로 이동한다)
    private fun openSearchResult(keyword: String) {
        val text = keyword.trim()
        if (text.isEmpty()) return

        // 검색창에는 고른 키워드를 남겨두고(목록은 다시 안 뜨게), 키보드를 내린다.
        searchBar.setText(text, false)
        searchBar.dismissDropDown()
        searchBar.clearFocus()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(searchBar.windowToken, 0)

        val intent = Intent(this, SearchActivity::class.java)
        intent.putExtra("initialKeyword", text)

        // 검색 화면의 "내 거리순" 정렬에 쓰도록 내 위치도 같이 넘겨준다.
        if (::naverMap.isInitialized && naverMap.locationOverlay.isVisible) {
            val userLocation = naverMap.locationOverlay.position
            intent.putExtra("userLat", userLocation.latitude)
            intent.putExtra("userLng", userLocation.longitude)
        }

        searchLauncher.launch(intent)
    }

    // 3. 권한 요청 결과 처리 (FusedLocationSource에 권한 결과 전달)
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        if (locationSource.onRequestPermissionsResult(requestCode, permissions, grantResults)) {
            if (!locationSource.isActivated) {
                // 권한이 거부되었을 경우 추적 모드를 None으로 설정
                naverMap.locationTrackingMode = LocationTrackingMode.None
            }
            return
        }
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
    }

    // 4. 지도가 준비되었을 때 호출되는 콜백
    override fun onMapReady(map: NaverMap) {
        naverMap = map
        isMapReady = true

        // 지도에 위치 소스 지정
        naverMap.locationSource = locationSource

        // 위치 추적 모드 설정 (내 위치 파란 점 표시 및 방향)
        naverMap.locationTrackingMode = LocationTrackingMode.Face

        // 파이어스토어 로딩이 이미 끝나 있으면 바로 마커를 찍는다.
        if (stores.isNotEmpty()) {
            addMarkersToMap()
        }
    }

    // BottomSheet 마커 생성 및 팝업
    private fun addMarkersToMap() {
        for (store in stores) {

            val marker = Marker()
            marker.position = LatLng(
                store.latitude,
                store.longitude
            )
            marker.map = naverMap

            marker.setOnClickListener {
                showBottomSheet(
                    store.name,
                    store.address,
                    store.description,
                    store.instagramUrl
                )
                true
            }
        }
    }

    // 마커를 눌렀을 때 아래에서 올라오는 가게 카드 (사진 + 이름/별점/거리 + #태그 + 북마크/인스타/상세 버튼)
    // 호출하는 쪽은 예전과 똑같이 이름/주소/설명/인스타 주소만 넘기면 되고,
    // 사진·태그·거리 같은 나머지는 같은 이름의 가게(stores)에서 찾아서 채운다.
    private fun showBottomSheet(title: String, address: String, desc: String, instagramUrl: String) {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.bottom_sheet_store_card, null)

        val store = stores.find { it.name == title }

        val txtTitle = view.findViewById<TextView>(R.id.txtTitle)
        txtTitle.text = title

        view.findViewById<TextView>(R.id.txtAddress).text = address

        val txtDesc = view.findViewById<TextView>(R.id.txtDesc)
        txtDesc.text = desc
        txtDesc.visibility = if (desc.isBlank()) View.GONE else View.VISIBLE

        // 상세 화면으로 이동 (이름 / 사진 / ">" 버튼 어디를 눌러도 같은 동작)
        val openDetail = {
            val intent = Intent(this, StoreDetailActivity::class.java)
            intent.putExtra("storeName", title)
            startActivity(intent)
        }
        txtTitle.setOnClickListener { openDetail() }
        view.findViewById<View>(R.id.layoutSheetPhoto).setOnClickListener { openDetail() }
        view.findViewById<ImageView>(R.id.btnSheetDetail).setOnClickListener { openDetail() }

        // 인스타 바로가기: 주소가 없으면 숨긴다.
        val btnInstagram = view.findViewById<ImageView>(R.id.btnInstagram)
        if (instagramUrl.isBlank()) {
            btnInstagram.visibility = View.GONE
        } else {
            btnInstagram.setOnClickListener {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(instagramUrl))
                startActivity(intent)
            }
        }

        // 가게 사진 (imageUrl이 있을 때만. 없으면 임시 아이콘이 그대로 보인다)
        if (store != null && store.imageUrl.isNotBlank()) {
            val ivPhoto = view.findViewById<ImageView>(R.id.ivSheetPhoto)
            ivPhoto.visibility = View.VISIBLE
            RemoteImage.load(ivPhoto, store.imageUrl)
        }

        // "당일 예약" 배지
        if (store != null && store.particularKeywords().isNotEmpty()) {
            view.findViewById<TextView>(R.id.txtSheetBadge).visibility = View.VISIBLE
        }

        // #태그 칩 ("레터링(문구만)" 처럼 괄호가 붙은 태그는 괄호 앞부분만, 최대 6개)
        if (store != null) {
            val tags = store.allTags()
                .map { it.substringBefore("(").substringBefore("（").trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(6)

            val layoutTags = view.findViewById<LinearLayout>(R.id.layoutSheetTags)
            for (tag in tags) {
                layoutTags.addView(makeSheetTagChip("#$tag"))
            }
            view.findViewById<View>(R.id.scrollSheetTags).visibility =
                if (tags.isEmpty()) View.GONE else View.VISIBLE
        }

        // 내 위치에서의 거리 (내 위치를 못 잡았으면 숨김)
        val txtDistance = view.findViewById<TextView>(R.id.txtSheetDistance)
        if (store != null && ::naverMap.isInitialized && naverMap.locationOverlay.isVisible) {
            val user = naverMap.locationOverlay.position
            val results = FloatArray(1)
            Location.distanceBetween(
                user.latitude, user.longitude,
                store.latitude, store.longitude,
                results
            )
            val meter = results[0]
            txtDistance.text =
                if (meter < 1000f) " · ${meter.toInt()}m"
                else String.format(Locale.US, " · %.1fkm", meter / 1000f)
            txtDistance.visibility = View.VISIBLE
        }

        // 평균 별점 (리뷰는 Firestore에서 불러온다)
        val txtRating = view.findViewById<TextView>(R.id.txtSheetRating)
        ReviewRepository.loadReviews(
            storeName = title,
            onComplete = { reviews ->
                if (reviews.isEmpty()) {
                    txtRating.setTextColor(Color.parseColor("#AAAAAA"))
                    txtRating.text = "아직 리뷰가 없어요"
                } else {
                    val average = reviews.map { it.rating }.average()
                    txtRating.setTextColor(Color.parseColor("#F5A623"))
                    txtRating.text =
                        String.format(Locale.US, "★ %.1f (%d)", average, reviews.size)
                }
            },
            onError = { }
        )

        // 북마크: 누를 때마다 저장 / 해제 (상세 화면과 같은 저장소를 쓴다)
        val btnBookmark = view.findViewById<ImageView>(R.id.btnSheetBookmark)
        val bookmarkPrefs = getSharedPreferences("bookmark", Context.MODE_PRIVATE)
        var bookmarked =
            bookmarkPrefs.getStringSet("stores", emptySet())?.contains(title) == true

        fun updateBookmarkIcon() {
            btnBookmark.setImageResource(
                if (bookmarked) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark_outline
            )
        }
        updateBookmarkIcon()

        btnBookmark.setOnClickListener {
            val saved = bookmarkPrefs.getStringSet("stores", mutableSetOf())
                ?.toMutableSet() ?: mutableSetOf()

            if (bookmarked) saved.remove(title) else saved.add(title)

            bookmarkPrefs.edit().putStringSet("stores", saved).apply()

            bookmarked = !bookmarked
            updateBookmarkIcon()

            Toast.makeText(
                this,
                if (bookmarked) "북마크 저장 완료" else "북마크 해제",
                Toast.LENGTH_SHORT
            ).show()
        }

        dialog.setContentView(view)

        // 시트 기본 배경을 투명하게 해서, 레이아웃의 둥근 흰 카드가 그대로 보이게 한다.
        (view.parent as? View)?.setBackgroundColor(Color.TRANSPARENT)

        dialog.show()
    }

    // #태그 칩 하나 만들기 (연한 분홍 배경 + 분홍 글씨)
    private fun makeSheetTagChip(label: String): TextView {
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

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

    //리스트뷰 사용 코드
    private fun isNearby(
        userLat: Double,
        userLng: Double,
        storeLat: Double,
        storeLng: Double,
        radiusMeter: Float = 1000f
    ): Boolean {

        val results = FloatArray(1)

        Location.distanceBetween(
            userLat, userLng,
            storeLat, storeLng,
            results
        )

        return results[0] <= radiusMeter
    }
    // 리스트뷰 사용 코드
    private fun showNearbyStoresWithDistance(
        list: List<Pair<CakeStore, Float>>
    ) {

        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(
            R.layout.bottom_sheet_nearby,
            null
        )

        val container =
            view.findViewById<LinearLayout>(R.id.storeContainer)

        container.removeAllViews()

        for ((store, distance) in list) {

            val itemView = layoutInflater.inflate(
                R.layout.item_nearby_store,
                container,
                false
            )

            val txtName =
                itemView.findViewById<TextView>(R.id.txtStoreName)

            val txtDistance =
                itemView.findViewById<TextView>(R.id.txtDistance)

            txtName.text = store.name

            txtDistance.text =
                "${String.format("%.1f", distance / 1000)} km"

            itemView.setOnClickListener {
                showBottomSheet(
                    store.name,
                    store.address,
                    store.description,
                    store.instagramUrl
                )
            }

            container.addView(itemView)
        }

        dialog.setContentView(view)
        dialog.show()
    }
    //리스트뷰 사용 코드
    private fun getDistanceMeter(
        userLat: Double,
        userLng: Double,
        storeLat: Double,
        storeLng: Double
    ): Float {

        val results = FloatArray(1)

        Location.distanceBetween(
            userLat, userLng,
            storeLat, storeLng,
            results
        )

        return results[0]
    }

}