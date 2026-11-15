package com.example.hanmamtest

// 사진(카메라) 검색
// 앨범에서 고른 케이크 사진을 PC 검색 서버(search3_server.py)로 보내고, 비슷한 케이크가 있는 가게 목록을 받는다.
// 자르기(SAM 3) · 유사도(DINOv2) · 가게마다 제일 비슷한 사진 1장 · 정렬 · 컷(MIN_SCORE)까지 전부 서버가 해서 보내주므로
// 앱은 받은 순서대로 보여주기만 한다. 컷을 바꿔도 앱은 안 고쳐도 된다.
//
// 쓰는 곳: SearchActivity (카메라 버튼 → 앨범 → PhotoSearchController.search(uri))
// 서버 주소: 처음 카메라 버튼을 누를 때 물어보고, 카메라 버튼을 길게 누르면 바꿀 수 있다.
//   집 와이파이  : 검색 서버 창에 뜨는 "폰에서 열기" 주소 (http://192.168.x.x:8000)
//   학교·밖     : Tailscale 주소 (http://100.x.x.x:8000)  — 폰과 PC 둘 다 Tailscale 켜기
//   에뮬레이터   : http://10.0.2.2:8000
// 새 라이브러리 없이 HttpURLConnection + org.json 만 쓴다 (build.gradle 안 바꿔도 됨).
// http 주소라서 AndroidManifest.xml 의 <application> 에 android:usesCleartextTraffic="true" 가 필요하다.
//
// 팀원 메모
//  · 결과 목록 모양을 바꾸려면 PhotoSearchAdapter 만 고치면 된다 (지금은 글자 검색 카드 item_search_result 재사용).
//  · 서버 응답(JSON) 전체 형식은 PC 의 search3_server.py 맨 위 설명에 있다.
//    results = 가게 목록 (이미 유사도 순 정렬 + 컷 + 가게별 1장). 앱에서 다시 정렬·컷 할 필요 없음.
//  · 서버 가게 이름(크롤링) ↔ 앱 가게(Firestore 문서 ID)는 이름으로 맞춘다 (findStore).
//    안 맞는 가게는 Logcat 에 "앱 가게 목록에 없는 가게" 로 찍힌다.
//  · 키워드 (서버의 DINOv3 키워드 분류기): 찍은 케이크 키워드는 맨 위 줄에, 가게마다 대표 사진 키워드는 카드에
//    "#리본 #귀여운" 처럼 보여준다. 찍은 케이크와 겹치는 키워드는 파란 굵은 글씨, 나머지는 회색.
//    순서는 여전히 사진 유사도 순 (키워드는 순서에 안 들어감). 서버에서 키워드가 꺼져 있으면 예전 화면과 같다.

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Typeface
import android.media.ExifInterface
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.Base64
import android.util.Log
import android.util.LruCache
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.RecyclerView
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.concurrent.thread

// 서버가 보내준 가게 하나 (가게마다 제일 비슷한 사진 1장)
data class PhotoMatch(
    val storeId: String,        // s001 같은 서버(크롤링) 쪽 가게 번호
    val storeName: String,      // 서버(크롤링) 쪽 가게 이름
    val score: Double,          // 유사도 (1에 가까울수록 비슷)
    val imageId: String,        // 제일 비슷한 사진 번호
    val photoUrl: String,       // 그 사진 주소 (서버 주소까지 붙인 전체 주소)
    val similarCount: Int,      // 이 가게 사진 중 컷을 넘는 장수
    val keywords: List<String> = emptyList(),        // 그 사진(대표 사진)의 키워드
    val matchedKeywords: List<String> = emptyList()  // 그중 찍은 케이크 키워드와 겹치는 것
)

data class PhotoSearchResult(
    val found: Boolean,                 // 컷을 넘는 가게가 1곳 이상
    val minScore: Double,               // 서버가 쓴 컷
    val results: List<PhotoMatch>,      // 컷을 넘는 가게 (유사도 높은 순, 서버가 정렬해 줌)
    val belowCut: List<PhotoMatch>,     // 컷 바로 아래 가게 (found 가 false 일 때 '그나마 가까운 가게')
    val cakeFound: Boolean,             // false 면 SAM 3 가 케이크를 못 찾아서 사진 전체로 비교한 것
    val cropImage: Bitmap?,             // SAM 3 가 잘라낸 사진 (결과 맨 위에 보여줌)
    val queryKeywords: List<String> = emptyList(),   // 찍은 케이크에 붙은 키워드 (DINOv3)
    val keywordsOn: Boolean = false                  // 서버에서 키워드가 켜져 있는지
)

// 서버와 주고받는 부분. search(), health() 는 오래 걸리니 꼭 백그라운드 스레드에서 부른다.
object PhotoSearchApi {
    private const val TAG = "PhotoSearch"
    private const val PREFS = "photo_search"
    private const val KEY_SERVER = "server_url"
    private const val MAX_SIDE = 1600           // 올리기 전에 긴 변을 이 크기로 줄임 (원본 5~10MB → 0.5MB 안팎)
    const val DEFAULT_SERVER = ""               // 비워두면 처음 쓸 때 물어봄. 고정하려면 "http://100.x.x.x:8000"

    fun serverUrl(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_SERVER, null) ?: DEFAULT_SERVER

    fun saveServerUrl(context: Context, url: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SERVER, url)
            .apply()
    }

    // "192.168.0.10" → "http://192.168.0.10:8000" 처럼 빠진 부분 채우기
    fun normalize(input: String): String {
        var s = input.trim().trimEnd('/')
        if (s.isEmpty() || s == "http:" || s == "https:") return ""
        if (!s.startsWith("http://") && !s.startsWith("https://")) s = "http://$s"
        if (!s.substringAfter("://").contains(':')) s += ":8000"
        return s
    }

    // 서버 상태 확인 (주소 저장할 때)
    fun health(base: String): String {
        val conn = URL("$base/api/health").openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 5_000
            conn.readTimeout = 10_000
            val j = JSONObject(conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
            val kw = j.optString("keywords")
            return "가게 ${j.optInt("stores")}곳 · 사진 ${j.optInt("count")}장 · 컷 ${j.optDouble("min_score")}" +
                    (if (kw.isNotBlank()) " · 키워드 $kw" else "")
        } finally {
            conn.disconnect()
        }
    }

    // 사진 검색: 사진 줄이기 → multipart 로 올리기 (필드 이름 image) → JSON 받기
    fun search(context: Context, uri: Uri, k: Int = 10): PhotoSearchResult {
        val base = serverUrl(context)
        if (base.isBlank()) throw IOException("서버 주소가 없어요. 카메라 버튼을 길게 눌러 넣어주세요.")
        val jpeg = prepareJpeg(context, uri)

        val boundary = "----DalpinCake" + System.currentTimeMillis()
        val head = ("--$boundary\r\n" +
                "Content-Disposition: form-data; name=\"image\"; filename=\"photo.jpg\"\r\n" +
                "Content-Type: image/jpeg\r\n\r\n").toByteArray(Charsets.UTF_8)
        val tail = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)

        val conn = URL("$base/api/search?k=$k").openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.connectTimeout = 10_000
            conn.readTimeout = 60_000          // 서버를 막 켰을 때 첫 검색은 조금 오래 걸릴 수 있음
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            conn.setFixedLengthStreamingMode(head.size + jpeg.size + tail.size)
            conn.outputStream.use { out ->
                out.write(head)
                out.write(jpeg)
                out.write(tail)
            }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                val detail = try { JSONObject(body).optString("detail") } catch (e: Exception) { "" }
                throw IOException(detail.ifBlank { "서버 오류 ($code)" })
            }
            return parse(base, JSONObject(body))
        } finally {
            conn.disconnect()
        }
    }

    private fun parse(base: String, j: JSONObject): PhotoSearchResult {
        fun list(name: String): List<PhotoMatch> {
            val arr = j.optJSONArray(name) ?: return emptyList()
            return (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                PhotoMatch(
                    storeId = o.optString("store_id"),
                    storeName = o.optString("store_name"),
                    score = o.optDouble("score", 0.0),
                    imageId = o.optString("image_id"),
                    photoUrl = base + o.optString("photo_url") + "?size=400",
                    similarCount = o.optInt("similar_count", 1),
                    keywords = strings(o.optJSONArray("keywords")),
                    matchedKeywords = strings(o.optJSONArray("matched_keywords"))
                )
            }
        }
        val q = j.optJSONObject("query")
        // query.keywords = [{"keyword": "리본", "category": "장식", "score": 0.91}, ...] → ["리본", ...]
        val qk = q?.optJSONArray("keywords")
        val queryKeywords = if (qk == null) emptyList() else (0 until qk.length()).mapNotNull { i ->
            qk.optJSONObject(i)?.optString("keyword")?.takeIf { it.isNotBlank() }
        }
        return PhotoSearchResult(
            found = j.optBoolean("found", false),
            minScore = j.optDouble("min_score", 0.0),
            results = list("results"),
            belowCut = list("below_cut"),
            cakeFound = q?.optBoolean("cake_found", true) ?: true,
            cropImage = decodeDataUrl(q?.optString("crop_image") ?: ""),
            queryKeywords = queryKeywords,
            keywordsOn = j.optBoolean("keywords_on", false)
        )
    }

    // ["리본", "귀여운"] 같은 글자 배열 → List<String> (없으면 빈 목록)
    private fun strings(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
    }

    // "data:image/jpeg;base64,..." → Bitmap
    private fun decodeDataUrl(s: String): Bitmap? {
        if (s.isBlank()) return null
        return try {
            val bytes = Base64.decode(s.substringAfter(","), Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (e: Exception) {
            null
        }
    }

    // 앨범 사진 → 회전(EXIF) 반영 + 긴 변 1600 으로 줄인 JPEG
    private fun prepareJpeg(context: Context, uri: Uri): ByteArray {
        val cr = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("사진을 열 수 없어요")

        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val src = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: throw IOException("사진을 열 수 없어요")

        val m = Matrix()
        when (readOrientation(context, uri)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
        }
        val scale = minOf(1f, MAX_SIDE.toFloat() / maxOf(src.width, src.height))
        if (scale < 1f) m.postScale(scale, scale)
        val bmp = if (m.isIdentity) src else Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)

        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
        if (bmp !== src) bmp.recycle()
        src.recycle()
        Log.d(TAG, "올릴 사진 ${out.size() / 1024}KB (sample $sample)")
        return out.toByteArray()
    }

    private fun readOrientation(context: Context, uri: Uri): Int = try {
        context.contentResolver.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL
    } catch (e: Exception) {
        ExifInterface.ORIENTATION_NORMAL
    }

    // 서버(크롤링) 가게 이름 → 앱(Firestore) 가게.
    // 이름이 똑같으면 그 가게, 아니면 띄어쓰기·기호를 빼고 비교,
    // 그래도 없으면 '해피베어데이' ↔ '해피베어데이 롯데백화점 본점' 처럼 앞부분이 같은 것 (3글자 이상).
    // 못 찾은 이름은 Logcat 에 "앱 가게 목록에 없는 가게" 로 찍힘 → Firestore 이름을 맞추면 됨
    fun findStore(stores: List<CakeStore>, name: String): CakeStore? {
        stores.firstOrNull { it.name == name }?.let { return it }
        val n = key(name)
        if (n.isEmpty()) return null
        stores.firstOrNull { key(it.name) == n }?.let { return it }
        return stores
            .filter { val s = key(it.name); minOf(s.length, n.length) >= 3 && (s.startsWith(n) || n.startsWith(s)) }
            .maxByOrNull { key(it.name).length }
    }

    private fun key(s: String): String = s.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
}

// 결과 목록의 가게 사진을 서버에서 받아서 보여주는 아주 작은 이미지 로더.
// (나중에 Glide 를 넣으면 Glide.with(view).load(url).centerCrop().into(view) 한 줄로 바꿔도 됨)
object RemoteImage {
    private val cache = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    private val pool = Executors.newFixedThreadPool(3)
    private val main = Handler(Looper.getMainLooper())

    fun load(view: ImageView, url: String) {
        view.setTag(R.id.ivPhoto, url)
        val hit = cache.get(url)
        if (hit != null) {
            view.setImageBitmap(hit)
            return
        }
        view.setImageDrawable(null)
        pool.execute {
            val bmp: Bitmap? = try {
                val conn = URL(url).openConnection() as HttpURLConnection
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
            if (bmp != null) cache.put(url, bmp)
            main.post {
                // 스크롤하면서 칸이 다른 가게로 재활용됐으면 안 넣음
                if (bmp != null && view.getTag(R.id.ivPhoto) == url) view.setImageBitmap(bmp)
            }
        }
    }
}

// 키워드 글자 "#리본  #귀여운"
// hit 이 null 이면 전부 파란 굵은 글씨(찍은 케이크 키워드),
// 아니면 hit 에 든 것(찍은 케이크와 겹치는 키워드)만 파란 굵은 글씨, 나머지는 회색.
object KeywordText {
    private val ON = Color.parseColor("#2F6BFF")      // 글자 검색 카드의 태그 색과 같음
    private val OFF = Color.parseColor("#AAAAAA")
    private val LABEL = Color.parseColor("#888888")
    private const val JOIN = "⁠"                   // 키워드 글자 중간에서 줄이 안 바뀌게 (눈에 안 보이는 문자)

    fun build(keywords: List<String>, hit: Set<String>?): CharSequence {
        val sb = SpannableStringBuilder()
        for (k in keywords) {
            if (sb.isNotEmpty()) sb.append("  ")
            val start = sb.length
            sb.append("#").append(k.toList().joinToString(JOIN, prefix = JOIN))
            val on = hit == null || hit.contains(k)
            sb.setSpan(ForegroundColorSpan(if (on) ON else OFF), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (on) sb.setSpan(StyleSpan(Typeface.BOLD), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return sb
    }

    // 회색 안내 글자 (키워드 앞의 '이 케이크 키워드' 같은 것)
    fun gray(text: String): SpannableStringBuilder {
        val sb = SpannableStringBuilder(text)
        sb.setSpan(ForegroundColorSpan(LABEL), 0, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return sb
    }
}

// 사진 검색 결과 목록: 맨 위 한 줄은 '잘라낸 사진 + 안내 + 찍은 케이크 키워드', 그 아래는 가게 카드
// (가게 카드는 글자 검색 결과와 같은 item_search_result 모양을 그대로 씀. 태그 줄에 대표 사진 키워드)
class PhotoSearchAdapter(
    private val onStoreClick: (PhotoMatch, CakeStore?) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    class Header(
        val crop: Bitmap?,
        val title: String,
        val sub: String,
        val keywords: List<String> = emptyList(),   // 찍은 케이크 키워드
        val keywordsOn: Boolean = false             // 서버 키워드가 꺼져 있으면 키워드 줄을 아예 안 보여줌
    )
    class Row(val match: PhotoMatch, val store: CakeStore?, val dim: Boolean)

    private var header: Header? = null
    private var rows: List<Row> = emptyList()

    fun submit(newHeader: Header, newRows: List<Row>) {
        header = newHeader
        rows = newRows
        notifyDataSetChanged()
    }

    fun clear() {
        header = null
        rows = emptyList()
        notifyDataSetChanged()
    }

    class HeaderHolder(
        root: View,
        val image: ImageView,
        val title: TextView,
        val sub: TextView,
        val keywords: TextView
    ) : RecyclerView.ViewHolder(root)

    class RowHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvName: TextView = view.findViewById(R.id.tvResultName)
        val tvDescription: TextView = view.findViewById(R.id.tvResultDescription)
        val tvTags: TextView = view.findViewById(R.id.tvResultTags)
        val tvAddress: TextView = view.findViewById(R.id.tvResultAddress)
        val ivPhoto: ImageView = view.findViewById(R.id.ivPhoto)
    }

    override fun getItemViewType(position: Int): Int = if (position == 0) TYPE_HEADER else TYPE_ROW

    override fun getItemCount(): Int = if (header == null) 0 else 1 + rows.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        if (viewType == TYPE_ROW) {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_search_result, parent, false)
            return RowHolder(view)
        }
        // 맨 위 안내 줄은 코드로 만듦 (레이아웃 파일을 따로 안 늘리려고)
        val ctx = parent.context
        val dp = ctx.resources.displayMetrics.density
        fun px(v: Int) = (v * dp).toInt()
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(16), px(16), px(16), px(4))
            layoutParams = RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val image = ImageView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(px(88), px(88)).apply { marginEnd = px(12) }
            scaleType = ImageView.ScaleType.FIT_CENTER
            setBackgroundResource(R.drawable.bg_store_photo)
        }
        val texts = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val title = TextView(ctx).apply {
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#111111"))
        }
        val sub = TextView(ctx).apply {
            textSize = 13f
            setTextColor(Color.parseColor("#888888"))
            setPadding(0, px(4), 0, 0)
        }
        val keywords = TextView(ctx).apply {
            textSize = 14f
            setTextColor(Color.parseColor("#2F6BFF"))
            setPadding(0, px(6), 0, 0)
            setLineSpacing(px(2).toFloat(), 1f)
        }
        texts.addView(title)
        texts.addView(sub)
        texts.addView(keywords)
        root.addView(image)
        root.addView(texts)
        return HeaderHolder(root, image, title, sub, keywords)
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        if (holder is HeaderHolder) {
            val h = header ?: return
            holder.image.setImageBitmap(h.crop)
            holder.image.visibility = if (h.crop == null) View.GONE else View.VISIBLE
            holder.title.text = h.title
            holder.sub.text = h.sub
            when {
                !h.keywordsOn -> holder.keywords.visibility = View.GONE
                h.keywords.isEmpty() -> {
                    holder.keywords.visibility = View.VISIBLE
                    holder.keywords.text = KeywordText.gray("이 케이크 키워드 · 붙일 만한 키워드가 없어요")
                }
                else -> {
                    holder.keywords.visibility = View.VISIBLE
                    holder.keywords.text = KeywordText.gray("이 케이크 키워드\n")
                        .append(KeywordText.build(h.keywords, null))
                }
            }
            return
        }
        val r = holder as RowHolder
        val row = rows[position - 1]
        val m = row.match
        val s = row.store

        r.tvName.text = s?.name ?: m.storeName
        val desc = s?.description ?: ""
        r.tvDescription.text = desc
        r.tvDescription.visibility = if (desc.isBlank()) View.GONE else View.VISIBLE
        r.tvTags.visibility = View.VISIBLE
        val info = String.format(Locale.US, "사진 유사도 %.2f", m.score) +
                (if (m.similarCount > 1) " · 비슷한 사진 ${m.similarCount}장" else "") +
                (if (m.matchedKeywords.isNotEmpty()) " · 겹치는 키워드 ${m.matchedKeywords.size}개" else "")
        // 둘째 줄: 대표 사진 키워드 (찍은 케이크와 겹치는 것은 파란 굵은 글씨)
        r.tvTags.text = if (m.keywords.isEmpty()) info
        else SpannableStringBuilder(info).append("\n").append(KeywordText.build(m.keywords, m.matchedKeywords.toSet()))
        r.tvAddress.text = s?.address ?: "앱 가게 목록에 없는 가게 (${m.storeId})"
        r.ivPhoto.visibility = View.VISIBLE
        RemoteImage.load(r.ivPhoto, m.photoUrl)
        r.itemView.alpha = if (row.dim) 0.55f else 1f
        r.itemView.setOnClickListener { onStoreClick(m, s) }
    }

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_ROW = 1
    }
}

// SearchActivity 에 붙이는 부분: 화면 전환·로딩 문구·결과 그리기·서버 주소 입력
class PhotoSearchController(
    private val activity: AppCompatActivity,
    private val recyclerView: RecyclerView,         // 검색 결과 목록 (글자 검색과 같이 씀, 어댑터만 바꿈)
    private val messageView: TextView,              // '검색 결과가 없어요' 자리 (로딩·오류 문구에 잠깐 씀)
    private val onShow: () -> Unit,                 // 사진 결과 화면으로 전환
    private val onStoreSelected: (CakeStore) -> Unit
) {
    private val originalMessage: CharSequence = messageView.text
    private var generation = 0                      // 다른 화면으로 가면 늦게 온 결과는 버리려고
    private var last: PhotoSearchResult? = null

    val adapter = PhotoSearchAdapter { match, store ->
        if (store != null) {
            onStoreSelected(store)
        } else {
            Toast.makeText(
                activity, "'${match.storeName}' 은(는) 앱 가게 목록에 없어서 지도에서 열 수 없어요", Toast.LENGTH_SHORT
            ).show()
        }
    }

    // 카메라 버튼: 서버 주소가 없으면 먼저 물어보고, 있으면 바로 앨범 열기
    fun onCameraClick(openPicker: () -> Unit) {
        if (PhotoSearchApi.serverUrl(activity).isBlank()) {
            showServerDialog(after = openPicker)
        } else {
            openPicker()
        }
    }

    fun search(uri: Uri) {
        val gen = ++generation
        last = null
        hideKeyboard()
        onShow()
        if (recyclerView.adapter !== adapter) recyclerView.adapter = adapter
        adapter.clear()
        showMessage("케이크 사진으로 찾는 중…")
        thread {
            val result = try {
                Result.success(PhotoSearchApi.search(activity, uri))
            } catch (e: Exception) {
                Result.failure(e)
            }
            activity.runOnUiThread {
                if (gen != generation || activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                result.onSuccess { show(it) }.onFailure { showError(it) }
            }
        }
    }

    // 사진 결과 말고 다른 화면(최근 검색어, 자동완성, 글자 검색 결과)으로 갈 때
    fun cancel() {
        generation++
        messageView.text = originalMessage
    }

    // 가게 목록(Firestore)이 결과보다 늦게 도착했으면 가게 이름만 다시 맞춤
    fun refresh() {
        last?.let { show(it) }
    }

    private fun show(res: PhotoSearchResult) {
        last = res
        val stores = StoreRepository.stores
        val list = if (res.found) res.results else res.belowCut
        val seen = HashSet<String>()
        val rows = ArrayList<PhotoSearchAdapter.Row>()
        for (m in list) {
            val store = PhotoSearchApi.findStore(stores, m.storeName)
            if (store == null && stores.isNotEmpty()) {
                Log.w("PhotoSearch", "앱 가게 목록에 없는 가게: ${m.storeName} (${m.storeId})")
            }
            if (!seen.add(store?.name ?: "#${m.storeId}")) continue   // 같은 앱 가게로 두 번 매칭되면 점수 높은 것만
            rows.add(PhotoSearchAdapter.Row(m, store, dim = !res.found))
        }

        val cut = String.format(Locale.US, "%.2f", res.minScore)
        val title: String
        val sub: String
        when {
            res.found -> {
                title = "비슷한 케이크가 있는 가게 ${rows.size}곳"
                sub = if (res.cakeFound) "잘라낸 케이크로 찾았어요 · 유사도 $cut 이상"
                else "케이크를 못 찾아서 사진 전체로 찾았어요 · 유사도 $cut 이상"
            }
            rows.isNotEmpty() -> {
                title = "비슷한 케이크를 못 찾았어요"
                sub = "유사도 $cut 넘는 가게가 없어서, 그나마 가까운 가게예요"
            }
            else -> {
                title = "비슷한 케이크를 못 찾았어요"
                sub = if (res.cakeFound) "케이크가 잘 보이게 다시 찍어보세요"
                else "사진에서 케이크를 못 찾았어요. 케이크가 잘 보이게 다시 찍어보세요"
            }
        }
        adapter.submit(
            PhotoSearchAdapter.Header(res.cropImage, title, sub, res.queryKeywords, res.keywordsOn), rows
        )
        messageView.visibility = View.GONE
        recyclerView.scrollToPosition(0)
    }

    private fun showError(e: Throwable) {
        Log.w("PhotoSearch", "사진 검색 실패", e)
        // 연결 자체가 안 되는 경우 (서버 꺼짐, 주소 틀림, 와이파이·Tailscale 꺼짐)
        val cantConnect = e is ConnectException || e is UnknownHostException || e is NoRouteToHostException ||
                (e is SocketTimeoutException && (e.message ?: "").contains("connect", ignoreCase = true))
        val msg = when {
            cantConnect ->
                "검색 서버에 연결이 안 돼요.\nPC에서 검색 서버가 켜져 있는지, 서버 주소가 맞는지 확인해주세요.\n(카메라 버튼을 길게 누르면 주소를 바꿀 수 있어요)"
            e is SocketTimeoutException -> "서버 응답이 너무 늦어요. 잠시 후 다시 해보세요."
            else -> "사진 검색에 실패했어요.\n${e.message ?: e.javaClass.simpleName}"
        }
        adapter.clear()
        showMessage(msg)
    }

    private fun showMessage(text: String) {
        messageView.text = text
        messageView.visibility = View.VISIBLE
    }

    private fun hideKeyboard() {
        val focused = activity.currentFocus ?: return
        val imm = activity.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(focused.windowToken, 0)
        focused.clearFocus()
    }

    // 서버 주소 입력 (카메라 버튼 길게 누르기, 또는 처음 쓸 때)
    fun showServerDialog(after: (() -> Unit)? = null) {
        val input = EditText(activity).apply {
            setText(PhotoSearchApi.serverUrl(activity).ifBlank { "http://" })
            hint = "http://192.168.0.10:8000"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setSingleLine()
            setSelection(text.length)
        }
        val pad = (20 * activity.resources.displayMetrics.density).toInt()
        val box = FrameLayout(activity).apply {
            setPadding(pad, pad / 2, pad, 0)
            addView(input)
        }
        AlertDialog.Builder(activity)
            .setTitle("사진 검색 서버 주소")
            .setMessage("PC 검색 서버 창에 뜨는 '폰에서 열기' 주소를 넣어주세요.\n학교에선 Tailscale 주소(100.x.x.x), 에뮬레이터는 10.0.2.2")
            .setView(box)
            .setPositiveButton("저장") { _, _ ->
                val url = PhotoSearchApi.normalize(input.text.toString())
                if (url.isBlank()) return@setPositiveButton
                PhotoSearchApi.saveServerUrl(activity, url)
                checkServer(url)
                after?.invoke()
            }
            .setNegativeButton("취소", null)
            .show()
    }

    private fun checkServer(url: String) {
        thread {
            val msg = try {
                "서버 연결됨 · " + PhotoSearchApi.health(url)
            } catch (e: Exception) {
                "서버에 연결이 안 돼요 ($url)"
            }
            activity.runOnUiThread {
                if (!activity.isFinishing) Toast.makeText(activity, msg, Toast.LENGTH_LONG).show()
            }
        }
    }
}
