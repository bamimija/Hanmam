package com.example.hanmamtest

import android.content.Context
import android.content.Intent
import android.graphics.Color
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
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.hanmamtest.R // ★ R 파일 import 필수
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts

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

// 입력 중에 보여주는 자동완성 RecyclerView 어댑터
// 입력한 글자와 일치하는 부분은 파란색으로 표시한다.
class SuggestionAdapter(
    private var items: List<String>,
    private var query: String,
    private val onItemClick: (String) -> Unit
) : RecyclerView.Adapter<SuggestionAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvSuggestion: TextView = view.findViewById(R.id.tvSuggestion)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_suggestion, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val text = items[position]

        val spannable = SpannableString(text)
        val start = text.indexOf(query, ignoreCase = true)
        if (start >= 0 && query.isNotEmpty()) {
            spannable.setSpan(
                ForegroundColorSpan(Color.parseColor("#2F6BFF")),
                start,
                start + query.length,
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        holder.tvSuggestion.text = spannable

        holder.itemView.setOnClickListener { onItemClick(text) }
    }

    override fun getItemCount(): Int = items.size

    fun updateItems(newItems: List<String>, newQuery: String) {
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

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvName: TextView = view.findViewById(R.id.tvResultName)
        val tvDescription: TextView = view.findViewById(R.id.tvResultDescription)
        val tvTags: TextView = view.findViewById(R.id.tvResultTags)
        val tvAddress: TextView = view.findViewById(R.id.tvResultAddress)
        val ivPhoto: ImageView = view.findViewById(R.id.ivPhoto)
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

        // 대표 태그를 "#레터링 #디자인 #산리오" 형태로 보여준다. 태그가 없으면 줄 자체를 숨긴다.
        val tags = store.displayTags()
        if (tags.isEmpty()) {
            holder.tvTags.visibility = View.GONE
        } else {
            holder.tvTags.visibility = View.VISIBLE
            holder.tvTags.text = tags.joinToString(" ") { "#$it" }
        }

        // 가게 사진: imageUrl이 없으면 임시 이미지(회색 칸 + 아이콘)만 보여준다.
        // 가게별 사진을 넣을 때는 아래 주석의 Glide 코드를 켜면 된다.
        if (store.imageUrl.isBlank()) {
            holder.ivPhoto.visibility = View.GONE
        } else {
            holder.ivPhoto.visibility = View.VISIBLE
            // Glide.with(holder.itemView).load(store.imageUrl).centerCrop().into(holder.ivPhoto)
        }

        holder.itemView.setOnClickListener { onItemClick(store) }
    }

    override fun getItemCount(): Int = items.size

    // 검색할 때마다 결과 목록을 새로 갈아끼운다.
    fun updateItems(newItems: List<CakeStore>) {
        items = newItems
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

    private lateinit var searchAdapter: RecentSearchAdapter
    private val historyList = mutableListOf<SearchHistoryItem>()

    private lateinit var suggestionAdapter: SuggestionAdapter
    private lateinit var resultAdapter: SearchResultAdapter

    private lateinit var etSearch: EditText
    private lateinit var rvSearchHistory: RecyclerView
    private lateinit var rvSuggestions: RecyclerView
    private lateinit var rvSearchResults: RecyclerView
    private lateinit var tvNoResult: TextView

    // 사진 검색 (카메라 버튼 → 앨범 → PC 검색 서버). 자세한 건 PhotoSearch.kt
    private lateinit var photoSearch: PhotoSearchController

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

        val btnBack = findViewById<ImageView>(R.id.btnBack)
        etSearch = findViewById(R.id.etSearch)
        rvSearchHistory = findViewById(R.id.rvSearchHistory)
        rvSuggestions = findViewById(R.id.rvSuggestions)
        rvSearchResults = findViewById(R.id.rvSearchResults)
        tvNoResult = findViewById(R.id.tvNoResult)

        // 사진 검색 결과도 rvSearchResults 에 보여준다 (어댑터만 바꿔서)
        photoSearch = PhotoSearchController(
            activity = this,
            recyclerView = rvSearchResults,
            messageView = tvNoResult,
            onShow = { showScreen(Screen.PHOTO) },
            onStoreSelected = { store -> selectStore(store) }
        )

        // 폰에 저장해둔 최근 검색어 불러오기 (어댑터를 만들기 전에 채워둔다)
        loadHistory()

        // 최근검색 칩: 누르면 검색창을 비우고 최근 검색어 목록으로 돌아간다.
        findViewById<TextView>(R.id.chipRecent).setOnClickListener {
            suppressTextWatcher = true
            etSearch.setText("")
            suppressTextWatcher = false
            showScreen(Screen.HISTORY)
        }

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

        // 2. 키보드 자동으로 올리기
        etSearch.requestFocus()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(etSearch, InputMethodManager.SHOW_IMPLICIT)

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
            onItemClick = { suggestion -> performSearch(suggestion) }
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
                when (screen) {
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

        suggestionAdapter.updateItems(buildSuggestions(query), query)
        showScreen(Screen.SUGGESTIONS)
    }

    // 자동완성 후보 만들기: 가게 이름 + 태그(캐릭터, 컨셉 등) 중 검색어가 들어간 것.
    // 검색어로 시작하는 항목을 먼저, 최대 10개까지 보여준다.
    private fun buildSuggestions(query: String): List<String> {
        val stores = StoreRepository.stores

        val names = stores.map { it.name }
        val tags = stores.flatMap { it.allTags() }

        return (names + tags)
            .distinct()
            .filter { it.contains(query, ignoreCase = true) }
            .sortedBy { if (it.startsWith(query, ignoreCase = true)) 0 else 1 }
            .take(10)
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

    // 검색어에 맞는 가게 카드 목록을 화면에 그린다.
    private fun renderResults(query: String) {
        // 가게 이름, 주소, 설명뿐 아니라 캐릭터/컨셉/데코/모양/스타일/맛 등
        // 모든 태그를 통틀어 검색어가 포함된 가게를 찾는다.
        val filtered = StoreRepository.stores.filter { it.matchesKeyword(query) }

        resultAdapter.updateItems(filtered)
        showScreen(Screen.RESULTS)
        tvNoResult.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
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