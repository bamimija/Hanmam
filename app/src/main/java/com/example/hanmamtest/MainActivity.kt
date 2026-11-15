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
import android.widget.AutoCompleteTextView
import android.widget.ArrayAdapter
import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import com.example.hanmamtest.R
import android.util.Log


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

        val storeName =
            intent.getStringExtra("storeName")

        //검색바
        searchBar = findViewById(R.id.searchBar)

        //하단 바
        val bottomNav = findViewById<BottomNavigationView>(R.id.bottomNavigation)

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
                    true
                }

                R.id.nav_favorite -> {

                    startActivity(
                        Intent(
                            this,
                            FavoriteActivity::class.java
                        )
                    )

                    true
                }

                R.id.nav_profile -> {
                    startActivity(
                        Intent(this, MyPageActivity::class.java)
                    )
                    true
                }

                else -> false

            }
        }

        val btnNearby = findViewById<Button>(R.id.btnNearby)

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
        val storeNames = stores.map { it.name }

        val adapter = ArrayAdapter(
            this,
            android.R.layout.simple_dropdown_item_1line,
            storeNames
        )

        searchBar.setAdapter(adapter)

        searchBar.setOnItemClickListener { parent, _, position, _ ->

            // position은 "걸러진 목록" 기준 순서라서 storeNames[position]으로 찾으면
            // 엉뚱한 가게가 나온다. 눌린 항목의 이름을 어댑터에서 직접 가져온다.
            val selectedName = parent.getItemAtPosition(position) as String

            val store = stores.find { it.name == selectedName }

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

    // 인스타 있는 버전 (마커 클릭용)
    private fun showBottomSheet(title: String, address: String, desc: String, instagramUrl: String) {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.bottom_sheet_store, null)

        val txtTitle = view.findViewById<TextView>(R.id.txtTitle)

        txtTitle.text = title

        txtTitle.setOnClickListener {

            val intent = Intent(
                this,
                StoreDetailActivity::class.java
            )

            intent.putExtra("storeName", title)

            startActivity(intent)
        }

        view.findViewById<TextView>(R.id.txtAddress).text = address
        view.findViewById<TextView>(R.id.txtDesc).text = desc

        view.findViewById<Button>(R.id.btnInstagram).setOnClickListener {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(instagramUrl))
            startActivity(intent)
        }

        dialog.setContentView(view)
        dialog.show()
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