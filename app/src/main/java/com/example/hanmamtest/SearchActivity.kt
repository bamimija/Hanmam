package com.example.hanmamtest

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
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

// 검색 결과(가게 목록) RecyclerView 어댑터
class SearchResultAdapter(
    private var items: List<CakeStore>,
    private val onItemClick: (CakeStore) -> Unit
) : RecyclerView.Adapter<SearchResultAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvName: TextView = view.findViewById(R.id.tvResultName)
        val tvAddress: TextView = view.findViewById(R.id.tvResultAddress)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_search_result, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val store = items[position]
        holder.tvName.text = store.name
        holder.tvAddress.text = store.address

        holder.itemView.setOnClickListener { onItemClick(store) }
    }

    override fun getItemCount(): Int = items.size

    // 검색어가 바뀔 때마다 결과 목록을 새로 갈아끼운다.
    fun updateItems(newItems: List<CakeStore>) {
        items = newItems
        notifyDataSetChanged()
    }
}

// 검색 화면 Activity
class SearchActivity : AppCompatActivity() {

    private lateinit var searchAdapter: RecentSearchAdapter
    private val historyList = mutableListOf<SearchHistoryItem>()

    private lateinit var resultAdapter: SearchResultAdapter

    private lateinit var rvSearchHistory: RecyclerView
    private lateinit var rvSearchResults: RecyclerView
    private lateinit var tvNoResult: TextView

    // 앨범에서 사진 고르기
    private val pickImage =
        registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) {
                Toast.makeText(this, "사진 선택됨: $uri", Toast.LENGTH_SHORT).show()
                // TODO: 이 uri를 SAM3 쪽으로 보내기
            } else {
                Toast.makeText(this, "선택 안 함", Toast.LENGTH_SHORT).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.layout_search_bar)

        val btnBack = findViewById<ImageView>(R.id.btnBack)
        val etSearch = findViewById<EditText>(R.id.etSearch)
        rvSearchHistory = findViewById(R.id.rvSearchHistory)
        rvSearchResults = findViewById(R.id.rvSearchResults)
        tvNoResult = findViewById(R.id.tvNoResult)

        // 1. 뒤로가기 버튼
        btnBack.setOnClickListener { finish() }

        // 카메라(앨범) 버튼
        val btnCamera = findViewById<ImageView>(R.id.btnCamera)
        btnCamera.setOnClickListener {
            pickImage.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }

        // 2. 키보드 자동으로 올리기
        etSearch.requestFocus()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(etSearch, InputMethodManager.SHOW_IMPLICIT)

        // 3. 최근 검색어 리사이클러뷰 설정
        searchAdapter = RecentSearchAdapter(
            items = historyList,
            onItemClick = { keyword ->
                etSearch.setText(keyword)
                etSearch.setSelection(keyword.length)
            },
            onDeleteClick = { position ->
                if (position in 0 until historyList.size) {
                    historyList.removeAt(position)
                    searchAdapter.notifyItemRemoved(position)
                }
            }
        )
        rvSearchHistory.layoutManager = LinearLayoutManager(this)
        rvSearchHistory.adapter = searchAdapter

        // 4. 검색 결과 리사이클러뷰 설정
        resultAdapter = SearchResultAdapter(
            items = emptyList(),
            onItemClick = { store -> selectStore(store) }
        )
        rvSearchResults.layoutManager = LinearLayoutManager(this)
        rvSearchResults.adapter = resultAdapter

        // 5. 가게 데이터 불러오기 (이미 MainActivity에서 불러왔으면 캐시된 걸 바로 사용)
        StoreRepository.loadStores(
            onComplete = { /* 데이터 준비 완료. 입력 중일 수도 있으니 다시 필터링 */
                filterStores(etSearch.text.toString())
            },
            onError = { }
        )

        // 6. 입력할 때마다 실시간으로 필터링
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                filterStores(s?.toString() ?: "")
            }
        })

        // 7. 검색(엔터) 이벤트 - 최근 검색어로 기록
        etSearch.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                val keyword = etSearch.text.toString().trim()
                if (keyword.isNotEmpty()) {
                    val currentDate = SimpleDateFormat("MM.dd.", Locale.getDefault()).format(Date())
                    historyList.add(0, SearchHistoryItem(keyword, currentDate))
                    searchAdapter.notifyItemInserted(0)
                }
                true
            } else {
                false
            }
        }
    }

    // 검색어에 맞게 가게 목록을 필터링해서 결과 리스트를 갱신한다.
    // 검색어가 비어있으면 최근 검색어 화면을, 아니면 결과 화면을 보여준다.
    private fun filterStores(keyword: String) {
        val trimmed = keyword.trim()

        if (trimmed.isEmpty()) {
            rvSearchHistory.visibility = View.VISIBLE
            rvSearchResults.visibility = View.GONE
            tvNoResult.visibility = View.GONE
            return
        }

        rvSearchHistory.visibility = View.GONE
        rvSearchResults.visibility = View.VISIBLE

        // 가게 이름, 주소, 설명뿐 아니라 캐릭터/컨셉/데코/모양/스타일/맛 등
        // 모든 태그를 통틀어 검색어가 포함된 가게를 찾는다.
        val filtered = StoreRepository.stores.filter { it.matchesKeyword(trimmed) }

        resultAdapter.updateItems(filtered)
        tvNoResult.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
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