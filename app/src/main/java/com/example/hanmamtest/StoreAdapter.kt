package com.example.hanmamtest

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

// 리스트뷰 그룹뷰
class StoreAdapter(
    private val stores: List<NearbyStore>,
    private val onClick: (NearbyStore) -> Unit
) : RecyclerView.Adapter<StoreAdapter.StoreViewHolder>() {

    class StoreViewHolder(view: View) :
        RecyclerView.ViewHolder(view) {

        val name: TextView =
            view.findViewById(R.id.txtStoreName)

        val distance: TextView =
            view.findViewById(R.id.txtStoreDistance)
    }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): StoreViewHolder {

        val view = LayoutInflater.from(parent.context)
            .inflate(
                R.layout.item_store,
                parent,
                false
            )

        return StoreViewHolder(view)
    }

    override fun onBindViewHolder(
        holder: StoreViewHolder,
        position: Int
    ) {
        val store = stores[position]

        holder.name.text = store.name
        holder.distance.text = store.distance

        holder.itemView.setOnClickListener {
            onClick(store)
        }
    }

    override fun getItemCount(): Int = stores.size
}