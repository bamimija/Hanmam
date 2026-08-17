package com.example.hanmamtest

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import android.widget.TextView
import android.content.Context
import android.widget.Button
import android.widget.Toast
import android.content.Intent

class StoreDetailActivity : AppCompatActivity() {

    private val stores = listOf(
        CakeStore(
            "카페하이웨스트 익선점",
            "서울 종로구 돈화문로11다길 18",
            "당일예약이 가능한 레터링(문구 전용) 케이크 전문점",
            37.573120,
            126.990708,
            "https://www.instagram.com/cafe_highwaist/"
        ),
        CakeStore(
            "바이미디저트",
            "서울 종로구 대명1길 13 2층",
            "일부 디자인 한정, 당일 예약이 가능한 레터링/디자인 케이크 전문점",
            37.582956,
            127.000789,
            "https://www.instagram.com/byme_dessert/"
        ),
        CakeStore(
            "라따뚜이케이크",
            "서울 성동구 무학로 33 152동 1층 B106-1호",
            "레터링/디자인 케이크 전문점",
            37.568573,
            127.027965,
            "https://www.instagram.com/ratatou_lee_cake"
        ),
        CakeStore(
            "타이파 카페",
            "서울 성동구 마조로 24 지하1층",
            "일부 디자인 한정, 당일 예약이 가능한 레터링/디자인 케이크 전문점",
            37.559845,
            127.041276,
            "https://www.instagram.com/typababy.kr"
        ),
        CakeStore(
            "웨스턴챕터",
            "서울 성동구 서울숲2길 12-8 2층",
            "다양한 맛의 당일 예약이 가능한 레터링(문구 전용) 케이크 전문점",
            37.547147,
            127.039773,
            "https://www.instagram.com/westernchapter/"
        ),
        CakeStore(
            "케익다방 성수점",
            "서울 성동구 연무장9길 10-1 2층 202호",
            "일부 디자인 한정, 당일 예약이 가능한 레터링/디자인 케이크 전문점",
            37.543133,
            127.056166,
            "https://www.instagram.com/cakedabang_ss"
        ),
        CakeStore(
            "어썸스윗 성수",
            "서울 성동구 뚝섬로 409 3층",
            "당일 예약이 가능한 레터링 케이크 전문점",
            37.538672,
            127.056136,
            "https://www.instagram.com/awesome_sweet_"
        ),
        CakeStore(
            "케익다방 건대본점",
            "서울 광진구 동일로20길 83 201호",
            "일부 디자인 한정, 당일 예약이 가능한 레터링/디자인 케이크 전문점",
            37.540165,
            127.068122,
            "https://www.instagram.com/cakedabang"
        ),
        CakeStore(
            "리피케이크 건대점",
            "서울 광진구 능동로3라길 13 1층 102호",
            "레터링/디자인 케이크 전문점",
            37.534595,
            127.064844,
            "https://www.instagram.com/leafy_cake"
        )

    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_store_detail)

        val storeName = intent.getStringExtra("storeName")

        val store = stores.find {
            it.name == storeName
        }

        val txtName = findViewById<TextView>(R.id.txtName)
        val txtAddress = findViewById<TextView>(R.id.txtAddress)
        val txtDesc = findViewById<TextView>(R.id.txtDesc)

        store?.let {

            txtName.text = it.name
            txtAddress.text = it.address
            txtDesc.text = it.description

        }

        val btnBookmark = findViewById<Button>(R.id.btnBookmark)

        btnBookmark.setOnClickListener {

            val prefs = getSharedPreferences(
                "bookmark",
                Context.MODE_PRIVATE
            )

            val oldList = prefs.getStringSet(
                "stores",
                mutableSetOf()
            )?.toMutableSet() ?: mutableSetOf()

            store?.let {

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
}