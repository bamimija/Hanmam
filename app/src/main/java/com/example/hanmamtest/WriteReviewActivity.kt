package com.example.hanmamtest

import android.content.Context
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.RatingBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONArray
import org.json.JSONObject

class WriteReviewActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_write_review)

        val storeName =
            intent.getStringExtra("storeName") ?: "가게 이름"

        val txtStoreName =
            findViewById<TextView>(R.id.txtReviewStoreName)

        val ratingBar =
            findViewById<RatingBar>(R.id.ratingBar)

        val editReview =
            findViewById<EditText>(R.id.editReview)

        val btnSubmit =
            findViewById<Button>(R.id.btnSubmitReview)

        txtStoreName.text = storeName

        btnSubmit.setOnClickListener {

            val rating = ratingBar.rating
            val reviewText =
                editReview.text.toString().trim()

            if (rating == 0f) {
                Toast.makeText(
                    this,
                    "별점을 선택해주세요.",
                    Toast.LENGTH_SHORT
                ).show()

                return@setOnClickListener
            }

            if (reviewText.isEmpty()) {
                Toast.makeText(
                    this,
                    "리뷰 내용을 입력해주세요.",
                    Toast.LENGTH_SHORT
                ).show()

                return@setOnClickListener
            }

            // 리뷰 저장
            saveReview(
                storeName,
                rating,
                reviewText
            )

            Toast.makeText(
                this,
                "리뷰가 등록되었습니다.",
                Toast.LENGTH_SHORT
            ).show()

            finish()
        }
    }

    private fun saveReview(
        storeName: String,
        rating: Float,
        reviewText: String
    ) {

        val prefs = getSharedPreferences(
            "review",
            Context.MODE_PRIVATE
        )

        val oldReviews =
            prefs.getString(
                "reviews",
                "[]"
            ) ?: "[]"

        val reviews = JSONArray(oldReviews)

        val review = JSONObject()

        review.put(
            "storeName",
            storeName
        )

        review.put(
            "rating",
            rating
        )

        review.put(
            "review",
            reviewText
        )

        reviews.put(review)

        prefs.edit()
            .putString(
                "reviews",
                reviews.toString()
            )
            .apply()
    }
}