package com.example.hanmamtest

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

// 마이페이지 > 리뷰와 평가: 내가 쓴 리뷰를 모든 가게에서 모아서 최신순으로 보여준다.
// 리뷰는 Firestore 에 저장돼 있고, 이 폰의 고유 ID(UserIdentity)로 쓴 것만 불러온다.
class MyReviewsActivity : AppCompatActivity() {

    private lateinit var reviewAdapter: ReviewAdapter
    private lateinit var txtCount: TextView
    private lateinit var txtEmpty: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_my_reviews)

        // 상태바 / 내비게이션바에 가리지 않게 위아래 여백을 맞춘다.
        val root = findViewById<View>(R.id.layoutMyReviewsRoot)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }

        findViewById<ImageView>(R.id.btnBackMyReviews).setOnClickListener { finish() }

        txtCount = findViewById(R.id.txtMyReviewsCount)
        txtEmpty = findViewById(R.id.txtMyReviewsEmpty)

        // 리뷰를 누르면 그 가게의 상세 화면으로 이동한다. (가게 이름이 리뷰 위에 같이 보인다)
        reviewAdapter = ReviewAdapter(
            items = emptyList(),
            showStoreName = true,
            onItemClick = { review ->
                val intent = Intent(this, StoreDetailActivity::class.java)
                intent.putExtra("storeName", review.storeName)
                startActivity(intent)
            }
        )

        val recyclerView = findViewById<RecyclerView>(R.id.recyclerViewReviews)
        recyclerView.layoutManager = LinearLayoutManager(this)
        recyclerView.adapter = reviewAdapter
    }

    // 상세 화면에서 돌아왔을 때도 최신 상태가 보이도록 onResume에서 불러온다.
    override fun onResume() {
        super.onResume()
        loadMyReviews()
    }

    private fun loadMyReviews() {
        ReviewRepository.loadMyReviews(
            authorId = UserIdentity.getId(this),
            onComplete = { reviews ->
                reviewAdapter.updateItems(reviews)

                txtCount.text = "내가 쓴 리뷰 ${reviews.size}개"
                txtEmpty.visibility = if (reviews.isEmpty()) View.VISIBLE else View.GONE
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