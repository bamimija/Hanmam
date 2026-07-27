package com.example.hanmamtest

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import android.content.Context
import android.content.Intent
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class FavoriteActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_favorite)

        val storeName = intent.getStringExtra("storeName")

        val recyclerView =
            findViewById<RecyclerView>(R.id.recyclerViewFavorite)

        val prefs = getSharedPreferences(
            "bookmark",
            Context.MODE_PRIVATE
        )

        val bookmarkList = prefs.getStringSet(
            "stores",
            mutableSetOf()
        )?.toList() ?: emptyList()

        recyclerView.layoutManager =
            LinearLayoutManager(this)

        recyclerView.adapter = FavoriteAdapter(bookmarkList) { storeName ->

            val intent = Intent(
                this,
                StoreDetailActivity::class.java
            )

            intent.putExtra(
                "storeName",
                storeName
            )

            startActivity(intent)
        }
    }
}