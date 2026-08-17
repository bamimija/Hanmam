package com.example.hanmamtest

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

data class MyReview(
    val storeName: String,
    val rating: Float,
    val review: String
)

class MyReviewAdapter(
    private val reviews: List<MyReview>
) : RecyclerView.Adapter<MyReviewAdapter.ViewHolder>() {

    class ViewHolder(view: View) :
        RecyclerView.ViewHolder(view) {

        val storeName: TextView =
            view.findViewById(R.id.txtReviewStore)

        val rating: TextView =
            view.findViewById(R.id.txtReviewRating)

        val review: TextView =
            view.findViewById(R.id.txtReviewContent)
    }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): ViewHolder {

        val view = LayoutInflater.from(parent.context)
            .inflate(
                R.layout.item_my_review,
                parent,
                false
            )

        return ViewHolder(view)
    }

    override fun onBindViewHolder(
        holder: ViewHolder,
        position: Int
    ) {

        val item = reviews[position]

        holder.storeName.text =
            item.storeName

        holder.rating.text =
            "⭐ ${item.rating}점"

        holder.review.text =
            item.review
    }

    override fun getItemCount(): Int {
        return reviews.size
    }
}