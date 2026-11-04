package com.example.hanmamtest

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import android.widget.TextView
import android.content.Context
import android.widget.Button
import android.widget.Toast
import android.content.Intent
import java.util.Locale

class StoreDetailActivity : AppCompatActivity() {

    // 리뷰를 다시 불러올 때(onResume) 쓰기 위해 가게 이름을 들고 있는다.
    private var currentStoreName: String? = null

    private lateinit var reviewAdapter: ReviewAdapter
    private lateinit var txtReview: TextView
    private lateinit var txtRatingSummary: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_store_detail)

        val storeName = intent.getStringExtra("storeName")
        currentStoreName = storeName

        val txtName = findViewById<TextView>(R.id.txtName)
        val txtAddress = findViewById<TextView>(R.id.txtAddress)
        val txtDesc = findViewById<TextView>(R.id.txtDesc)

        // 이름은 인텐트로 받은 걸 먼저 바로 보여주고,
        // 주소/설명은 Firestore에서 불러온 가게 목록(StoreRepository)에서 찾아서 채운다.
        // (이미 지도 화면에서 불러온 적이 있으면 캐시를 바로 쓴다)
        txtName.text = storeName

        StoreRepository.loadStores(
            onComplete = { loadedStores ->
                val store = loadedStores.find {
                    it.name == storeName
                }

                store?.let {

                    txtName.text = it.name
                    txtAddress.text = it.address
                    txtDesc.text = it.description

                }
            },
            onError = { e ->
                Toast.makeText(
                    this,
                    "가게 정보 불러오기 실패: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        )

        // 리뷰 목록 설정
        txtReview = findViewById(R.id.txtReview)
        txtRatingSummary = findViewById(R.id.txtRatingSummary)

        val rvReviews = findViewById<RecyclerView>(R.id.rvReviews)
        reviewAdapter = ReviewAdapter(emptyList())
        rvReviews.layoutManager = LinearLayoutManager(this)
        rvReviews.adapter = reviewAdapter

        val btnBookmark = findViewById<Button>(R.id.btnBookmark)

        btnBookmark.setOnClickListener {

            if (storeName == null) return@setOnClickListener

            val prefs = getSharedPreferences(
                "bookmark",
                Context.MODE_PRIVATE
            )

            val oldList = prefs.getStringSet(
                "stores",
                mutableSetOf()
            )?.toMutableSet() ?: mutableSetOf()

            oldList.add(storeName)

            prefs.edit()
                .putStringSet(
                    "stores",
                    oldList
                )
                .apply()

            Toast.makeText(
                this,
                "북마크 저장 완료",
                Toast.LENGTH_SHORT
            ).show()
        }

        val btnWriteReview =
            findViewById<Button>(R.id.btnWriteReview)

        btnWriteReview.setOnClickListener {

            val intent = Intent(
                this,
                WriteReviewActivity::class.java
            )

            intent.putExtra(
                "storeName",
                storeName
            )

            startActivity(intent)
        }

    }

    // 리뷰 작성 화면에서 돌아왔을 때도 새 리뷰가 바로 보이도록 onResume에서 불러온다.
    override fun onResume() {
        super.onResume()
        loadReviews()
    }

    // 이 가게의 리뷰를 Firestore에서 불러와 목록과 평균 별점을 갱신한다.
    private fun loadReviews() {
        val storeName = currentStoreName ?: return

        ReviewRepository.loadReviews(
            storeName = storeName,
            onComplete = { reviews ->
                reviewAdapter.updateItems(reviews)

                if (reviews.isEmpty()) {
                    txtReview.visibility = View.VISIBLE
                    txtRatingSummary.visibility = View.GONE
                } else {
                    txtReview.visibility = View.GONE

                    val average = reviews.map { it.rating }.average()
                    txtRatingSummary.text =
                        String.format(Locale.US, "★ %.1f  (리뷰 %d개)", average, reviews.size)
                    txtRatingSummary.visibility = View.VISIBLE
                }
            },
            onError = { e ->
                Toast.makeText(
                    this,
                    "리뷰 불러오기 실패: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        )
    }
}