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


class MainActivity : AppCompatActivity(), OnMapReadyCallback {

    private lateinit var naverMap: NaverMap
    private lateinit var locationSource: FusedLocationSource

    //간단한 검색창
    private lateinit var searchBar: AutoCompleteTextView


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

    //케이크 가게 마커
    private val stores = listOf(
        CakeStore(
            "카페하이웨스트 익선점",
            "서울 종로구 돈화문로11다길 18",
            "당일예약이 가능한 레터링(문구 전용) 케이크 전문점",
            37.573120,
            126.990708,
            "https://www.instagram.com/cafe_highwaist/"
        ),
        CakeStore(
            "바이미디저트",
            "서울 종로구 대명1길 13 2층",
            "일부 디자인 한정, 당일 예약이 가능한 레터링/디자인 케이크 전문점",
            37.582956,
            127.000789,
            "https://www.instagram.com/byme_dessert/"
        ),
        CakeStore(
            "라따뚜이케이크",
            "서울 성동구 무학로 33 152동 1층 B106-1호",
            "레터링/디자인 케이크 전문점",
            37.568573,
            127.027965,
            "https://www.instagram.com/ratatou_lee_cake"
        ),
        CakeStore(
            "타이파 카페",
            "서울 성동구 마조로 24 지하1층",
            "일부 디자인 한정, 당일 예약이 가능한 레터링/디자인 케이크 전문점",
            37.559845,
            127.041276,
            "https://www.instagram.com/typababy.kr"
        ),
        CakeStore(
            "웨스턴챕터",
            "서울 성동구 서울숲2길 12-8 2층",
            "다양한 맛의 당일 예약이 가능한 레터링(문구 전용) 케이크 전문점",
            37.547147,
            127.039773,
            "https://www.instagram.com/westernchapter/"
        ),
        CakeStore(
            "케익다방 성수점",
            "서울 성동구 연무장9길 10-1 2층 202호",
            "일부 디자인 한정, 당일 예약이 가능한 레터링/디자인 케이크 전문점",
            37.543133,
            127.056166,
            "https://www.instagram.com/cakedabang_ss"
        ),
        CakeStore(
            "어썸스윗 성수",
            "서울 성동구 뚝섬로 409 3층",
            "당일 예약이 가능한 레터링 케이크 전문점",
            37.538672,
            127.056136,
            "https://www.instagram.com/awesome_sweet_"
        ),
        CakeStore(
            "케익다방 건대본점",
            "서울 광진구 동일로20길 83 201호",
            "일부 디자인 한정, 당일 예약이 가능한 레터링/디자인 케이크 전문점",
            37.540165,
            127.068122,
            "https://www.instagram.com/cakedabang"
        ),
        CakeStore(
            "리피케이크 건대점",
            "서울 광진구 능동로3라길 13 1층 102호",
            "레터링/디자인 케이크 전문점",
            37.534595,
            127.064844,
            "https://www.instagram.com/leafy_cake"
        )

    )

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

        val storeNames = stores.map {
            it.name
        }


        val adapter = ArrayAdapter(
            this,
            android.R.layout.simple_dropdown_item_1line,
            storeNames
        )


        searchBar.setAdapter(adapter)

        searchBar.setOnItemClickListener { _, _, position, _ ->


            val selectedName =
                storeNames[position]


            val store =
                stores.find {
                    it.name == selectedName
                }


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

        //하단 바
        val bottomNav = findViewById<BottomNavigationView>(R.id.bottomNavigation)

        bottomNav.setOnItemSelectedListener {

            when (it.itemId) {

                R.id.nav_home -> {
                    true
                }

                R.id.nav_search -> {
                    val intent = Intent(this, SearchActivity::class.java)
                    startActivity(intent)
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

        // 지도에 위치 소스 지정
        naverMap.locationSource = locationSource

        // 위치 추적 모드 설정 (내 위치 파란 점 표시 및 방향)
        naverMap.locationTrackingMode = LocationTrackingMode.Face


        //BottomSheet 마커생성 및 팝업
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

