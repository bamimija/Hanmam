package com.example.hanmamtest

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class MyPageActivity : AppCompatActivity() {

    private lateinit var txtBookmarkCount: TextView
    private lateinit var txtReviewCount: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_my_page)

        // 상태바 / 내비게이션바에 가리지 않게 위아래 여백을 맞춘다.
        val root = findViewById<View>(R.id.layoutMyPageRoot)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }

        findViewById<ImageView>(R.id.btnBackMyPage).setOnClickListener { finish() }

        txtBookmarkCount = findViewById(R.id.txtMyBookmarkCount)
        txtReviewCount = findViewById(R.id.txtMyReviewCount)

        val menuNotice = findViewById<LinearLayout>(R.id.menuNotice)
        val menuFaq = findViewById<LinearLayout>(R.id.menuFaq)
        val menuInquiry = findViewById<LinearLayout>(R.id.menuInquiry)
        val menuReview = findViewById<LinearLayout>(R.id.menuReview)
        val menuSetting = findViewById<LinearLayout>(R.id.menuSetting)

        // 공지사항 화면으로 이동
        menuNotice.setOnClickListener {
            startActivity(Intent(this, NoticeActivity::class.java))
        }

        // FAQ 화면으로 이동
        menuFaq.setOnClickListener {
            startActivity(Intent(this, FaqActivity::class.java))
        }

        // 문의하기 화면으로 이동
        menuInquiry.setOnClickListener {
            startActivity(Intent(this, InquiryActivity::class.java))
        }

        // 리뷰와 평가: 내가 쓴 리뷰 화면
        menuReview.setOnClickListener {
            startActivity(Intent(this, MyReviewsActivity::class.java))
        }

        menuSetting.setOnClickListener {
            startActivity(Intent(this, SettingActivity::class.java))
        }

        // 프로필 카드의 "북마크" 숫자를 누르면 북마크한 가게 화면으로
        findViewById<View>(R.id.layoutStatBookmark).setOnClickListener {
            startActivity(Intent(this, FavoriteActivity::class.java))
        }

        // 프로필 카드의 "리뷰" 숫자를 누르면 리뷰와 평가 화면으로
        findViewById<View>(R.id.layoutStatReview).setOnClickListener {
            startActivity(Intent(this, MyReviewsActivity::class.java))
        }
    }

    // 북마크를 바꾸거나 리뷰를 쓰고 돌아왔을 때도 숫자가 맞도록 onResume에서 센다.
    override fun onResume() {
        super.onResume()
        loadCounts()
    }

    // 북마크 개수(폰에 저장된 값)와 내가 쓴 리뷰 개수(Firestore)를 센다.
    private fun loadCounts() {
        val saved = getSharedPreferences("bookmark", Context.MODE_PRIVATE)
            .getStringSet("stores", emptySet()) ?: emptySet()
        txtBookmarkCount.text = saved.size.toString()

        ReviewRepository.loadMyReviews(
            authorId = UserIdentity.getId(this),
            onComplete = { reviews -> txtReviewCount.text = reviews.size.toString() },
            onError = { txtReviewCount.text = "-" }
        )
    }
}