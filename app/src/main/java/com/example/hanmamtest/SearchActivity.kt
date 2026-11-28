package com.example.hanmamtest

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.location.Location
import android.os.Bundle
import android.text.Editable
import android.text.Spannable
import android.text.SpannableString
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.hanmamtest.R // ★ R 파일 import 필수
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// 최근 검색어 아이템 데이터 클래스
data class SearchHistoryItem(
    val keyword: String,
    val date: String
)

// 최근 검색어 RecyclerView 어댑터
class RecentSearchAdapter(
    private val items: MutableList<SearchHistoryItem>,
    private val onItemClick: (String) -> Unit,
    private val onDeleteClick: (Int) -> Unit
) : RecyclerView.Adapter<RecentSearchAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvKeyword: TextView = view.findViewById(R.id.tvKeyword)
        val tvDate: TextView = view.findViewById(R.id.tvDate)
        val btnDelete: ImageView = view.findViewById(R.id.btnDelete)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_search_history, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.tvKeyword.text = item.keyword
        holder.tvDate.text = item.date

        holder.itemView.setOnClickListener { onItemClick(item.keyword) }
        holder.btnDelete.setOnClickListener { onDeleteClick(holder.adapterPosition) }
    }

    override fun getItemCount(): Int = items.size
}

// 자동완성 한 줄: 키워드(검색어) 또는 장소(가게)
sealed class SuggestionItem {
    data class Keyword(val text: String) : SuggestionItem()
    data class Place(val store: CakeStore) : SuggestionItem()
}

// 입력 중에 보여주는 자동완성 RecyclerView 어댑터 (네이버 지도처럼 키워드 / 장소를 나눠서 보여준다)
// - 키워드 줄: 돋보기 아이콘 + 단어. 누르면 그 단어로 검색한 결과 목록으로 간다.
// - 장소 줄: 핀 아이콘 + 가게 이름 + 종류 + 주소. 누르면 바로 그 가게로 이동한다.
// 입력한 글자와 일치하는 부분은 파란색으로 표시한다.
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

    // 입력한 글자와 일치하는 부분만 파란색으로 만든다. (띄어쓰기는 무시하고 찾는다)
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
                ForegroundColorSpan(Color.parseColor("#2F6BFF")),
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

// 검색 결과(가게 카드 목록) RecyclerView 어댑터
class SearchResultAdapter(
    private var items: List<CakeStore>,
    private val onItemClick: (CakeStore) -> Unit
) : RecyclerView.Adapter<SearchResultAdapter.ViewHolder>() {

    // 가게 이름 -> 내 위치에서의 거리(미터). 내 위치를 모르면 비어 있다.
    private var distances: Map<String, Float> = emptyMap()

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvName: TextView = view.findViewById(R.id.tvResultName)
        val tvDescription: TextView = view.findViewById(R.id.tvResultDescription)
        val tvTags: TextView = view.findViewById(R.id.tvResultTags)
        val tvAddress: TextView = view.findViewById(R.id.tvResultAddress)
        val ivPhoto: ImageView = view.findViewById(R.id.ivPhoto)
        val tvDistance: TextView = view.findViewById(R.id.tvResultDistance)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_search_result, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val store = items[position]
        holder.tvName.text = store.name
        holder.tvDescription.text = store.description
        holder.tvAddress.text = store.address

        // 내 위치에서의 거리: 1km 미만은 "791m", 이상은 "2.6km"로 보여준다.
        val distance = distances[store.name]
        if (distance == null) {
            holder.tvDistance.visibility = View.GONE
        } else {
            holder.tvDistance.visibility = View.VISIBLE
            holder.tvDistance.text =
                if (distance < 1000f) {
                    "${distance.toInt()}m"
                } else {
                    String.format(Locale.US, "%.1fkm", distance / 1000f)
                }
        }

        // 대표 태그를 "#레터링 #디자인 #산리오" 형태로 보여준다. 태그가 없으면 줄 자체를 숨긴다.
        val tags = store.displayTags()
        if (tags.isEmpty()) {
            holder.tvTags.visibility = View.GONE
        } else {
            holder.tvTags.visibility = View.VISIBLE
            holder.tvTags.text = tags.joinToString(" ") { "#$it" }
        }

        // 가게 사진: imageUrl(대표 사진)이 있으면 PC 검색 서버에서 받아서 보여주고,
        // 없으면 임시 이미지(회색 칸 + 아이콘)만 보인다. (사진 받는 건 PhotoSearch.kt 의 RemoteImage)
        if (store.imageUrl.isBlank()) {
            holder.ivPhoto.setTag(R.id.ivPhoto, null)   // 다른 가게 사진이 늦게 도착해도 안 넣게
            holder.ivPhoto.setImageDrawable(null)
            holder.ivPhoto.visibility = View.GONE
        } else {
            holder.ivPhoto.visibility = View.VISIBLE
            RemoteImage.load(holder.ivPhoto, store.imageUrl)
        }

        holder.itemView.setOnClickListener { onItemClick(store) }
    }

    override fun getItemCount(): Int = items.size

    // 검색할 때마다 결과 목록을 새로 갈아끼운다.
    fun updateItems(newItems: List<CakeStore>, newDistances: Map<String, Float> = emptyMap()) {
        items = newItems
        distances = newDistances
        notifyDataSetChanged()
    }
}

// 검색 화면 Activity
class SearchActivity : AppCompatActivity() {

    // 화면 상태: 입력 전(최근 검색어) / 입력 중(자동완성) / 검색 완료(결과 카드) / 사진 검색 결과
    private enum class Screen { HISTORY, SUGGESTIONS, RESULTS, PHOTO }

    private var screen = Screen.HISTORY

    // 코드에서 검색창 글자를 바꿀 때(setText) 자동완성이 다시 뜨지 않도록 막는 플래그
    private var suppressTextWatcher = false

    // 마지막으로 검색 완료한 검색어
    private var searchedKeyword = ""

    // 내 위치 (지도 화면에서 넘겨받는다. 위치를 못 잡았으면 null)
    private var userLat: Double? = null
    private var userLng: Double? = null

    // 정렬 방식: false = 검색순, true = 내 거리순
    private var sortByDistance = false

    // 지도 화면의 검색창에서 키워드를 눌러 들어왔을 때, 바로 검색할 키워드
    private var initialKeyword: String? = null
    private var initialSearchDone = false

    // 지도 화면의 필터 아이콘으로 들어왔을 때, 필터 화면을 바로 열지 여부
    private var openFilterOnStart = false

    private lateinit var searchAdapter: RecentSearchAdapter
    private val historyList = mutableListOf<SearchHistoryItem>()

    private lateinit var suggestionAdapter: SuggestionAdapter
    private lateinit var resultAdapter: SearchResultAdapter

    private lateinit var etSearch: EditText
    private lateinit var rvSearchHistory: RecyclerView
    private lateinit var rvSuggestions: RecyclerView
    private lateinit var rvSearchResults: RecyclerView
    private lateinit var tvNoResult: TextView
    private lateinit var layoutSort: View
    private lateinit var tvSortRelevance: TextView
    private lateinit var tvSortDistance: TextView

    // 사진 검색 (카메라 버튼 → 앨범 → PC 검색 서버). 자세한 건 PhotoSearch.kt
    private lateinit var photoSearch: PhotoSearchController

    // 키워드 필터 (여러 키워드 골라서 거르기). 자세한 건 KeywordFilter.kt
    private val keywordFilter = KeywordFilter()
    private lateinit var chipRow: LinearLayout                 // 최근검색 칩이 있는 줄
    private lateinit var chipFilter: TextView                  // [필터] 버튼
    private val selectedFilterChips = mutableListOf<View>()    // [필터] 옆 "도시락 ✕" 칩들

    // 앨범에서 사진 고르기
    private val pickImage =
        registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) {
                // 고른 사진을 PC 검색 서버로 보내서 (SAM 3 크롭 → 유사도) 비슷한 케이크가 있는 가게 목록을 받는다
                photoSearch.search(uri)
            } else {
                Toast.makeText(this, "선택 안 함", Toast.LENGTH_SHORT).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.layout_search_bar)

        // 지도 화면에서 키워드를 눌러서 들어왔으면 그 키워드로 바로 검색한다.
        initialKeyword = intent.getStringExtra("initialKeyword")
        openFilterOnStart = intent.getBooleanExtra("openFilter", false)

        val btnBack = findViewById<ImageView>(R.id.btnBack)
        etSearch = findViewById(R.id.etSearch)
        rvSearchHistory = findViewById(R.id.rvSearchHistory)
        rvSuggestions = findViewById(R.id.rvSuggestions)
        rvSearchResults = findViewById(R.id.rvSearchResults)
        tvNoResult = findViewById(R.id.tvNoResult)
        layoutSort = findViewById(R.id.layoutSort)
        tvSortRelevance = findViewById(R.id.tvSortRelevance)
        tvSortDistance = findViewById(R.id.tvSortDistance)

        // 사진 검색 결과도 rvSearchResults 에 보여준다 (어댑터만 바꿔서)
        photoSearch = PhotoSearchController(
            activity = this,
            recyclerView = rvSearchResults,
            messageView = tvNoResult,
            onShow = { showScreen(Screen.PHOTO) },
            onStoreSelected = { store -> selectStore(store) }
        )

        // 지도 화면에서 넘겨준 내 위치 받기 (없으면 거리순을 쓸 수 없다)
        if (intent.hasExtra("userLat") && intent.hasExtra("userLng")) {
            userLat = intent.getDoubleExtra("userLat", 0.0)
            userLng = intent.getDoubleExtra("userLng", 0.0)
        }

        // 정렬 버튼: 검색순 / 내 거리순
        tvSortRelevance.setOnClickListener { selectSort(false) }
        tvSortDistance.setOnClickListener { selectSort(true) }
        updateSortButtons()

        // 폰에 저장해둔 최근 검색어 불러오기 (어댑터를 만들기 전에 채워둔다)
        loadHistory()

        // 최근검색 칩: 누르면 검색창을 비우고 최근 검색어 목록으로 돌아간다.
        findViewById<TextView>(R.id.chipRecent).setOnClickListener {
            suppressTextWatcher = true
            etSearch.setText("")
            suppressTextWatcher = false
            showScreen(Screen.HISTORY)
        }

        // 필터 칩: 최근검색 옆에 붙인다. 누르면 분류별 키워드를 여러 개 고르는 필터 화면
        chipRow = findViewById<TextView>(R.id.chipRecent).parent as LinearLayout
        chipFilter = FilterChips.newButton(this)
        chipFilter.setOnClickListener { openFilterSheet() }
        chipRow.addView(chipFilter)
        updateFilterChips()

        // 1. 뒤로가기 버튼
        btnBack.setOnClickListener { finish() }

        // 카메라(앨범) 버튼: 누르면 앨범 → 사진 검색. 길게 누르면 검색 서버 주소 바꾸기
        val btnCamera = findViewById<ImageView>(R.id.btnCamera)
        btnCamera.setOnClickListener {
            photoSearch.onCameraClick {
                pickImage.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }
        }
        btnCamera.setOnLongClickListener {
            photoSearch.showServerDialog()
            true
        }

        // 2. 키보드 자동으로 올리기 (키워드로 바로 검색하는 경우에는 올리지 않는다)
        if (initialKeyword == null && !openFilterOnStart) {
            etSearch.requestFocus()
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(etSearch, InputMethodManager.SHOW_IMPLICIT)
        }

        // 3. 최근 검색어 리사이클러뷰 설정
        //    최근 검색어를 누르면 그 검색어로 바로 검색한다.
        searchAdapter = RecentSearchAdapter(
            items = historyList,
            onItemClick = { keyword -> performSearch(keyword) },
            onDeleteClick = { position ->
                if (position in 0 until historyList.size) {
                    historyList.removeAt(position)
                    searchAdapter.notifyItemRemoved(position)
                    saveHistory()
                }
            }
        )
        rvSearchHistory.layoutManager = LinearLayoutManager(this)
        rvSearchHistory.adapter = searchAdapter

        // 4. 자동완성 리사이클러뷰 설정
        //    자동완성 항목을 누르면 그 단어로 바로 검색한다.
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

        // 5. 검색 결과 리사이클러뷰 설정
        resultAdapter = SearchResultAdapter(
            items = emptyList(),
            onItemClick = { store -> selectStore(store) }
        )
        rvSearchResults.layoutManager = LinearLayoutManager(this)
        rvSearchResults.adapter = resultAdapter

        // 6. 가게 데이터 불러오기 (이미 MainActivity에서 불러왔으면 캐시된 걸 바로 사용)
        //    데이터가 늦게 도착한 경우를 대비해 현재 화면 상태에 맞게 다시 그려준다.
        StoreRepository.loadStores(
            onComplete = {
                val keywordToSearch = initialKeyword
                if (openFilterOnStart) {
                    // 지도 화면의 필터 아이콘으로 들어왔으면 필터 화면을 바로 연다. (데이터가 준비된 뒤에)
                    openFilterOnStart = false
                    openFilterSheet()
                } else if (!initialSearchDone && keywordToSearch != null) {
                    // 지도 화면에서 넘어온 키워드를 한 번만 바로 검색한다.
                    initialSearchDone = true
                    performSearch(keywordToSearch)
                } else when (screen) {
                    Screen.SUGGESTIONS -> showSuggestions(etSearch.text.toString())
                    Screen.RESULTS -> renderResults(searchedKeyword)
                    Screen.PHOTO -> photoSearch.refresh()   // 사진 검색 결과의 가게 이름을 다시 맞춤
                    Screen.HISTORY -> {}
                }
            },
            onError = { }
        )

        // 7. 입력할 때마다 자동완성 갱신 (글자를 지우면 다시 최근 검색어 화면으로)
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (suppressTextWatcher) return
                showSuggestions(s?.toString() ?: "")
            }
        })

        // 8. 키보드의 검색(엔터) 버튼 -> 검색 실행
        etSearch.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                performSearch(etSearch.text.toString())
                true
            } else {
                false
            }
        }
    }

    // 화면 상태에 맞게 세 개의 리스트 중 하나만 보여준다.
    private fun showScreen(newScreen: Screen) {
        screen = newScreen

        rvSearchHistory.visibility = if (newScreen == Screen.HISTORY) View.VISIBLE else View.GONE
        rvSuggestions.visibility = if (newScreen == Screen.SUGGESTIONS) View.VISIBLE else View.GONE
        rvSearchResults.visibility =
            if (newScreen == Screen.RESULTS || newScreen == Screen.PHOTO) View.VISIBLE else View.GONE
        layoutSort.visibility = if (newScreen == Screen.RESULTS) View.VISIBLE else View.GONE

        // 사진 검색 결과와 글자 검색 결과는 같은 목록(rvSearchResults)을 어댑터만 바꿔서 쓴다
        if (newScreen != Screen.PHOTO) {
            photoSearch.cancel()
            if (newScreen == Screen.RESULTS && rvSearchResults.adapter !== resultAdapter) {
                rvSearchResults.adapter = resultAdapter
            }
        }

        if (newScreen != Screen.RESULTS) {
            tvNoResult.visibility = View.GONE
        }
    }

    // 입력 중: 입력한 글자와 맞는 가게 이름/키워드를 자동완성으로 보여준다.
    // 검색어가 비어있으면 최근 검색어 화면으로 돌아간다.
    private fun showSuggestions(keyword: String) {
        val query = keyword.trim()

        if (query.isEmpty()) {
            showScreen(Screen.HISTORY)
            return
        }

        val items = buildSuggestions(query)
        suggestionAdapter.updateItems(items, query)
        showScreen(Screen.SUGGESTIONS)

        // 키워드도 장소도 하나도 없으면 안내 문구를 보여준다.
        // (띄어쓰기로 여러 단어를 쳤으면 검색을 누르면 단어가 다 들어간 가게를 찾는다고 알려준다)
        tvNoResult.text =
            if (query.contains(" ")) "검색을 누르면 단어가 모두 들어간 가게를 찾아요" else "검색 결과가 없어요"
        tvNoResult.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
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

    // 검색 실행: 엔터 / 자동완성 선택 / 최근 검색어 선택 모두 여기로 온다.
    private fun performSearch(keyword: String) {
        val query = keyword.trim()
        if (query.isEmpty()) return

        // 검색창 글자를 검색어로 맞춰준다 (자동완성이 다시 뜨지 않게 막고)
        suppressTextWatcher = true
        etSearch.setText(query)
        etSearch.setSelection(query.length)
        suppressTextWatcher = false

        // 키보드 내리기
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(etSearch.windowToken, 0)
        etSearch.clearFocus()

        addToHistory(query)

        searchedKeyword = query
        renderResults(query)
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

    // 정렬 버튼을 눌렀을 때: 검색순 / 내 거리순으로 바꾸고 결과를 다시 정렬한다.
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
        updateSortButtons()

        if (screen == Screen.RESULTS) {
            renderResults(searchedKeyword)
        }
    }

    // 선택된 정렬은 진하게(검정+굵게), 선택 안 된 정렬은 연하게(회색) 표시한다.
    private fun updateSortButtons() {
        tvSortRelevance.setTextColor(Color.parseColor(if (!sortByDistance) "#111111" else "#999999"))
        tvSortRelevance.setTypeface(null, if (!sortByDistance) Typeface.BOLD else Typeface.NORMAL)

        tvSortDistance.setTextColor(Color.parseColor(if (sortByDistance) "#111111" else "#999999"))
        tvSortDistance.setTypeface(null, if (sortByDistance) Typeface.BOLD else Typeface.NORMAL)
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
        updateFilterChips()

        val query = etSearch.text.toString().trim()
        if (keywordFilter.isEmpty() && query.isEmpty()) {
            showScreen(Screen.HISTORY)
            return
        }

        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(etSearch.windowToken, 0)
        etSearch.clearFocus()

        searchedKeyword = query
        renderResults(query)
    }

    // [필터] 버튼 글자/색과 그 옆 "도시락 ✕" 칩들을 지금 고른 키워드에 맞게 다시 그린다
    private fun updateFilterChips() {
        FilterChips.styleButton(chipFilter, keywordFilter.size)

        for (view in selectedFilterChips) chipRow.removeView(view)
        selectedFilterChips.clear()

        for ((key, value) in keywordFilter.selectedPairs()) {
            val chip = FilterChips.selected(this, value) {
                keywordFilter.remove(key, value)
                onFilterChanged()
            }
            chipRow.addView(chip)
            selectedFilterChips.add(chip)
        }
    }

    // 검색어 + 키워드 필터에 맞는 가게 카드 목록을 정렬해서 화면에 그린다.
    private fun renderResults(query: String) {
        val q = query.plain()

        // 가게 이름, 주소, 설명뿐 아니라 캐릭터/컨셉/데코/모양/스타일/맛 등
        // 모든 태그를 통틀어 검색어가 포함된 가게를 찾고, 고른 키워드 필터로 한 번 더 거른다.
        val matched = StoreRepository.stores.filter { matchesQuery(it, query) && keywordFilter.matches(it) }

        // 내 위치에서 각 가게까지의 거리 (내 위치를 모르면 비어 있다)
        val distances = HashMap<String, Float>()
        for (store in matched) {
            distanceMeter(store)?.let { distances[store.name] = it }
        }

        val sorted = if (sortByDistance && distances.isNotEmpty()) {
            // 내 거리순: 가까운 가게부터
            matched.sortedBy { distances[it.name] ?: Float.MAX_VALUE }
        } else {
            // 검색순: 이름이 검색어로 시작하는 가게 -> 이름에 검색어가 들어간 가게 -> 나머지
            matched.sortedBy {
                val name = it.name.plain()
                when {
                    name.startsWith(q, ignoreCase = true) -> 0
                    name.contains(q, ignoreCase = true) -> 1
                    else -> 2
                }
            }
        }

        resultAdapter.updateItems(sorted, distances)
        showScreen(Screen.RESULTS)
        tvNoResult.text = if (keywordFilter.isEmpty()) "검색 결과가 없어요" else "조건에 맞는 가게가 없어요"
        tvNoResult.visibility = if (sorted.isEmpty()) View.VISIBLE else View.GONE
    }

    // 최근 검색어에 추가 (같은 검색어가 있으면 지우고 맨 위로 올린다)
    private fun addToHistory(keyword: String) {
        historyList.removeAll { it.keyword == keyword }

        val currentDate = SimpleDateFormat("MM.dd.", Locale.getDefault()).format(Date())
        historyList.add(0, SearchHistoryItem(keyword, currentDate))

        // 최근 검색어는 최대 20개까지만 보관한다.
        while (historyList.size > 20) {
            historyList.removeAt(historyList.size - 1)
        }

        searchAdapter.notifyDataSetChanged()
        saveHistory()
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

    // 검색 결과에서 가게를 선택했을 때: 선택한 가게 이름을 결과로 돌려주며 화면을 닫는다.
    // MainActivity는 이 이름을 받아 지도 카메라를 이동하고 정보창을 띄운다.
    private fun selectStore(store: CakeStore) {
        val resultIntent = Intent()
        resultIntent.putExtra("storeName", store.name)
        setResult(RESULT_OK, resultIntent)
        finish()
    }
}