package com.example.hanmamtest

import android.content.ActivityNotFoundException
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.AttributeSet
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.FirebaseFirestore
import java.io.ByteArrayOutputStream
import kotlin.concurrent.thread

// 마이페이지 > 문의하기
// 문의 유형 · 제목 · 내용 · 첨부 사진(최대 3장)을 받아서 파이어스토어 "inquiries" 컬렉션에 한 건씩 저장한다.
// 로그인이 아직 없어서, 누가 보냈는지는 리뷰처럼 이 폰의 고유 ID(UserIdentity)로 남긴다.
// 사진은 Firebase Storage 를 쓰지 않고, 긴 변 800px 로 줄인 JPEG 를 문서 안에 같이 넣는다.
// (파이어스토어 문서 하나는 최대 1MB 인데, 줄인 사진 3장이면 보통 300KB 안쪽)
class InquiryActivity : AppCompatActivity() {

    companion object {
        private const val MAX_PHOTOS = 3
        private const val MAX_CONTENT = 1000          // 내용 최대 글자 수 (activity_inquiry.xml 의 maxLength 와 같게)
        private const val PHOTO_MAX_SIDE = 800        // 올릴 사진의 긴 변 (px)
        private const val PHOTO_QUALITY = 70          // 올릴 사진 JPEG 화질
        private const val MAX_PHOTO_BYTES = 900_000   // 사진 합계가 이보다 크면 안 보낸다 (문서 1MB 제한)

        private const val KEY_TYPE = "inquiryType"
        private const val KEY_PHOTOS = "inquiryPhotos"
    }

    // 문의 유형 (화면 왼쪽부터). 고른 글자가 파이어스토어 "type" 에 그대로 저장된다.
    // 앱에 결제 기능이 없어서 피그마의 '결제 문의' 자리는 '가게 정보'(정보가 틀렸거나 바뀐 가게 제보)로 바꿨다.
    private val typeNames = listOf("일반 문의", "가게 정보", "앱 오류", "기타")
    private lateinit var typeViews: List<View>
    private var selectedType = -1

    // 첨부 사진: 고른 순서대로 왼쪽 칸부터 채운다
    private class Photo(val uri: Uri, val preview: Bitmap, val jpeg: ByteArray)

    private val photos = mutableListOf<Photo>()
    private var loadingPhotos = 0        // 아직 줄이는 중인 사진 수
    private var pickingPhoto = false     // 앨범이 열려 있는 동안 또 열리지 않게
    private lateinit var photoSlots: List<View>
    private lateinit var photoImages: List<ImageView>
    private lateinit var photoRemoveButtons: List<ImageView>

    private lateinit var editTitle: EditText
    private lateinit var editContent: EditText
    private lateinit var txtCount: TextView
    private lateinit var btnSend: TextView
    private var sending = false

    // 앨범에서 사진 한 장 고르기 (검색 화면의 사진 선택과 같은 방식). 그냥 닫으면 uri 가 null 로 온다.
    private val pickPhoto =
        registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            pickingPhoto = false
            if (uri != null) addPhotos(listOf(uri))
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_inquiry)

        // 상태바 / 내비게이션바 / 키보드에 가리지 않게 위아래 여백을 맞춘다.
        // (키보드가 올라오면 그만큼 아래 여백이 생겨서, 입력 중인 칸이 키보드 위로 스크롤된다)
        val root = findViewById<View>(R.id.layoutInquiryRoot)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(0, bars.top, 0, maxOf(bars.bottom, ime.bottom))
            insets
        }

        findViewById<ImageView>(R.id.btnBackInquiry).setOnClickListener { finish() }

        // 문의 유형: 하나만 고를 수 있다
        typeViews = listOf<View>(
            findViewById(R.id.typeGeneral),
            findViewById(R.id.typeStore),
            findViewById(R.id.typeError),
            findViewById(R.id.typeEtc)
        )
        typeViews.forEachIndexed { index, view ->
            view.setOnClickListener { selectType(index) }
        }

        // 제목 · 내용 (내용 아래에 글자 수 표시)
        editTitle = findViewById(R.id.editInquiryTitle)
        editContent = findViewById(R.id.editInquiryContent)
        txtCount = findViewById(R.id.txtInquiryCount)
        editContent.doAfterTextChanged { updateCount() }

        // 첨부 사진 칸 3개
        photoSlots = listOf<View>(
            findViewById(R.id.slotPhoto1),
            findViewById(R.id.slotPhoto2),
            findViewById(R.id.slotPhoto3)
        )
        photoImages = listOf<ImageView>(
            findViewById(R.id.imgPhoto1),
            findViewById(R.id.imgPhoto2),
            findViewById(R.id.imgPhoto3)
        )
        photoRemoveButtons = listOf<ImageView>(
            findViewById(R.id.btnRemovePhoto1),
            findViewById(R.id.btnRemovePhoto2),
            findViewById(R.id.btnRemovePhoto3)
        )
        photoSlots.forEachIndexed { index, slot ->
            // 사진도 칸처럼 모서리를 둥글게 자른다 (XML 의 clipToOutline 은 안드로이드 12 이상에서만 돼서 코드로)
            slot.clipToOutline = true
            slot.setOnClickListener { onPhotoSlotClick(index) }
        }
        photoRemoveButtons.forEachIndexed { index, button ->
            button.setOnClickListener { removePhoto(index) }
        }

        btnSend = findViewById(R.id.btnSendInquiry)
        btnSend.setOnClickListener { send() }

        // 화면이 다시 만들어지면(화면 회전 등) 고른 유형·사진을 되살린다. 제목·내용은 안드로이드가 알아서 되살린다.
        if (savedInstanceState != null) {
            selectType(savedInstanceState.getInt(KEY_TYPE, -1))
            val savedPhotos = savedInstanceState.getStringArrayList(KEY_PHOTOS).orEmpty()
            addPhotos(savedPhotos.map { Uri.parse(it) })
        }

        renderPhotos()
        updateCount()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_TYPE, selectedType)
        outState.putStringArrayList(KEY_PHOTOS, ArrayList(photos.map { it.uri.toString() }))
    }

    // ── 문의 유형 ──────────────────────────────────────────────

    // 고른 칸만 분홍 테두리 + 분홍 글자 (bg_inquiry_type.xml, color/inquiry_type_text.xml 의 selected 상태)
    private fun selectType(index: Int) {
        selectedType = index
        typeViews.forEachIndexed { i, view -> view.isSelected = (i == index) }
    }

    // ── 첨부 사진 ──────────────────────────────────────────────

    // 빈 칸을 누르면 앨범을 연다. 사진이 있는 칸은 오른쪽 위 X 로 지운다.
    private fun onPhotoSlotClick(index: Int) {
        if (index < photos.size) return
        if (pickingPhoto || photos.size + loadingPhotos >= MAX_PHOTOS) return
        pickingPhoto = true
        try {
            pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        } catch (e: ActivityNotFoundException) {
            pickingPhoto = false
            toast("앨범을 열 수 없어요")
        }
    }

    // 고른 사진을 회전(EXIF) 맞추고 긴 변 800px 로 줄여서(PhotoSearch.kt 의 PhotoSearchApi.thumbnail)
    // 칸에 보여줄 미리보기 + 올릴 JPEG 로 만든다. 시간이 조금 걸려서 따로 돌리고, 끝나면 칸에 보여준다.
    private fun addPhotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        loadingPhotos += uris.size
        thread {
            val loaded = uris.mapNotNull { uri ->
                try {
                    val bitmap = PhotoSearchApi.thumbnail(this@InquiryActivity, uri, PHOTO_MAX_SIDE)
                    val out = ByteArrayOutputStream()
                    bitmap.compress(Bitmap.CompressFormat.JPEG, PHOTO_QUALITY, out)
                    Photo(uri, bitmap, out.toByteArray())
                } catch (e: Exception) {
                    null
                }
            }
            runOnUiThread {
                loadingPhotos -= uris.size
                if (isFinishing || isDestroyed) return@runOnUiThread
                loaded.forEach { if (photos.size < MAX_PHOTOS) photos.add(it) }
                if (loaded.size < uris.size) toast("사진을 불러오지 못했어요")
                renderPhotos()
            }
        }
    }

    private fun removePhoto(index: Int) {
        if (index >= photos.size) return
        photos.removeAt(index)
        renderPhotos()
    }

    // 사진이 있는 칸은 사진 + X, 빈 칸은 '사진 추가' 아이콘
    private fun renderPhotos() {
        for (i in 0 until MAX_PHOTOS) {
            val photo = photos.getOrNull(i)
            val image = photoImages[i]
            if (photo != null) {
                image.scaleType = ImageView.ScaleType.CENTER_CROP
                image.setImageBitmap(photo.preview)
                photoRemoveButtons[i].visibility = View.VISIBLE
            } else {
                image.scaleType = ImageView.ScaleType.CENTER
                image.setImageResource(R.drawable.ic_add_photo)
                photoRemoveButtons[i].visibility = View.GONE
            }
        }
    }

    // ── 보내기 ────────────────────────────────────────────────

    private fun updateCount() {
        txtCount.text = "${editContent.length()} / $MAX_CONTENT"
    }

    private fun send() {
        if (sending) return

        val title = editTitle.text.toString().trim()
        val content = editContent.text.toString().trim()

        if (selectedType < 0) {
            toast("문의 유형을 골라주세요")
            return
        }
        if (title.isEmpty()) {
            toast("제목을 입력해주세요")
            editTitle.requestFocus()
            return
        }
        if (content.isEmpty()) {
            toast("문의 내용을 입력해주세요")
            editContent.requestFocus()
            return
        }
        if (loadingPhotos > 0) {
            toast("사진을 불러오는 중이에요. 잠시 후 다시 눌러주세요")
            return
        }
        if (photos.sumOf { it.jpeg.size } > MAX_PHOTO_BYTES) {
            toast("사진 용량이 너무 커요. 사진을 한 장 빼고 보내주세요")
            return
        }

        setSending(true)

        val data = hashMapOf(
            "type" to typeNames[selectedType],
            "title" to title,
            "content" to content,
            "photos" to photos.map { Blob.fromBytes(it.jpeg) },   // 줄인 JPEG (사진이 없으면 빈 목록)
            "authorId" to UserIdentity.getId(this),               // 보낸 폰의 고유 ID (로그인 대신)
            "createdAt" to System.currentTimeMillis(),
            "appVersion" to appVersionName(),
            "device" to "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})"
        )

        FirebaseFirestore.getInstance()
            .collection("inquiries")
            .add(data)
            .addOnSuccessListener {
                toast("문의가 접수되었어요")
                finish()
            }
            .addOnFailureListener { e ->
                setSending(false)
                Toast.makeText(this, "문의 보내기 실패: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    // 보내는 동안은 버튼을 막아서 두 번 보내지지 않게 한다
    private fun setSending(on: Boolean) {
        sending = on
        btnSend.isEnabled = !on
        btnSend.alpha = if (on) 0.6f else 1f
        btnSend.text = if (on) "보내는 중..." else "문의 보내기"
    }

    private fun appVersionName(): String =
        try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: ""
        } catch (e: Exception) {
            ""
        }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}

// 가로 길이만큼 세로도 똑같이 그려지는 정사각형 칸 (문의하기 첨부 사진 칸, activity_inquiry.xml)
class SquareFrameLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, widthMeasureSpec)
    }
}
