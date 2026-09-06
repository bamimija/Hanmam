package com.example.hanmamtest

import android.content.Context
import android.os.Bundle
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

// 검색 화면 Activity
class SearchActivity : AppCompatActivity() {

    private lateinit var searchAdapter: RecentSearchAdapter
    private val historyList = mutableListOf<SearchHistoryItem>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.layout_search_bar)

        val btnBack = findViewById<ImageView>(R.id.btnBack)
        val etSearch = findViewById<EditText>(R.id.etSearch)
        val rvSearchHistory = findViewById<RecyclerView>(R.id.rvSearchHistory)

        // 1. 뒤로가기 버튼
        btnBack.setOnClickListener { finish() }

        // 2. 키보드 자동으로 올리기
        etSearch.requestFocus()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(etSearch, InputMethodManager.SHOW_IMPLICIT)

        // 3. 리사이클러뷰 설정
        searchAdapter = RecentSearchAdapter(
            items = historyList,
            onItemClick = { keyword ->
                etSearch.setText(keyword)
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

        // 4. 검색 엔터 이벤트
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
}