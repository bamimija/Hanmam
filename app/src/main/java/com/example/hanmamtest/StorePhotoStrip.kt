package com.example.hanmamtest

import android.app.Dialog
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

// 상세페이지 사진: 가게 정보 카드 안의 작은 사진 줄 + 사진을 누르면 원본 비율로 크게 보기.
// 사진 주소는 Firestore stores 문서의 imageUrl·photoUrls (PC 검색 서버 주소라서 Tailscale 이 켜져 있어야 보인다).
// 레이아웃은 res/layout/view_store_photos.xml, 작은 사진 받는 건 PhotoSearch.kt 의 RemoteImage 를 같이 쓴다.
object StorePhotoStrip {

    private const val PHOTO_DP = 88   // 정사각형 한 칸 크기
    private const val GAP_DP = 8      // 칸 사이 간격

    private val pool = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    // strip: 작은 사진 줄(view_store_photos.xml), bigImage: 상세 위 큰 사진 (둘 다 누르면 원본 보기)
    fun bind(strip: View?, urls: List<String>, bigImage: ImageView? = null, bigUrl: String = "") {
        if (bigImage != null && bigUrl.isNotBlank()) {
            bigImage.setOnClickListener { showOriginal(bigImage, bigUrl) }
        }

        if (strip == null) return
        val row = strip.findViewById<LinearLayout>(R.id.layoutStorePhotos) ?: return
        row.removeAllViews()

        val photos = urls.filter { it.isNotBlank() }
        if (photos.isEmpty()) {
            strip.visibility = View.GONE
            return
        }
        strip.visibility = View.VISIBLE

        val density = strip.resources.displayMetrics.density
        val size = (PHOTO_DP * density).toInt()
        val gap = (GAP_DP * density).toInt()

        photos.forEachIndexed { i, url ->
            val image = ImageView(strip.context).apply {
                layoutParams = LinearLayout.LayoutParams(size, size).apply {
                    if (i > 0) marginStart = gap
                }
                scaleType = ImageView.ScaleType.CENTER_CROP
                setBackgroundResource(R.drawable.bg_store_photo)   // 사진 받는 동안 보이는 둥근 회색 칸
                clipToOutline = true                                // 사진도 둥근 모서리에 맞춰 자른다
                contentDescription = "가게 사진 ${i + 1}"
            }
            image.setOnClickListener { showOriginal(image, url) }
            row.addView(image)
            RemoteImage.load(image, url)
        }
    }

    // 서버 사진 주소의 big·small 자리를 full 로 바꾸면 원본 비율 사진이 온다 (store_photo_common.py 참고)
    private fun originalUrl(url: String): String =
        url.replace("/api/store_photo/big/", "/api/store_photo/full/")
            .replace("/api/store_photo/small/", "/api/store_photo/full/")

    // 사진을 화면 가득 원본 비율로 보여준다. 사진을 누르거나 뒤로가기를 누르면 닫힌다.
    private fun showOriginal(from: ImageView, url: String) {
        val context = from.context
        val dialog = Dialog(context, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val image = ImageView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            scaleType = ImageView.ScaleType.FIT_CENTER
            setBackgroundColor(Color.BLACK)
            contentDescription = "가게 사진 크게 보기"
        }
        // 원본을 받는 동안은 지금 보이는 사진을 먼저 보여준다
        val shown = from.drawable
        if (shown is BitmapDrawable) image.setImageBitmap(shown.bitmap)
        image.setOnClickListener { dialog.dismiss() }
        dialog.setContentView(image)
        dialog.show()

        val fullUrl = originalUrl(url)
        pool.execute {
            val bmp: Bitmap? = try {
                val conn = URL(fullUrl).openConnection() as HttpURLConnection
                conn.connectTimeout = 10_000
                conn.readTimeout = 20_000
                try {
                    conn.inputStream.use { BitmapFactory.decodeStream(it) }
                } finally {
                    conn.disconnect()
                }
            } catch (e: Exception) {
                null
            }
            main.post {
                if (bmp != null && dialog.isShowing) image.setImageBitmap(bmp)
            }
        }
    }
}
