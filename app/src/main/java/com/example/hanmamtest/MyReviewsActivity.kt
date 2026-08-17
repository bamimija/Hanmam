package com.example.hanmamtest

import android.content.Context
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.json.JSONArray

class MyReviewsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_my_reviews)

        val recyclerView =
            findViewById<RecyclerView>(
                R.id.recyclerViewReviews
            )

        val reviews = loadReviews()

        recyclerView.layoutManager =
            LinearLayoutManager(this)

        recyclerView.adapter =
            MyReviewAdapter(reviews)
    }

    private fun loadReviews(): List<MyReview> {

        val prefs = getSharedPreferences(
            "review",
            Context.MODE_PRIVATE
        )

        val savedReviews =
            prefs.getString(
                "reviews",
                "[]"
            ) ?: "[]"

        val jsonArray =
            JSONArray(savedReviews)

        val reviewList =
            mutableListOf<MyReview>()

        for (i in 0 until jsonArray.length()) {

            val json =
                jsonArray.getJSONObject(i)

            reviewList.add(
                MyReview(
                    storeName =
                        json.getString("storeName"),

                    rating =
                        json.getDouble("rating")
                            .toFloat(),

                    review =
                        json.getString("review")
                )
            )
        }

        return reviewList
    }
}