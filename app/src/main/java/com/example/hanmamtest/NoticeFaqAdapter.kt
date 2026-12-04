package com.example.hanmamtest

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

// 공지사항 / FAQ 목록 어댑터: 한 줄을 누르면 내용이 펼쳐지고, 다시 누르면 접힌다.
class NoticeFaqAdapter(
    private var items: List<InfoItem>
) : RecyclerView.Adapter<NoticeFaqAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvTag: TextView = view.findViewById(R.id.tvInfoTag)
        val tvTitle: TextView = view.findViewById(R.id.tvInfoTitle)
        val tvSubtitle: TextView = view.findViewById(R.id.tvInfoSubtitle)
        val tvBody: TextView = view.findViewById(R.id.tvInfoBody)
        val ivArrow: ImageView = view.findViewById(R.id.ivInfoArrow)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_notice_faq, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]

        holder.tvTag.text = item.tag
        holder.tvTitle.text = item.title

        holder.tvSubtitle.text = item.subtitle
        holder.tvSubtitle.visibility = if (item.subtitle.isBlank()) View.GONE else View.VISIBLE

        holder.tvBody.text = item.body
        holder.tvBody.visibility = if (item.expanded) View.VISIBLE else View.GONE

        // 오른쪽 화살표: 접혀 있으면 ">" , 펼쳐져 있으면 아래를 가리키게 돌린다.
        holder.ivArrow.rotation = if (item.expanded) 90f else 0f

        holder.itemView.setOnClickListener {
            val pos = holder.adapterPosition
            if (pos == RecyclerView.NO_POSITION) return@setOnClickListener

            items[pos].expanded = !items[pos].expanded
            notifyItemChanged(pos)
        }
    }

    override fun getItemCount(): Int = items.size

    fun updateItems(newItems: List<InfoItem>) {
        items = newItems
        notifyDataSetChanged()
    }
}