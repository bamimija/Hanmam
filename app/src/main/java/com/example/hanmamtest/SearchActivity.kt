package com.example.hanmamtest

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.location.Location
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.Spannable
import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.bottomsheet.BottomSheetDialog
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// 최근 검색어 하나 (폰에 저장하는 형식은 예전과 같다)
data class SearchHistoryItem(
    val keyword: String,
    val date: String
)

// 자동완성 한 줄: 키워드(검색어) 또는 장소(가게)
sealed class SuggestionItem {
    data class Keyword(val text: String) : SuggestionItem()
    data class Place(val store: CakeStore) : SuggestionItem()
}

// 입력 중에 보여주는 자동완성 RecyclerView 어댑터 (네이버 지도처럼 키워드 / 장소를 나눠서 보여준다)
// - 키워드 줄: 돋보기 아이콘 + 단어. 누르면 그 단어로 검색한 결과 목록으로 간다.
// - 장소 줄: 핀 아이콘 + 가게 이름 + 종류 + 주소. 누르면 바로 그 가게로 이동한다(지도).
// 입력한 글자와 일치하는 부분은 분홍색으로 표시한다.
class SuggestionAdapter(
    private var items: List<SuggestionItem>,
    private var query: String,
    private val onKeywordClick: (String) -> Unit,
    private val onPlaceClick: (CakeStore) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        private const val TYPE_KEYWORD = 0
        private const val TYPE_PLACE = 1
    }

    class KeywordViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvSuggestion: TextView = view.findViewById(R.id.tvSuggestion)
    }

    class PlaceViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvName: TextView = view.findViewById(R.id.tvPlaceName)
        val tvCategory: TextView = view.findViewById(R.id.tvPlaceCategory)
        val tvAddress: TextView = view.findViewById(R.id.tvPlaceAddress)
    }

    override fun getItemViewType(position: Int): Int {
        return when (items[position]) {
            is SuggestionItem.Keyword -> TYPE_KEYWORD
            is SuggestionItem.Place -> TYPE_PLACE
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)

        return if (viewType == TYPE_KEYWORD) {
            KeywordViewHolder(inflater.inflate(R.layout.item_suggestion, parent, false))
        } else {
            PlaceViewHolder(inflater.inflate(R.layout.item_suggestion_place, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = items[position]) {
            is SuggestionItem.Keyword -> {
                val keywordHolder = holder as KeywordViewHolder
                keywordHolder.tvSuggestion.text = highlight(item.text)
                keywordHolder.itemView.setOnClickListener { onKeywordClick(item.text) }
            }
            is SuggestionItem.Place -> {
                val placeHolder = holder as PlaceViewHolder
                placeHolder.tvName.text = highlight(item.store.name)
                placeHolder.tvCategory.text = item.store.cakeTypes.joinToString(",")
                placeHolder.tvAddress.text = item.store.address
                placeHolder.itemView.setOnClickListener { onPlaceClick(item.store) }
            }
        }
    }

    override fun getItemCount(): Int = items.size

    // 입력한 글자와 일치하는 부분만 분홍색으로 만든다. (띄어쓰기는 무시하고 찾는다)
    private fun highlight(text: String): SpannableString {
        val spannable = SpannableString(text)

        val normQuery = query.replace(" ", "")
        if (normQuery.isEmpty()) return spannable

        // 띄어쓰기를 뺀 글자들이 원래 문장 어디에 있었는지 위치를 기억해둔다.
        val positions = text.indices.filter { text[it] != ' ' }
        val normalized = positions.map { text[it] }.joinToString("")

        val idx = normalized.indexOf(normQuery, ignoreCase = true)
        if (idx >= 0) {
            val start = positions[idx]
            val end = positions[idx + normQuery.length - 1] + 1
            spannable.setSpan(
                ForegroundColorSpan(SearchColors.PINK),
                start,
                end,
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        return spannable
    }

    fun updateItems(newItems: List<SuggestionItem>, newQuery: String) {
        items = newItems
        query = newQuery
        notifyDataSetChanged()
    }
}

// 글자 검색 결과(가게 카드 목록) 어댑터. 카드 모양은 SearchCards.kt 의 StoreCardHolder
class SearchResultAdapter(
    private val onItemClick: (CakeStore) -> Unit,
    private val distanceOf: (CakeStore) -> Float?
) : RecyclerView.Adapter<StoreCardHolder>() {

    private var items: List<CakeStore> = emptyList()
    private var query = ""
    private var preferTags: Set<String> = emptySet()   // 고른 필터 키워드 (카드 #태그에서 먼저 보여줌)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): StoreCardHolder =
        StoreCardHolder.create(parent)

    override fun onBindViewHolder(holder: StoreCardHolder, position: Int) {
        val store = items[position]
        holder.bind(
            name = store.name,
            store = store,
            photoUrl = store.imageUrl,
            tags = StoreCardHolder.storeTags(store, query, preferTags),
            distance = distanceOf(store),
            onClick = { onItemClick(store) }
        )
    }

    override fun getItemCount(): Int = items.size

    // 검색할 때마다 결과 목록을 새로 갈아끼운다.
    fun updateItems(newItems: List<CakeStore>, newQuery: String, newPreferTags: Set<String>) {
        items = newItems
        query = newQuery
        preferTags = newPreferTags
        notifyDataSetChanged()
    }
}

// 검색 화면 Activity (피그마 기준)
//  · 처음 화면: 케이크 사진으로 찾기 카드 + 최근 검색어 칩 + 인기 검색 키워드 칩 + [키워드 고르기]
//              키워드 칩을 누르거나 [키워드 고르기]에서 고르면 글자 없이 키워드만으로 바로 결과
//  · 입력 중  : 자동완성 (키워드 / 가게)
//  · 결과     : [필터] · 고른 키워드("도시락 ✕") · 연관 칩 + 결과 N개 + 추천순/거리순 + 가게 카드
//              글자 검색 결과의 연관 칩은 그 단어로 다시 검색, 키워드만 고른 결과의 #칩은 키워드를 하나 더 골라 좁힌다
//  · 사진 검색: 검색창 오른쪽 카메라 버튼이나 '케이크 사진으로 찾기' 카드 → 사진 선택 / 카메라로 촬영
//              → 같은 결과 자리에 '올린 사진 + 이 사진과 비슷한 가게' + 같은 모양의 가게 카드 (PhotoSearch.kt)
//  · 가게 카드를 누르면 상세 화면, 자동완성의 가게 줄을 누르면 지도로 돌아가서 그 가게를 보여준다.
class SearchActivity : AppCompatActivity() {

    // 화면 상태: 처음 / 입력 중(자동완성) / 글자 검색 결과 / 사진 검색 결과
    private enum class Screen { HOME, SUGGESTIONS, RESULTS, PHOTO }

    companion object {
        private const val KEY_CAMERA_URI = "cameraUri"
        private const val MAX_HISTORY = 20        // 폰에 남기는 최근 검색어 수
        private const val MAX_RECENT_CHIPS = 10   // 처음 화면에 보여주는 최근 검색어 수
        private const val MAX_POPULAR = 10        // 인기 검색 키워드 수
        private const val MAX_RELATED = 8         // 연관 검색어 수
    }

    private var screen = Screen.HOME

    // 코드에서 검색창 글자를 바꿀 때(setText) 자동완성이 다시 뜨지 않도록 막는 플래그
    private var suppressTextWatcher = false

    // 마지막으로 검색 완료한 검색어
    private var searchedKeyword = ""

    // 내 위치 (지도 화면에서 넘겨받는다. 위치를 못 잡았으면 null)
    private var userLat: Double? = null
    private var userLng: Double? = null

    // 정렬 방식: false = 추천순(검색어와 이름이 잘 맞는 순), true = 거리순
    private var sortByDistance = false

    // 지도 화면의 검색창에서 키워드를 눌러 들어왔을 때, 바로 검색할 키워드
    private var initialKeyword: String? = null
    private var initialSearchDone = false

    // 지도 화면의 필터 아이콘으로 들어왔을 때, 필터 화면을 바로 열지 여부
    private var openFilterOnStart = false

    // 지도 화면에서 키워드·필터로 바로 들어와 아직 다른 걸 안 했으면, 뒤로가기 한 번에 지도로 돌아간다
    private var backToMap = false

    // 카메라로 찍을 사진이 저장될 주소 (찍는 동안 화면이 다시 만들어져도 기억하게 저장해둔다)
    private var pendingCameraUri: Uri? = null

    private val historyList = mutableListOf<SearchHistoryItem>()

    private lateinit var suggestionAdapter: SuggestionAdapter
    private lateinit var resultAdapter: SearchResultAdapter

    private lateinit var etSearch: EditText
    private lateinit var btnClear: ImageView
    private lateinit var btnCamera: ImageView
    private lateinit var scrollHome: View
    private lateinit var chipsRecent: ViewGroup
    private lateinit var tvNoRecent: TextView
    private lateinit var btnClearHistory: TextView
    private lateinit var layoutPopular: View
    private lateinit var chipsPopular: ViewGroup
    private lateinit var layoutKeywordPicker: ViewGroup
    private lateinit var rvSuggestions: RecyclerView
    private lateinit var layoutResults: View
    private lateinit var scrollResultChips: View
    private lateinit var layoutResultChips: LinearLayout
    private lateinit var layoutResultHeader: View
    private lateinit var tvResultCount: TextView
    private lateinit var tvSort: TextView
    private lateinit var rvSearchResults: RecyclerView
    private lateinit var layoutMessage: View
    private lateinit var progressSearch: View
    private lateinit var tvNoResult: TextView
    private lateinit var bottomNav: BottomNavigationView

    // 사진 검색 (사진 → PC 검색 서버 → 비슷한 케이크가 있는 가게). 자세한 건 PhotoSearch.kt
    private lateinit var photoSearch: PhotoSearchController

    // 키워드 필터 (여러 키워드 골라서 거르기). 자세한 건 KeywordFilter.kt
    private val keywordFilter = KeywordFilter()

    // 앨범에서 사진 고르기
    private val pickImage =
        registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) startPhotoSearch(uri)
        }

    // 카메라로 찍기 (찍은 사진은 앱 캐시 폴더에 저장되고, 검색에만 쓴다)
    private val takePicture =
        registerForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
            val uri = pendingCameraUri
            if (saved && uri != null) startPhotoSearch(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.layout_search_bar)

        // 지도 화면에서 키워드를 눌러서 들어왔으면 그 키워드로 바로 검색한다.
        initialKeyword = intent.getStringExtra("initialKeyword")
        openFilterOnStart = intent.getBooleanExtra("openFilter", false)
        backToMap = initialKeyword != null || openFilterOnStart
        savedInstanceState?.getString(KEY_CAMERA_URI)?.let { pendingCameraUri = Uri.parse(it) }

        // 지도 화면에서 넘겨준 내 위치 받기 (없으면 거리순·거리 표시를 쓸 수 없다)
        if (intent.hasExtra("userLat") && intent.hasExtra("userLng")) {
            userLat = intent.getDoubleExtra("userLat", 0.0)
            userLng = intent.getDoubleExtra("userLng", 0.0)
        }

        etSearch = findViewById(R.id.etSearch)
        btnClear = findViewById(R.id.btnClear)
        btnCamera = findViewById(R.id.btnCamera)
        scrollHome = findViewById(R.id.scrollSearchHome)
        chipsRecent = findViewById(R.id.chipsRecent)
        tvNoRecent = findViewById(R.id.tvNoRecent)
        btnClearHistory = findViewById(R.id.btnClearHistory)
        layoutPopular = findViewById(R.id.layoutPopular)
        chipsPopular = findViewById(R.id.chipsPopular)
        layoutKeywordPicker = findViewById(R.id.layoutKeywordPicker)
        rvSuggestions = findViewById(R.id.rvSuggestions)
        layoutResults = findViewById(R.id.layoutResults)
        scrollResultChips = findViewById(R.id.scrollResultChips)
        layoutResultChips = findViewById(R.id.layoutResultChips)
        layoutResultHeader = findViewById(R.id.layoutResultHeader)
        tvResultCount = findViewById(R.id.tvResultCount)
        tvSort = findViewById(R.id.tvSort)
        rvSearchResults = findViewById(R.id.rvSearchResults)
        layoutMessage = findViewById(R.id.layoutMessage)
        progressSearch = findViewById(R.id.progressSearch)
        tvNoResult = findViewById(R.id.tvNoResult)
        bottomNav = findViewById(R.id.bottomNavigation)

        setupInsets()
        setupBottomNav()

        // 사진 검색 결과도 rvSearchResults 에 보여준다 (어댑터만 바꿔서)
        photoSearch = PhotoSearchController(
            activity = this,
            recyclerView = rvSearchResults,
            messageBox = layoutMessage,
            messageView = tvNoResult,
            progressView = progressSearch,
            onShow = { showScreen(Screen.PHOTO) },
            onStoreSelected = { store -> openDetail(store) },
            distanceOf = { store -> distanceMeter(store) }
        )

        // 검색창 오른쪽: 글자가 있으면 지우기, 없으면 사진으로 찾기 (길게 누르면 검색 서버 주소 바꾸기)
        btnClear.setOnClickListener { clearSearchBox() }
        btnCamera.setOnClickListener { openPhotoSearch() }
        btnCamera.setOnLongClickListener {
            photoSearch.showServerDialog()
            true
        }
        findViewById<View>(R.id.cardPhotoSearch).setOnClickListener { openPhotoSearch() }

        // 처음 화면의 [키워드 고르기]: 분류별 키워드 필터 화면 → 고른 키워드만으로 결과 (글자 없이)
        layoutKeywordPicker.addView(SearchChips.filter(this, 0, "키워드 고르기") { openFilterSheet() })

        // 최근 검색어 전체 삭제
        btnClearHistory.setOnClickListener {
            historyList.clear()
            saveHistory()
            renderRecent()
        }

        // 정렬: 추천순 / 거리순
        tvSort.setOnClickListener { showSortMenu() }

        // 폰에 저장해둔 최근 검색어 불러오기
        loadHistory()
        renderRecent()

        // 자동완성: 키워드를 누르면 그 단어로 검색, 가게를 누르면 지도로 돌아가 그 가게를 보여준다
        suggestionAdapter = SuggestionAdapter(
            items = emptyList(),
            query = "",
            onKeywordClick = { keyword -> performSearch(keyword) },
            onPlaceClick = { store ->
                addToHistory(store.name)
                selectStore(store)
            }
        )
        rvSuggestions.layoutManager = LinearLayoutManager(this)
        rvSuggestions.adapter = suggestionAdapter
        rvSuggestions.clipToOutline = true   // 둥근 흰 카드 밖으로 줄이 안 삐져나오게 (XML 속성은 안드로이드 12부터라 코드로도)

        // 글자 검색 결과: 카드를 누르면 상세 화면
        resultAdapter = SearchResultAdapter(
            onItemClick = { store -> openDetail(store) },
            distanceOf = { store -> distanceMeter(store) }
        )
        rvSearchResults.layoutManager = LinearLayoutManager(this)
        rvSearchResults.adapter = resultAdapter

        updateBoxButtons()
        showScreen(Screen.HOME)

        // 가게 데이터 불러오기 (이미 MainActivity에서 불러왔으면 캐시된 걸 바로 사용)
        // 데이터가 늦게 도착한 경우를 대비해 현재 화면 상태에 맞게 다시 그려준다.
        StoreRepository.loadStores(
            onComplete = {
                renderPopular()
                val keywordToSearch = initialKeyword
                if (openFilterOnStart) {
                    // 지도 화면의 필터 아이콘으로 들어왔으면 필터 화면을 바로 연다. (데이터가 준비된 뒤에)
                    openFilterOnStart = false
                    openFilterSheet()
                } else if (!initialSearchDone && keywordToSearch != null) {
                    // 지도 화면에서 넘어온 키워드를 한 번만 바로 검색한다.
                    initialSearchDone = true
                    performSearch(keywordToSearch, fromMap = true)
                } else when (screen) {
                    Screen.SUGGESTIONS -> showSuggestions(etSearch.text.toString())
                    Screen.RESULTS -> renderResults(searchedKeyword, scrollTop = false)
                    Screen.PHOTO -> photoSearch.refresh()   // 사진 검색 결과의 가게 이름을 다시 맞춤
                    Screen.HOME -> {}
                }
            },
            onError = { }
        )

        // 입력할 때마다 자동완성 갱신 (글자를 다 지우면 처음 화면으로)
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                updateBoxButtons()
                if (suppressTextWatcher) return
                showSuggestions(s?.toString() ?: "")
            }
        })

        // 키보드의 검색(엔터) 버튼 -> 검색 실행
        etSearch.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                performSearch(etSearch.text.toString())
                true
            } else {
                false
            }
        }

        // 뒤로가기: 결과·입력 중이면 처음 화면으로, 처음 화면이면 지도로
        // (키워드를 고른 결과에서 글자를 치다가 뒤로가면 키워드 결과로 돌아간다)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    screen == Screen.HOME || backToMap -> finish()
                    screen == Screen.SUGGESTIONS && !keywordFilter.isEmpty() -> {
                        suppressTextWatcher = true
                        etSearch.setText("")
                        suppressTextWatcher = false
                        updateBoxButtons()
                        hideKeyboard()
                        searchedKeyword = ""
                        renderResults("", scrollTop = false)
                    }
                    else -> {
                        goHome()
                        hideKeyboard()
                    }
                }
            }
        })
    }

    // 상세 화면에서 리뷰를 쓰거나 북마크를 바꾸고 돌아와도 카드가 맞게 보이도록 다시 그린다
    override fun onResume() {
        super.onResume()
        refreshCards()
        StoreRatings.load { refreshCards() }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        pendingCameraUri?.let { outState.putString(KEY_CAMERA_URI, it.toString()) }
    }

    private fun refreshCards() {
        resultAdapter.notifyDataSetChanged()
        photoSearch.refreshCards()
    }

    // 상태바·내비게이션바·키보드 자리 맞추기. 키보드가 올라오면 하단 메뉴는 숨긴다.
    private fun setupInsets() {
        val root = findViewById<View>(R.id.layoutSearchRoot)
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val imeVisible = insets.isVisible(WindowInsetsCompat.Type.ime())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, if (imeVisible) ime.bottom else 0)
            bottomNav.visibility = if (imeVisible) View.GONE else View.VISIBLE
            bottomNav.setPadding(0, 0, 0, bars.bottom)
            WindowInsetsCompat.CONSUMED
        }
    }

    // 하단 메뉴: 지도 화면과 같은 메뉴·색. 검색이 선택된 상태로 보여준다.
    private fun setupBottomNav() {
        val navColors = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(Color.parseColor("#EC6F86"), Color.parseColor("#9A9A9A"))
        )
        bottomNav.itemIconTintList = navColors
        bottomNav.itemTextColor = navColors
        bottomNav.isItemActiveIndicatorEnabled = false
        bottomNav.selectedItemId = R.id.nav_search   // 리스너를 달기 전에 골라둔다 (아래 리스너가 안 불리게)

        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> {
                    finish()   // 지도(홈) 화면으로 돌아간다
                    false
                }
                R.id.nav_favorite -> {
                    startActivity(Intent(this, FavoriteActivity::class.java))
                    false
                }
                R.id.nav_profile -> {
                    startActivity(Intent(this, MyPageActivity::class.java))
                    false
                }
                else -> true
            }
        }
        // 검색 탭을 한 번 더 누르면 처음 화면으로
        bottomNav.setOnItemReselectedListener { item ->
            if (item.itemId == R.id.nav_search) {
                goHome()
                hideKeyboard()
            }
        }
    }

    // 화면 상태에 맞게 하나만 보여준다.
    private fun showScreen(newScreen: Screen) {
        screen = newScreen

        scrollHome.visibility = if (newScreen == Screen.HOME) View.VISIBLE else View.GONE
        rvSuggestions.visibility = if (newScreen == Screen.SUGGESTIONS) View.VISIBLE else View.GONE

        val showResults = newScreen == Screen.RESULTS || newScreen == Screen.PHOTO
        layoutResults.visibility = if (showResults) View.VISIBLE else View.GONE
        scrollResultChips.visibility = if (newScreen == Screen.RESULTS) View.VISIBLE else View.GONE
        layoutResultHeader.visibility = if (newScreen == Screen.RESULTS) View.VISIBLE else View.GONE

        // 사진 검색 결과와 글자 검색 결과는 같은 목록(rvSearchResults)을 어댑터만 바꿔서 쓴다
        if (newScreen != Screen.PHOTO) {
            photoSearch.cancel()
            if (newScreen == Screen.RESULTS && rvSearchResults.adapter !== resultAdapter) {
                rvSearchResults.adapter = resultAdapter
            }
        }

        hideMessage()
    }

    // 처음 화면으로: 검색창·필터를 비우고 최근 검색어 / 인기 키워드를 보여준다
    private fun goHome() {
        backToMap = false
        suppressTextWatcher = true
        etSearch.setText("")
        suppressTextWatcher = false
        updateBoxButtons()
        keywordFilter.clear()
        searchedKeyword = ""
        renderRecent()
        showScreen(Screen.HOME)
    }

    // 검색창 X: 글자만 지운다. 고른 키워드가 있으면 키워드 결과로, 없으면 처음 화면에서 바로 다시 입력하게 키보드를 올린다
    private fun clearSearchBox() {
        if (!keywordFilter.isEmpty()) {
            suppressTextWatcher = true
            etSearch.setText("")
            suppressTextWatcher = false
            updateBoxButtons()
            hideKeyboard()
            searchedKeyword = ""
            renderResults("", scrollTop = true)
            return
        }
        goHome()
        etSearch.requestFocus()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(etSearch, InputMethodManager.SHOW_IMPLICIT)
    }

    // 검색창 오른쪽 버튼: 글자가 있으면 X(지우기), 없으면 카메라
    private fun updateBoxButtons() {
        val empty = etSearch.text.isNullOrEmpty()
        btnClear.visibility = if (empty) View.GONE else View.VISIBLE
        btnCamera.visibility = if (empty) View.VISIBLE else View.GONE
    }

    private fun showMessage(text: CharSequence) {
        tvNoResult.text = text
        progressSearch.visibility = View.GONE
        layoutMessage.visibility = View.VISIBLE
    }

    private fun hideMessage() {
        layoutMessage.visibility = View.GONE
        progressSearch.visibility = View.GONE
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(etSearch.windowToken, 0)
        etSearch.clearFocus()
    }

    // ── 사진 검색 ───────────────────────────────────────────────

    // 카메라 버튼 / 사진 찾기 카드: (서버 주소가 없으면 먼저 물어보고) 사진 선택 · 카메라로 촬영 고르기
    private fun openPhotoSearch() {
        hideKeyboard()
        photoSearch.onCameraClick { showPhotoSourceSheet() }
    }

    private fun showPhotoSourceSheet() {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.sheet_photo_source, null)

        view.findViewById<View>(R.id.btnPickPhoto).setOnClickListener {
            dialog.dismiss()
            pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        view.findViewById<View>(R.id.btnTakePhoto).setOnClickListener {
            dialog.dismiss()
            launchCamera()
        }

        dialog.setContentView(view)
        // 창 기본 배경을 투명하게 해서 레이아웃의 위쪽 둥근 흰 배경이 그대로 보이게 한다
        (view.parent as? View)?.setBackgroundColor(Color.TRANSPARENT)
        dialog.show()
    }

    // 카메라 앱으로 찍기. 사진은 앱 캐시의 camera 폴더에 저장한다 (AndroidManifest 의 FileProvider, res/xml/file_paths.xml)
    private fun launchCamera() {
        val dir = File(cacheDir, "camera")
        dir.mkdirs()
        dir.listFiles()?.forEach { it.delete() }   // 예전에 찍은 사진은 지운다 (검색에만 쓰고 남기지 않음)

        val file = File(dir, "cake_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        pendingCameraUri = uri
        try {
            takePicture.launch(uri)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "카메라 앱을 열 수 없어요. 사진 선택으로 올려주세요", Toast.LENGTH_SHORT).show()
        }
    }

    private fun startPhotoSearch(uri: Uri) {
        backToMap = false
        suppressTextWatcher = true
        etSearch.setText("")
        suppressTextWatcher = false
        updateBoxButtons()
        photoSearch.search(uri)
    }

    // ── 글자 검색 ───────────────────────────────────────────────

    // 입력 중: 입력한 글자와 맞는 가게 이름/키워드를 자동완성으로 보여준다.
    // 글자를 다 지우면: 고른 키워드가 있으면 키워드 결과로, 없으면 처음 화면으로 돌아간다.
    private fun showSuggestions(keyword: String) {
        val query = keyword.trim()

        if (query.isEmpty()) {
            if (!keywordFilter.isEmpty()) {
                searchedKeyword = ""
                renderResults("", scrollTop = false)
            } else if (screen != Screen.HOME) {
                goHome()
            }
            return
        }
        backToMap = false

        val items = buildSuggestions(query)
        suggestionAdapter.updateItems(items, query)
        showScreen(Screen.SUGGESTIONS)

        // 키워드도 장소도 하나도 없으면 안내 문구를 보여준다.
        // (띄어쓰기로 여러 단어를 쳤으면 검색을 누르면 단어가 다 들어간 가게를 찾는다고 알려준다)
        if (items.isEmpty()) {
            showMessage(
                if (query.contains(" ")) "검색을 누르면 단어가 모두 들어간 가게를 찾아요" else "검색 결과가 없어요"
            )
        }
    }

    // 자동완성 후보 만들기 (네이버 지도처럼 키워드 / 장소로 나눈다)
    // - 키워드: 태그(캐릭터, 컨셉 등)에서 괄호 설명을 뗀 단어 중 검색어가 들어간 것. 검색어로 시작하는 것을 먼저, 최대 3개.
    // - 장소: 이름에 검색어가 들어간 가게를 먼저, 그다음 태그에 들어간 가게. 최대 10개.
    private fun buildSuggestions(query: String): List<SuggestionItem> {
        val stores = StoreRepository.stores

        // 띄어쓰기는 무시하고 비교한다.
        val q = query.replace(" ", "")

        // "당일 예약" 같은 정해둔 특이사항 키워드 (띄어쓰기 뺀 형태)
        val particularPlain = CakeStore.PARTICULAR_KEYWORDS.map { it.plain() }

        val keywords = stores
            .flatMap { it.allTags() }
            // "레터링(문구만)" 처럼 괄호가 붙은 태그는 괄호 앞부분("레터링")만 키워드로 쓴다.
            .map { it.substringBefore("(").substringBefore("（").trim() }
            .filter { it.isNotEmpty() }
            // "당일 예약 가능 문의" 처럼 "당일 예약"에 뭔가 더 붙은 문구는 키워드에서 뺀다.
            .filter { kw ->
                particularPlain.none { p -> kw.plain().contains(p) && kw.plain() != p }
            }
            .distinct()
            .filter { it.plain().contains(q, ignoreCase = true) }
            .sortedBy { if (it.plain().startsWith(q, ignoreCase = true)) 0 else 1 }
            .take(3)

        val nameMatches = stores
            .filter { it.name.plain().contains(q, ignoreCase = true) }
            .sortedBy { if (it.name.plain().startsWith(q, ignoreCase = true)) 0 else 1 }

        val tagMatches = stores.filter { store ->
            store !in nameMatches &&
                    store.allTags().any { it.plain().contains(q, ignoreCase = true) }
        }

        val places = (nameMatches + tagMatches).take(10)

        return keywords.map { SuggestionItem.Keyword(it) } +
                places.map { SuggestionItem.Place(it) }
    }

    // 검색 실행: 엔터 / 자동완성 · 최근 검색어 · 인기 키워드 · 연관 검색어 선택 모두 여기로 온다.
    private fun performSearch(keyword: String, fromMap: Boolean = false) {
        val query = keyword.trim()
        if (query.isEmpty()) return
        backToMap = fromMap

        // 검색창 글자를 검색어로 맞춰준다 (자동완성이 다시 뜨지 않게 막고)
        suppressTextWatcher = true
        etSearch.setText(query)
        etSearch.setSelection(query.length)
        suppressTextWatcher = false
        updateBoxButtons()

        hideKeyboard()
        addToHistory(query)

        searchedKeyword = query
        renderResults(query, scrollTop = true)
    }

    // 띄어쓰기를 뺀 글자 (비교할 때 띄어쓰기를 무시하려고 쓴다)
    private fun String.plain(): String = this.replace(" ", "")

    // 내 위치에서 가게까지의 거리(미터). 내 위치를 모르면 null.
    private fun distanceMeter(store: CakeStore): Float? {
        val lat = userLat ?: return null
        val lng = userLng ?: return null

        val results = FloatArray(1)
        Location.distanceBetween(lat, lng, store.latitude, store.longitude, results)
        return results[0]
    }

    // 정렬 고르기: 추천순 / 거리순 (내 위치를 모르면 거리순은 못 쓴다)
    private fun showSortMenu() {
        val popup = PopupMenu(this, tvSort)
        popup.menu.add(0, 0, 0, "추천순")
        popup.menu.add(0, 1, 1, "거리순")
        popup.setOnMenuItemClickListener { item ->
            selectSort(item.itemId == 1)
            true
        }
        popup.show()
    }

    private fun selectSort(byDistance: Boolean) {
        if (byDistance && userLat == null) {
            Toast.makeText(
                this,
                "현재 위치를 확인할 수 없어 거리순으로 볼 수 없어요",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        sortByDistance = byDistance
        if (screen == Screen.RESULTS) {
            renderResults(searchedKeyword, scrollTop = true)
        }
    }

    // 글자 검색 조건: 띄어쓰기를 빼고 통째로 맞거나("당일예약" → "당일 예약 가능"),
    // 띄어쓰기로 나눈 단어가 전부 들어 있으면("도시락 귀여운") 맞는 가게로 본다. 글자가 없으면 전부 맞음.
    private fun matchesQuery(store: CakeStore, query: String): Boolean {
        if (store.matchesKeyword(query)) return true
        val words = query.split(" ").filter { it.isNotBlank() }
        return words.size > 1 && words.all { store.matchesKeyword(it) }
    }

    // [필터] 를 눌렀을 때: 아래에서 필터 화면을 올린다 (검색창 글자가 있으면 그 결과 안에서 센다)
    private fun openFilterSheet() {
        val query = etSearch.text.toString().trim()
        KeywordFilterSheet(
            activity = this,
            filter = keywordFilter,
            stores = StoreRepository.stores,
            baseMatch = { store -> matchesQuery(store, query) },
            onApply = { onFilterChanged() }
        ).show()
    }

    // 필터를 적용했거나 "도시락 ✕" 칩을 눌렀을 때: 검색창 글자 + 필터로 결과를 다시 그린다
    private fun onFilterChanged() {
        val query = etSearch.text.toString().trim()
        if (keywordFilter.isEmpty() && query.isEmpty()) {
            goHome()
            return
        }

        hideKeyboard()
        searchedKeyword = query
        renderResults(query, scrollTop = true)
    }

    // 검색어 + 키워드 필터에 맞는 가게 카드 목록을 정렬해서 화면에 그린다.
    private fun renderResults(query: String, scrollTop: Boolean) {
        val q = query.plain()

        // 가게 이름, 주소, 설명뿐 아니라 캐릭터/컨셉/데코/모양/스타일/맛 등
        // 모든 태그를 통틀어 검색어가 포함된 가게를 찾고, 고른 키워드 필터로 한 번 더 거른다.
        val matched = StoreRepository.stores.filter { matchesQuery(it, query) && keywordFilter.matches(it) }

        val sorted = if (sortByDistance && userLat != null) {
            // 거리순: 가까운 가게부터
            matched.sortedBy { distanceMeter(it) ?: Float.MAX_VALUE }
        } else {
            // 추천순: 이름이 검색어로 시작하는 가게 -> 이름에 검색어가 들어간 가게 -> 나머지
            matched.sortedBy {
                val name = it.name.plain()
                when {
                    q.isEmpty() -> 2
                    name.startsWith(q, ignoreCase = true) -> 0
                    name.contains(q, ignoreCase = true) -> 1
                    else -> 2
                }
            }
        }

        val filterValues = keywordFilter.selectedPairs().map { it.second }.toSet()
        resultAdapter.updateItems(sorted, query, filterValues)
        showScreen(Screen.RESULTS)
        renderResultChips(query, matched, filterValues)
        tvResultCount.text = countText(query, sorted.size)
        tvSort.text = if (sortByDistance) "거리순" else "추천순"
        if (scrollTop) rvSearchResults.scrollToPosition(0)

        if (sorted.isEmpty()) {
            showMessage(
                when {
                    StoreRepository.stores.isEmpty() -> "가게 정보를 불러오는 중이에요"
                    keywordFilter.isEmpty() -> "검색 결과가 없어요"
                    else -> "조건에 맞는 가게가 없어요"
                }
            )
        }
    }

    // "'꽃' 검색 결과 7개" (개수만 분홍). 키워드만 고른 경우는 "'도시락·귀여운' 키워드 결과 7개"
    private fun countText(query: String, count: Int): CharSequence {
        val values = keywordFilter.selectedPairs().map { it.second }
        val label = when {
            query.isNotEmpty() -> "'$query' 검색 결과 "
            values.isEmpty() -> "검색 결과 "
            values.size <= 2 -> "'${values.joinToString("·")}' 키워드 결과 "
            else -> "'${values.take(2).joinToString("·")} 외 ${values.size - 2}개' 키워드 결과 "
        }
        val sb = SpannableStringBuilder(label)
        val start = sb.length
        sb.append(count.toString())
        sb.setSpan(ForegroundColorSpan(SearchColors.PINK), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.setSpan(StyleSpan(Typeface.BOLD), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.append("개")
        return sb
    }

    // 결과 위 칩 줄: [필터] + 고른 키워드("도시락 ✕") + 연관 칩
    //  · 글자로 검색한 결과: 연관 검색어 (누르면 그 단어로 다시 검색, 고른 키워드는 그대로)
    //  · 키워드만 고른 결과: #키워드 (누르면 그 키워드를 하나 더 골라서 좁힌다)
    private fun renderResultChips(query: String, matched: List<CakeStore>, filterValues: Set<String>) {
        layoutResultChips.removeAllViews()

        fun add(view: View) {
            val params = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            params.marginEnd = (8 * resources.displayMetrics.density).toInt()
            layoutResultChips.addView(view, params)
        }

        add(SearchChips.filter(this, keywordFilter.size) { openFilterSheet() })
        for ((key, value) in keywordFilter.selectedPairs()) {
            add(SearchChips.selectedFilter(this, value) {
                keywordFilter.remove(key, value)
                onFilterChanged()
            })
        }
        if (query.isNotEmpty()) {
            for (keyword in relatedKeywords(matched, query, filterValues)) {
                add(SearchChips.related(this, keyword) { performSearch(keyword) })
            }
        } else {
            for (k in narrowingKeywords(matched)) {
                add(SearchChips.related(this, "#${k.value}") {
                    keywordFilter.add(k.key, k.value)
                    onFilterChanged()
                })
            }
        }
        scrollResultChips.scrollTo(0, 0)
    }

    // 키워드만 고른 결과에서 더 좁힐 키워드: 결과 가게들이 많이 가진 키워드 중
    // 이미 고른 분류는 빼고(같은 분류끼리는 '하나라도'라서 오히려 늘어남), 결과 전부가 가진 키워드도 뺀다(골라도 안 줄어듦)
    private fun narrowingKeywords(matched: List<CakeStore>): List<KeywordFilter.KeywordCount> {
        val picked = keywordFilter.selectedPairs()
        val skipKeys = picked.map { it.first }.toSet()
        val pickedValues = picked.map { it.second }.toSet()
        return KeywordFilter.countKeywords(matched, skipKeys)
            .filter { it.value !in pickedValues && it.stores < matched.size }
            .take(MAX_RELATED)
    }

    // 연관 검색어: 검색 결과 가게들이 많이 가진 태그 (검색어·고른 필터와 같은 건 빼고)
    private fun relatedKeywords(matched: List<CakeStore>, query: String, exclude: Set<String>): List<String> {
        val q = query.plain()
        val counts = HashMap<String, Int>()
        for (store in matched) {
            val tags = store.allTags().map { KeywordFilter.clean(it) }.filter { CakeStore.isRealTag(it) }.distinct()
            for (tag in tags) {
                val t = tag.plain()
                if (tag in exclude) continue
                if (q.isNotEmpty() && (t.contains(q, ignoreCase = true) || q.contains(t, ignoreCase = true))) continue
                counts[tag] = (counts[tag] ?: 0) + 1
            }
        }
        return counts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key }
            .take(MAX_RELATED)
    }

    // 인기 검색 키워드: 가게들이 많이 가진 키워드 순 (검색 횟수를 모으는 기능은 없어서 가게 수로 정한다)
    // 누르면 글자 없이 그 키워드 하나만 고른 상태로 바로 결과
    private fun renderPopular() {
        val keywords = KeywordFilter.countKeywords(StoreRepository.stores).take(MAX_POPULAR)

        chipsPopular.removeAllViews()
        for (k in keywords) {
            chipsPopular.addView(SearchChips.keyword(this, k.value) { selectKeyword(k.key, k.value) })
        }
        layoutPopular.visibility = if (keywords.isEmpty()) View.GONE else View.VISIBLE
    }

    // 키워드 하나만 고른 결과 (인기 검색 키워드 칩)
    private fun selectKeyword(categoryKey: String, value: String) {
        backToMap = false
        suppressTextWatcher = true
        etSearch.setText("")
        suppressTextWatcher = false
        updateBoxButtons()
        hideKeyboard()

        keywordFilter.clear()
        keywordFilter.add(categoryKey, value)
        searchedKeyword = ""
        renderResults("", scrollTop = true)
    }

    // ── 최근 검색어 ─────────────────────────────────────────────

    private fun renderRecent() {
        chipsRecent.removeAllViews()
        val shown = historyList.take(MAX_RECENT_CHIPS)
        for (item in shown) {
            chipsRecent.addView(
                SearchChips.recent(
                    this,
                    item.keyword,
                    onClick = { performSearch(item.keyword) },
                    onRemove = { removeHistory(item.keyword) }
                )
            )
        }
        tvNoRecent.visibility = if (shown.isEmpty()) View.VISIBLE else View.GONE
        btnClearHistory.visibility = if (shown.isEmpty()) View.GONE else View.VISIBLE
    }

    // 최근 검색어에 추가 (같은 검색어가 있으면 지우고 맨 앞으로 올린다)
    private fun addToHistory(keyword: String) {
        historyList.removeAll { it.keyword == keyword }

        val currentDate = SimpleDateFormat("MM.dd.", Locale.getDefault()).format(Date())
        historyList.add(0, SearchHistoryItem(keyword, currentDate))

        while (historyList.size > MAX_HISTORY) {
            historyList.removeAt(historyList.size - 1)
        }
        saveHistory()
        renderRecent()
    }

    private fun removeHistory(keyword: String) {
        historyList.removeAll { it.keyword == keyword }
        saveHistory()
        renderRecent()
    }

    // 최근 검색어를 폰(SharedPreferences)에 저장해서 앱을 껐다 켜도 남게 한다.
    private fun saveHistory() {
        val array = JSONArray()
        for (item in historyList) {
            val json = JSONObject()
            json.put("keyword", item.keyword)
            json.put("date", item.date)
            array.put(json)
        }

        getSharedPreferences("search_history", Context.MODE_PRIVATE)
            .edit()
            .putString("history", array.toString())
            .apply()
    }

    // 저장해둔 최근 검색어를 불러온다.
    private fun loadHistory() {
        val saved = getSharedPreferences("search_history", Context.MODE_PRIVATE)
            .getString("history", "[]") ?: "[]"

        historyList.clear()

        try {
            val array = JSONArray(saved)
            for (i in 0 until array.length()) {
                val json = array.getJSONObject(i)
                historyList.add(
                    SearchHistoryItem(
                        json.getString("keyword"),
                        json.getString("date")
                    )
                )
            }
        } catch (e: Exception) {
            // 저장된 값이 깨져 있으면 무시하고 빈 목록으로 시작
        }
    }

    // ── 화면 이동 ───────────────────────────────────────────────

    // 가게 카드를 눌렀을 때: 상세 화면 (앱 밖으로 나가지 않는다)
    private fun openDetail(store: CakeStore) {
        val intent = Intent(this, StoreDetailActivity::class.java)
        intent.putExtra("storeName", store.name)
        startActivity(intent)
    }

    // 자동완성의 가게 줄을 눌렀을 때: 선택한 가게 이름을 결과로 돌려주며 화면을 닫는다.
    // MainActivity는 이 이름을 받아 지도 카메라를 이동하고 정보창을 띄운다.
    private fun selectStore(store: CakeStore) {
        val resultIntent = Intent()
        resultIntent.putExtra("storeName", store.name)
        setResult(RESULT_OK, resultIntent)
        finish()
    }
}
