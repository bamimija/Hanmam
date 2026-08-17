package com.example.hanmamtest

import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity

class MyPageActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_my_page)

        val menuReport = findViewById<LinearLayout>(R.id.menuReport)
        val menuReview = findViewById<LinearLayout>(R.id.menuReview)
        val menuSetting = findViewById<LinearLayout>(R.id.menuSetting)

        menuReport.setOnClickListener {
            // 제보한 가게 화면으로 이동
        }

        menuReview.setOnClickListener {
            // 리뷰 화면으로 이동
        }

        menuSetting.setOnClickListener {
            startActivity(Intent(this, SettingActivity::class.java))
        }

        findViewById<LinearLayout>(R.id.menuReview)
            .setOnClickListener {

                val intent = Intent(
                    this,
                    MyReviewsActivity::class.java
                )

                startActivity(intent)
            }

    }
}