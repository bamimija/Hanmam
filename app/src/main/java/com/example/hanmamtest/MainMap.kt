package com.example.hanmamtest

// 메인 지도 화면에서 '지도에 관한 것'만 따로 모은 파일.
// MainActivity 는 지도가 준비되면 MainMapController 를 만들고, 가게 목록이 오면 setStores 만 불러준다.
//
//  1단계
//  · 처음 화면: 내 위치를 가운데로 조금 확대(START_ZOOM)해서 시작한다.
//    위치 권한이 없거나 위치가 안 잡히면, 또는 처음 화면에 가게가 거의 없으면
//    가까운 가게 몇 곳(START_FIT_STORES)이 같이 보이게 넓혀서 시작한다.
//  · 가게 핀: 작은 분홍 핀(res/drawable/ic_map_pin.xml).
//    화면에 보이는 곳(+조금 넉넉하게)의 가게만 지도에 올리고, 지도를 옮기거나 줄였다가 멈추면 그 자리 가게로 다시 채운다.
//  · 많이 줄이면 네이버 지도 SDK 의 클러스터 기능(Clusterer)으로 가까운 핀을 묶어서 개수로 보여준다. 누르면 펼쳐지게 확대된다.
//  · 확대하면 핀 아래에 가게 이름이 나온다. 겹치는 이름은 알아서 숨는다.
//  2단계
//  · 더 확대하면 핀 대신 작은 대표 사진 + 가게 이름.
//    사진은 PC 검색 서버에서 받아서 Tailscale 이 켜져 있어야 보이고, 못 받으면 핀 그대로 둔다.
//  · 지도 전체에 연한 핑크빛을 얹고 살짝 밝게 한다. 가게 핀·이름·지도 글씨는 핑크 아래로 안 들어간다.
//  · 네이버 스타일 에디터에서 만든 지도 스타일을 쓰려면 MapLook.CUSTOM_STYLE_ID 에 My Style ID 를 넣는다.
//    넣으면 위의 연한 핑크·밝기는 저절로 꺼지고, 지도 색은 스타일 에디터에서 정한 대로 나온다.
//    에디터에서 Publish 한 색을 바로 보려고, 앱을 켤 때 폰에 저장된 지도 캐시를 비우고 스타일을 새로 받는다
//    (MapLook.REFRESH_STYLE_ON_START).
//
// 바텀시트, 검색·리스트뷰에서 가게를 골라 오는 흐름은 MainActivity 그대로다.
// 거기서는 카메라를 옮길 때만 moveToStore 를 부른다 (그 가게 핀이 보이게 조금 확대).
// 크기·확대 단계·색은 아래 MapLook 숫자만 바꾸면 된다.

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Shader
import android.location.Location
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.LruCache
import android.view.View
import com.naver.maps.geometry.LatLng
import com.naver.maps.geometry.LatLngBounds
import com.naver.maps.map.CameraUpdate
import com.naver.maps.map.LocationTrackingMode
import com.naver.maps.map.NaverMap
import com.naver.maps.map.NaverMapSdk
import com.naver.maps.map.clustering.ClusterMarkerInfo
import com.naver.maps.map.clustering.Clusterer
import com.naver.maps.map.clustering.ClusteringKey
import com.naver.maps.map.clustering.DefaultClusterMarkerUpdater
import com.naver.maps.map.clustering.DefaultLeafMarkerUpdater
import com.naver.maps.map.clustering.LeafMarkerInfo
import com.naver.maps.map.overlay.Marker
import com.naver.maps.map.overlay.Overlay
import com.naver.maps.map.overlay.OverlayImage
import com.naver.maps.map.overlay.PolygonOverlay
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.URL
import java.util.IdentityHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// 지도 화면 숫자들 (확대 단계는 네이버 지도 줌 레벨: 클수록 가까이)
object MapLook {
    const val START_ZOOM = 15.0            // 처음 화면 확대 정도
    const val START_MIN_STORES = 3         // 처음 화면에 가게가 이만큼도 안 보이면
    const val START_FIT_STORES = 5         // 가까운 가게 이만큼이 같이 보이게 넓힌다
    const val LOCATION_WAIT_MS = 4000L     // 내 위치를 이만큼 기다려도 안 오면 위치 없이 시작
    const val FAR_FROM_STORES_M = 30_000f  // 내 위치가 모든 가게와 이만큼(m) 넘게 멀면 위치 없이 시작할 때처럼
                                           // (예: 에뮬레이터 기본 위치가 미국이면 서울 쪽 가게부터 보여준다)
    const val STORE_ZOOM = 16.0            // 검색·리스트뷰에서 가게를 골라 왔을 때 최소 확대

    const val VIEW_MARGIN = 0.5            // 화면 밖으로 화면 크기의 이만큼 더 넉넉하게 가게를 올려둔다

    const val CLUSTER_MAX_ZOOM = 14        // 이 단계까지 가까운 핀을 묶는다 (15부터는 하나씩)
    const val CLUSTER_DISTANCE_DP = 40.0   // 화면에서 이만큼(dp)보다 가까운 핀끼리 묶는다

    const val PIN_WIDTH_DP = 22            // 핀 크기 (ic_map_pin 모양 그대로 줄여서)
    const val PIN_HEIGHT_DP = 28
    const val NAME_MIN_ZOOM = 15.0         // 이 단계부터 핀 아래에 가게 이름
    const val NAME_TEXT_DP = 12f

    // 2단계
    const val PHOTO_MARKERS = true         // 많이 확대하면 핀 대신 대표 사진 (끄려면 false)
    const val PHOTO_MIN_ZOOM = 17.0        // 이 단계부터 사진
    const val PHOTO_DP = 46                // 사진 칸 크기
    const val MAP_TINT_ON = true           // 지도에 연한 핑크빛 (끄려면 false)
    const val MAP_LIGHTNESS = 0.3f         // 지도 밝기 (0 = 원래, 1 = 하얗게) 0.2~0.4 사이에서 보기 좋은 값으로

    // 네이버 스타일 에디터에서 발행한 My Style ID. 따옴표 안에 붙여 넣으면 그 스타일로 그린다.
    // 비워두면("") 기본 지도 + 위의 연한 핑크·밝기, 넣으면 연한 핑크·밝기는 안 쓴다.
    const val CUSTOM_STYLE_ID = "6b631fe9-374d-47ad-8944-35de381633e1"   // dalpin-pink

    // 앱을 켤 때마다 지도 캐시를 비우고 스타일을 새로 받아온다 (에디터에서 바꾼 색을 바로 확인하려고).
    // 색을 다 정하면 false 로 바꿔도 된다. 그러면 켤 때 지도가 조금 더 빨리 뜬다.
    const val REFRESH_STYLE_ON_START = true

    val MAP_TINT = Color.argb(36, 236, 111, 134)     // 앱 분홍(#EC6F86)을 14% 정도로 얇게
    val PIN_COLOR = Color.parseColor("#EC6F86")      // ic_map_pin 과 같은 색 (사진 테두리)
    val CLUSTER_COLOR = Color.parseColor("#EC6F86")  // 묶음 동그라미
    val NAME_COLOR = Color.parseColor("#3A3A3A")     // 핀 아래 가게 이름
}

// 지도 화면 동작 전체: 첫 화면 카메라, 내 위치, 보이는 영역, 연한 핑크, 가게 핀(StoreMapMarkers)
class MainMapController(
    context: Context,
    private val naverMap: NaverMap,
    private val root: View,          // 지도가 깔린 화면 전체
    private val topCard: View,       // 지도 위 검색창 카드 (이 아래부터 '보이는 지도')
    private val bottomBar: View,     // 하단 메뉴 (이 위까지 '보이는 지도')
    onStoreClick: (CakeStore) -> Unit
) {
    private val density = context.resources.displayMetrics.density
    private val appContext = context.applicationContext
    private val markers = StoreMapMarkers(context, naverMap, onStoreClick)
    private val handler = Handler(Looper.getMainLooper())
    private val defaultCenter: LatLng = naverMap.cameraPosition.target   // 네이버 지도 기본 위치 (서울시청)

    private var stores: List<CakeStore> = emptyList()

    private var userLocation: LatLng? = null
    private var locationGaveUp = false            // 위치 권한이 없거나, 기다려도 위치가 안 옴
    private var startDone = false                 // 첫 화면을 내 위치(또는 고른 가게)로 맞춤
    private var startedWithoutLocation = false    // 위치 없이 먼저 맞춰둠 (나중에 위치가 오면 한 번 더 맞춘다)
    private var userMovedMap = false              // 사용자가 지도를 직접 움직였으면 첫 화면 맞추기는 안 한다

    private var padTop = -1
    private var padBottom = -1

    private var tint: PolygonOverlay? = null
    private var tintBox: DoubleArray? = null      // 핑크가 덮고 있는 범위 (남, 서, 북, 동)
    private val useCustomStyle = MapLook.CUSTOM_STYLE_ID.isNotBlank()   // 스타일 에디터 스타일을 쓰는지
    private var released = false                  // 화면이 닫혔는지 (캐시 비우기가 늦게 끝날 때 대비)
    private var styleApplied = false              // 스타일을 지도에 넣었는지
    private val applyStyleNow = Runnable { setCustomStyle() }

    private val giveUpLocation = Runnable {
        locationGaveUp = true
        tryStartCamera()
    }

    init {
        // 지도 위 기본 버튼: 피그마처럼 +/- 확대 버튼과 축척 막대는 끈다.
        // (네이버 로고는 가리면 안 돼서 그대로 두고, 아래 여백 덕분에 하단 메뉴 위에 보인다)
        naverMap.uiSettings.isZoomControlEnabled = false
        naverMap.uiSettings.isScaleBarEnabled = false

        // 내 위치: 파란 점은 계속 따라 움직이고, 지도는 처음 한 번만 내 위치로 옮긴다.
        // (위치 권한이 없으면 여기서 권한을 물어본다. 거부하면 MainActivity 가 onLocationUnavailable 을 부른다)
        naverMap.locationTrackingMode = LocationTrackingMode.NoFollow
        naverMap.addOnLocationChangeListener { location ->
            val first = userLocation == null
            userLocation = LatLng(location.latitude, location.longitude)
            if (first) tryStartCamera()
        }
        handler.postDelayed(giveUpLocation, MapLook.LOCATION_WAIT_MS)

        naverMap.addOnCameraChangeListener { reason, _ ->
            if (reason == CameraUpdate.REASON_GESTURE || reason == CameraUpdate.REASON_CONTROL) {
                userMovedMap = true
            }
            markers.updateZoom(naverMap.cameraPosition.zoom)
            updateTint()
        }
        // 지도를 옮기거나 줄였다가 멈추면 그 영역 가게로 다시 채운다
        naverMap.addOnCameraIdleListener {
            markers.refresh()
            updateTint()
        }

        // 2단계: 지도 색
        //  - 스타일 에디터 스타일(CUSTOM_STYLE_ID)이 있으면 그 스타일로 그린다 (연한 핑크·밝기는 안 씀)
        //  - 없으면 기본 지도에 밝기 + 연한 핑크
        if (useCustomStyle) {
            applyCustomStyle()
        } else {
            naverMap.lightness = MapLook.MAP_LIGHTNESS
            updateTint()
        }

        // 검색창 아래 ~ 하단 메뉴 위만 '보이는 지도'로 친다
        // (가운데 맞추기, 가게 몇 곳 보이게 넓히기, 네이버 로고 위치가 이 기준을 따른다)
        root.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateContentPadding() }
        updateContentPadding()
    }

    // 파이어스토어에서 가게 목록이 오면
    fun setStores(list: List<CakeStore>) {
        // 좌표가 없는(0, 0) 가게는 지도에 안 올린다
        stores = list.filter { it.latitude != 0.0 || it.longitude != 0.0 }
        markers.setStores(stores)
        tryStartCamera()
    }

    // 위치 권한을 거부했을 때 (MainActivity.onRequestPermissionsResult)
    fun onLocationUnavailable() {
        handler.removeCallbacks(giveUpLocation)
        locationGaveUp = true
        tryStartCamera()
    }

    // 검색 결과·리스트뷰·검색창 자동완성에서 가게를 골라 지도로 올 때: 그 가게로 이동 (핀이 보이게 조금 확대)
    fun moveToStore(store: CakeStore) {
        startDone = true   // 첫 화면 맞추기가 나중에 이 자리를 덮어쓰지 않게
        handler.removeCallbacks(giveUpLocation)
        val zoom = max(naverMap.cameraPosition.zoom, MapLook.STORE_ZOOM)
        naverMap.moveCamera(CameraUpdate.scrollAndZoomTo(LatLng(store.latitude, store.longitude), zoom))
        markers.refresh()
        markers.updateZoom(naverMap.cameraPosition.zoom)
        updateTint()
    }

    fun release() {
        released = true
        handler.removeCallbacks(giveUpLocation)
        handler.removeCallbacks(applyStyleNow)
        markers.release()
    }

    // 스타일 에디터 스타일 적용.
    // REFRESH_STYLE_ON_START 면 폰에 저장된 지도 캐시를 먼저 비우고, 다 비운 뒤에 스타일을 새로 받아온다.
    private fun applyCustomStyle() {
        if (!MapLook.REFRESH_STYLE_ON_START) {
            setCustomStyle()
            return
        }
        // 혹시 캐시 비우기가 오래 걸리면 3초 뒤엔 그냥 스타일을 넣는다 (지도 색이 기본으로 남지 않게)
        handler.postDelayed(applyStyleNow, 3000)
        NaverMapSdk.getInstance(appContext).flushCache {
            handler.post { setCustomStyle() }
        }
    }

    private fun setCustomStyle() {
        if (released || styleApplied) return
        styleApplied = true
        handler.removeCallbacks(applyStyleNow)
        naverMap.customStyleId = MapLook.CUSTOM_STYLE_ID
    }

    // 첫 화면 맞추기: 가게 목록과 내 위치(또는 '위치 없음')가 둘 다 정해지면 한 번
    private fun tryStartCamera() {
        if (startDone || userMovedMap || stores.isEmpty()) return
        val user = userLocation
        if (user != null) {
            startDone = true
            handler.removeCallbacks(giveUpLocation)
            val nearest = stores.minOf { distanceMeter(user, it) }
            moveStartCamera(if (nearest <= MapLook.FAR_FROM_STORES_M) user else defaultCenter)
        } else if (locationGaveUp && !startedWithoutLocation) {
            // 위치 없이: 네이버 기본 위치(서울시청) 근처 가게 몇 곳이 보이게
            startedWithoutLocation = true
            moveStartCamera(defaultCenter)
        }
    }

    private fun moveStartCamera(center: LatLng) {
        naverMap.moveCamera(CameraUpdate.scrollAndZoomTo(center, MapLook.START_ZOOM))

        val view = naverMap.contentBounds
        val visible = stores.count { inBounds(view, it.latitude, it.longitude) }
        if (visible < MapLook.START_MIN_STORES) {
            // 근처에 가게가 거의 없으면: 가까운 가게 몇 곳이 같이 보이게 넓힌다
            val nearest = stores.sortedBy { distanceMeter(center, it) }.take(MapLook.START_FIT_STORES)
            if (nearest.isNotEmpty()) {
                val bounds = LatLngBounds.Builder().include(center)
                nearest.forEach { bounds.include(LatLng(it.latitude, it.longitude)) }
                naverMap.moveCamera(CameraUpdate.fitBounds(bounds.build(), dp(40)))
            }
        }

        markers.refresh()
        markers.updateZoom(naverMap.cameraPosition.zoom)
        updateTint()
    }

    private fun updateContentPadding() {
        if (root.height == 0) return
        val rootPos = IntArray(2).also { root.getLocationInWindow(it) }
        val cardPos = IntArray(2).also { topCard.getLocationInWindow(it) }
        val barPos = IntArray(2).also { bottomBar.getLocationInWindow(it) }

        val top = (cardPos[1] - rootPos[1] + topCard.height + dp(8)).coerceIn(0, root.height / 2)
        val bottom = (rootPos[1] + root.height - barPos[1]).coerceIn(0, root.height / 2)
        if (top == padTop && bottom == padBottom) return
        padTop = top
        padBottom = bottom
        naverMap.setContentPadding(0, top, 0, bottom, true)
        markers.refresh()
    }

    // 연한 핑크: 화면보다 넉넉하게(사방으로 화면 크기만큼) 덮는 반투명 도형을 하나 깔고,
    // 화면이 그 밖으로 나가면 다시 덮는다. 도형은 지도 글씨·가게 핀 아래, 지도 바탕 위에 그려진다.
    private fun updateTint() {
        if (!MapLook.MAP_TINT_ON || useCustomStyle) return
        val covering = naverMap.coveringBounds
        val sw = covering.southWest
        val ne = covering.northEast
        val box = tintBox
        if (box != null && sw.latitude >= box[0] && sw.longitude >= box[1] &&
            ne.latitude <= box[2] && ne.longitude <= box[3]
        ) return

        val height = ne.latitude - sw.latitude
        val width = ne.longitude - sw.longitude
        val south = (sw.latitude - height).coerceAtLeast(-85.0)
        val west = (sw.longitude - width).coerceAtLeast(-180.0)
        val north = (ne.latitude + height).coerceAtMost(85.0)
        val east = (ne.longitude + width).coerceAtMost(180.0)
        tintBox = doubleArrayOf(south, west, north, east)
        val coords = listOf(
            LatLng(south, west), LatLng(north, west), LatLng(north, east), LatLng(south, east)
        )

        val polygon = tint
        if (polygon == null) {
            tint = PolygonOverlay().apply {
                this.coords = coords
                color = MapLook.MAP_TINT
                outlineWidth = 0
                map = naverMap
            }
        } else {
            polygon.coords = coords
        }
    }

    private fun inBounds(bounds: LatLngBounds, lat: Double, lng: Double): Boolean {
        val sw = bounds.southWest
        val ne = bounds.northEast
        return lat >= sw.latitude && lat <= ne.latitude && lng >= sw.longitude && lng <= ne.longitude
    }

    private fun distanceMeter(from: LatLng, store: CakeStore): Float {
        val result = FloatArray(1)
        Location.distanceBetween(from.latitude, from.longitude, store.latitude, store.longitude, result)
        return result[0]
    }

    private fun dp(value: Int): Int = (value * density).roundToInt()
}

// 지도 위 가게 핀: 화면 근처 가게만 클러스터러에 넣고, 클러스터러가 묶음/핀을 그린다.
// 핀 모양·이름·사진은 아래 styleLeaf, 묶음 모양은 styleCluster 에서 정한다.
class StoreMapMarkers(
    private val context: Context,
    private val naverMap: NaverMap,
    private val onStoreClick: (CakeStore) -> Unit
) {
    // 클러스터러에 넣는 가게 하나 (같은 이름이면 같은 가게)
    private class StoreKey(val name: String, private val pos: LatLng) : ClusteringKey {
        override fun getPosition(): LatLng = pos
        override fun equals(other: Any?): Boolean = other is StoreKey && other.name == name
        override fun hashCode(): Int = name.hashCode()
    }

    // 핀 그림 + 크기(px)
    private class MarkerIcon(val image: OverlayImage, val width: Int, val height: Int)

    private val density = context.resources.displayMetrics.density
    private val main = Handler(Looper.getMainLooper())

    private var byName: Map<String, CakeStore> = emptyMap()
    private var stores: List<CakeStore> = emptyList()
    private val shown = HashMap<String, StoreKey>()              // 지금 지도(클러스터러)에 올라간 가게
    private val leafMarker = HashMap<String, Marker>()           // 가게 이름 → 그 가게를 그리는 핀
    private val markerStore = IdentityHashMap<Marker, String>()  // 핀 → 가게 이름 (핀은 클러스터러가 돌려 쓴다)

    private var photoMode = false
    private val loading = HashSet<String>()
    private val failedAt = HashMap<String, Long>()
    private var released = false

    private val pin: MarkerIcon = makePin()
    private val clusterIcons = HashMap<Int, MarkerIcon>()

    private val clusterer: Clusterer<StoreKey> = Clusterer.Builder<StoreKey>()
        .screenDistance(MapLook.CLUSTER_DISTANCE_DP)
        .maxZoom(MapLook.CLUSTER_MAX_ZOOM)
        .clusterMarkerUpdater(object : DefaultClusterMarkerUpdater() {
            override fun updateClusterMarker(info: ClusterMarkerInfo, marker: Marker) {
                // 기본: 개수 글자를 가운데에, 누르면 펼쳐지게 확대
                super.updateClusterMarker(info, marker)
                styleCluster(info, marker)
            }
        })
        .leafMarkerUpdater(object : DefaultLeafMarkerUpdater() {
            override fun updateLeafMarker(info: LeafMarkerInfo, marker: Marker) {
                super.updateLeafMarker(info, marker)
                styleLeaf(info, marker)
            }
        })
        .build()

    init {
        clusterer.map = naverMap
    }

    fun setStores(list: List<CakeStore>) {
        stores = list
        byName = list.associateBy { it.name }
        refresh()
    }

    // 화면에 보이는 곳(+VIEW_MARGIN)의 가게만 클러스터러에 남기고, 새로 들어온 가게를 넣는다
    fun refresh() {
        if (released || stores.isEmpty()) return
        val view = naverMap.contentBounds
        val sw = view.southWest
        val ne = view.northEast
        val latPad = (ne.latitude - sw.latitude) * MapLook.VIEW_MARGIN
        val lngPad = (ne.longitude - sw.longitude) * MapLook.VIEW_MARGIN
        val south = sw.latitude - latPad
        val north = ne.latitude + latPad
        val west = sw.longitude - lngPad
        val east = ne.longitude + lngPad

        val inArea = HashMap<String, CakeStore>()
        for (store in stores) {
            if (store.latitude in south..north && store.longitude in west..east) {
                inArea[store.name] = store
            }
        }

        val gone = shown.keys.filter { it !in inArea }
        if (gone.isNotEmpty()) {
            clusterer.removeAll(gone.mapNotNull { shown.remove(it) })
            gone.forEach { leafMarker.remove(it) }
        }

        val added = HashMap<StoreKey, CakeStore>()
        for ((name, store) in inArea) {
            if (name in shown) continue
            val key = StoreKey(name, LatLng(store.latitude, store.longitude))
            shown[name] = key
            added[key] = store
        }
        if (added.isNotEmpty()) clusterer.addAll(added)
    }

    // 확대 단계가 사진 단계를 넘나들면 지금 보이는 핀들을 사진/핀으로 바꾼다
    fun updateZoom(zoom: Double) {
        val on = MapLook.PHOTO_MARKERS && zoom >= MapLook.PHOTO_MIN_ZOOM
        if (on == photoMode) return
        photoMode = on
        for ((name, marker) in leafMarker) {
            if (markerStore[marker] != name || marker.map == null) continue
            val store = byName[name] ?: continue
            setIcon(marker, iconFor(store))
        }
    }

    fun release() {
        released = true
    }

    // 가게 하나 (핀 또는 사진 + 아래 가게 이름)
    private fun styleLeaf(info: LeafMarkerInfo, marker: Marker) {
        val store = info.tag as? CakeStore ?: return
        markerStore[marker] = store.name
        leafMarker[store.name] = marker

        setIcon(marker, iconFor(store))
        marker.anchor = PointF(0.5f, 1f)              // 핀 끝(사진 꼬리 끝)이 가게 위치
        marker.zIndex = 0
        marker.captionText = store.name
        marker.captionTextSize = MapLook.NAME_TEXT_DP
        marker.captionColor = MapLook.NAME_COLOR
        marker.captionHaloColor = Color.WHITE
        marker.captionMinZoom = MapLook.NAME_MIN_ZOOM  // 확대했을 때만 이름
        marker.isHideCollidedCaptions = true           // 이름끼리 겹치면 하나만
        marker.isHideCollidedSymbols = true            // 핀과 겹치는 지도 글씨(가게·지하철 이름 등)는 숨김
        marker.onClickListener = Overlay.OnClickListener {
            onStoreClick(store)
            true
        }
    }

    // 묶음 (분홍 동그라미 + 개수)
    private fun styleCluster(info: ClusterMarkerInfo, marker: Marker) {
        markerStore.remove(marker)
        setIcon(marker, clusterIcon(info.size))
        marker.zIndex = 1
        marker.captionTextSize = 13f
        marker.captionMinZoom = 0.0                    // 가게 핀으로 쓰이던 마커를 돌려 써도 개수는 항상 보이게
        marker.isHideCollidedCaptions = false
        marker.isHideCollidedSymbols = true
    }

    private fun setIcon(marker: Marker, icon: MarkerIcon) {
        marker.icon = icon.image
        marker.width = icon.width
        marker.height = icon.height
    }

    private fun iconFor(store: CakeStore): MarkerIcon {
        if (!photoMode) return pin
        photoCache.get(store.name)?.let { return it }
        requestPhoto(store)
        return pin   // 사진이 오기 전이나 못 받으면 핀
    }

    private fun onPhotoReady(name: String) {
        if (released || !photoMode) return
        val marker = leafMarker[name] ?: return
        if (markerStore[marker] != name || marker.map == null) return
        val icon = photoCache.get(name) ?: return
        setIcon(marker, icon)
    }

    // ---- 그림 만들기 ----

    private fun makePin(): MarkerIcon {
        val w = (MapLook.PIN_WIDTH_DP * density).roundToInt()
        val h = (MapLook.PIN_HEIGHT_DP * density).roundToInt()
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val drawable = context.getDrawable(R.drawable.ic_map_pin)
        if (drawable != null) {
            drawable.setBounds(0, 0, w, h)
            drawable.draw(canvas)
        } else {
            canvas.drawCircle(w / 2f, w / 2f, w / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = MapLook.PIN_COLOR })
        }
        return MarkerIcon(OverlayImage.fromBitmap(bitmap), w, h)
    }

    private fun clusterIcon(count: Int): MarkerIcon {
        val sizeDp = when {
            count < 10 -> 34
            count < 50 -> 40
            else -> 46
        }
        return clusterIcons.getOrPut(sizeDp) {
            val size = (sizeDp * density).roundToInt()
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val c = size / 2f
            val inner = c - 4 * density
            // 바깥 연한 테 + 분홍 동그라미 + 흰 줄
            canvas.drawCircle(c, c, c, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = MapLook.CLUSTER_COLOR
                alpha = 70
            })
            canvas.drawCircle(c, c, inner, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = MapLook.CLUSTER_COLOR })
            canvas.drawCircle(c, c, inner - density, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = 1.5f * density
            })
            MarkerIcon(OverlayImage.fromBitmap(bitmap), size, size)
        }
    }

    // ---- 2단계: 대표 사진 핀 ----

    // 사진은 작은 사진(정사각형) 첫 장, 없으면 큰 대표 사진 가운데를 잘라서 쓴다
    private fun requestPhoto(store: CakeStore) {
        val name = store.name
        if (name in loading) return
        val url = store.photoUrls.firstOrNull { it.isNotBlank() } ?: store.imageUrl
        if (url.isBlank()) return
        val now = SystemClock.elapsedRealtime()
        if (now < serverDownUntil) return
        val failed = failedAt[name]
        if (failed != null && now - failed < RETRY_MS) return

        loading += name
        val sizePx = (MapLook.PHOTO_DP * density).roundToInt()
        val density = this.density
        photoPool.execute {
            var bitmap: Bitmap? = null
            try {
                val photo = downloadPhoto(url, sizePx)
                if (photo != null) {
                    bitmap = drawPhotoPin(photo, density)
                    photo.recycle()
                }
            } catch (e: Exception) {
                // 서버가 꺼져 있거나 Tailscale 이 꺼져 있으면 잠깐 쉬었다가 다시 시도
                if (e is ConnectException || e is SocketTimeoutException || e is NoRouteToHostException) {
                    serverDownUntil = SystemClock.elapsedRealtime() + RETRY_MS
                }
            }
            val result = bitmap
            main.post {
                loading -= name
                if (result == null) {
                    failedAt[name] = SystemClock.elapsedRealtime()
                } else {
                    photoCache.put(name, MarkerIcon(OverlayImage.fromBitmap(result), result.width, result.height))
                    onPhotoReady(name)
                }
            }
        }
    }

    private fun downloadPhoto(url: String, sizePx: Int): Bitmap? {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 5_000
        conn.readTimeout = 10_000
        val bytes = try {
            conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        // 사진 칸 크기의 2배 정도까지만 줄여서 읽는다
        var sample = 1
        while (min(bounds.outWidth, bounds.outHeight) / (sample * 2) >= sizePx * 2) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    // 분홍 테두리 둥근 사진 + 아래 꼬리 (꼬리 끝이 가게 위치)
    private fun drawPhotoPin(photo: Bitmap, density: Float): Bitmap {
        val box = (MapLook.PHOTO_DP * density).roundToInt()
        val tail = (7 * density).roundToInt()
        val border = 2.5f * density
        val radius = 12f * density

        val bitmap = Bitmap.createBitmap(box, box + tail, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = MapLook.PIN_COLOR }
        canvas.drawRoundRect(RectF(0f, 0f, box.toFloat(), box.toFloat()), radius, radius, frame)
        canvas.drawPath(Path().apply {
            moveTo(box / 2f - tail, box - 1f)
            lineTo(box / 2f + tail, box - 1f)
            lineTo(box / 2f, (box + tail).toFloat())
            close()
        }, frame)

        // 사진 가운데를 정사각형으로 잘라 안쪽 둥근 네모에 채운다
        val inner = RectF(border, border, box - border, box - border)
        val side = min(photo.width, photo.height).toFloat()
        val scale = inner.width() / side
        val shader = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        shader.setLocalMatrix(Matrix().apply {
            setScale(scale, scale)
            postTranslate(
                inner.left - (photo.width - side) / 2f * scale,
                inner.top - (photo.height - side) / 2f * scale
            )
        })
        val photoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { this.shader = shader }
        canvas.drawRoundRect(inner, radius - border, radius - border, photoPaint)
        return bitmap
    }

    private companion object {
        const val RETRY_MS = 60_000L   // 사진을 못 받으면 1분 뒤에 다시 시도

        // 사진 핀은 앱이 켜져 있는 동안 재사용 (가게 이름 → 사진 핀)
        val photoCache = LruCache<String, MarkerIcon>(60)
        val photoPool: ExecutorService = Executors.newFixedThreadPool(2)

        @Volatile
        var serverDownUntil = 0L
    }
}
