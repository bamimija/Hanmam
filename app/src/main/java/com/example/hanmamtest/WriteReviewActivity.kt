package com.example.hanmamtest

import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.RatingBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class WriteReviewActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_write_review)

        // 상태바 / 내비게이션바 / 키보드에 가리지 않게 위아래 여백을 맞춘다 (문의하기 화면과 같은 방식)
        val root = findViewById<View>(R.id.layoutWriteReviewRoot)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(0, bars.top, 0, maxOf(bars.bottom, ime.bottom))
            insets
        }

        findViewById<ImageView>(R.id.btnBackWriteReview).setOnClickListener { finish() }

        val storeName =
            intent.getStringExtra("storeName") ?: "가게 이름"

        val txtStoreName =
            findViewById<TextView>(R.id.txtReviewStoreName)

        val editNickname =
            findViewById<EditText>(R.id.editNickname)

        val ratingBar =
            findViewById<RatingBar>(R.id.ratingBar)

        val editReview =
            findViewById<EditText>(R.id.editReview)

        val btnSubmit =
            findViewById<TextView>(R.id.btnSubmitReview)

        txtStoreName.text = storeName

        btnSubmit.setOnClickListener {

            val rating = ratingBar.rating
            val reviewText =
                editReview.text.toString().trim()

            // 닉네임을 비워두면 "익명"으로 저장
            val nickname =
                editNickname.text.toString().trim().ifEmpty { "익명" }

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

            // 저장하는 동안 버튼을 막아서 중복 등록을 방지 (흐리게 보여준다)
            btnSubmit.isEnabled = false
            btnSubmit.alpha = 0.5f
            btnSubmit.text = "등록 중..."

            // 리뷰 저장 (파이어스토어)
            ReviewRepository.addReview(
                review = Review(
                    storeName = storeName,
                    nickname = nickname,
                    rating = rating.toInt(),
                    content = reviewText,
                    createdAt = System.currentTimeMillis(),
                    authorId = UserIdentity.getId(this)
                ),
                onSuccess = {
                    Toast.makeText(
                        this,
                        "리뷰가 등록되었습니다.",
                        Toast.LENGTH_SHORT
                    ).show()

                    finish()
                },
                onError = { e ->
                    btnSubmit.isEnabled = true
                    btnSubmit.alpha = 1f
                    btnSubmit.text = "리뷰 등록"

                    Toast.makeText(
                        this,
                        "리뷰 등록 실패: ${e.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            )
        }
    }
}