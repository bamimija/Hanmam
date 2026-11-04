package com.example.hanmamtest

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// 리뷰 목록 어댑터 (가게 상세 화면, 마이페이지 "내 리뷰" 화면에서 같이 쓴다)
// showStoreName = true 이면 리뷰 위에 가게 이름도 보여준다 (마이페이지용)
class ReviewAdapter(
    private var items: List<Review>,
    private val showStoreName: Boolean = false,
    private val onItemClick: ((Review) -> Unit)? = null
) : RecyclerView.Adapter<ReviewAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvStoreName: TextView = view.findViewById(R.id.tvReviewStoreName)
        val tvNickname: TextView = view.findViewById(R.id.tvReviewNickname)
        val tvDate: TextView = view.findViewById(R.id.tvReviewDate)
        val tvStars: TextView = view.findViewById(R.id.tvReviewStars)
        val tvContent: TextView = view.findViewById(R.id.tvReviewContent)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_review, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val review = items[position]

        if (showStoreName) {
            holder.tvStoreName.visibility = View.VISIBLE
            holder.tvStoreName.text = review.storeName
        } else {
            holder.tvStoreName.visibility = View.GONE
        }

        holder.tvNickname.text = review.nickname
        holder.tvDate.text =
            SimpleDateFormat("yyyy.MM.dd", Locale.getDefault()).format(Date(review.createdAt))

        // 별점을 ★★★★☆ 모양으로 표시
        val filled = review.rating.coerceIn(0, 5)
        holder.tvStars.text = "★".repeat(filled) + "☆".repeat(5 - filled)

        holder.tvContent.text = review.content

        holder.itemView.setOnClickListener { onItemClick?.invoke(review) }
    }

    override fun getItemCount(): Int = items.size

    fun updateItems(newItems: List<Review>) {
        items = newItems
        notifyDataSetChanged()
    }
}