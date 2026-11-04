package com.example.hanmamtest

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class MyReviewsActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_my_reviews)

        recyclerView =
            findViewById<RecyclerView>(
                R.id.recyclerViewReviews
            )

        recyclerView.layoutManager =
            LinearLayoutManager(this)

        // 처음엔 빈 목록으로 시작하고, Firestore에서 불러온 뒤에 채운다.
        recyclerView.adapter =
            MyReviewAdapter(emptyList())
    }

    // 리뷰를 쓰고 돌아왔을 때도 새 리뷰가 보이도록 onResume에서 불러온다.
    override fun onResume() {
        super.onResume()
        loadReviews()
    }

    // 내가 쓴 리뷰를 Firestore에서 불러온다.
    // (예전에는 폰 내부 저장소 SharedPreferences에서 읽었는데,
    //  이제 리뷰는 Firestore에 저장되므로 거기서 내 ID로 쓴 리뷰만 가져온다)
    private fun loadReviews() {

        ReviewRepository.loadMyReviews(
            authorId = UserIdentity.getId(this),
            onComplete = { reviews ->

                // 기존 MyReviewAdapter가 쓰는 MyReview 형태로 변환
                val reviewList = reviews.map {
                    MyReview(
                        storeName = it.storeName,
                        rating = it.rating.toFloat(),
                        review = it.content
                    )
                }

                recyclerView.adapter =
                    MyReviewAdapter(reviewList)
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