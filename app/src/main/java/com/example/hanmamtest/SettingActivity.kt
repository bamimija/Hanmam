package com.example.hanmamtest

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.format.Formatter
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.materialswitch.MaterialSwitch
import com.naver.maps.map.NaverMapSdk
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

// 마이페이지 > 설정
// 로그인이 아직 없어서 계정 항목(내 정보 관리, 비밀번호 변경)은 빼고 아래만 둔다.
//  · 알림   : 알림 설정(폰의 이 앱 알림 설정 화면) · 마케팅 정보 수신(앱 안에서 바로 켜고 끄는 스위치)
//  · 앱 설정 : 위치 설정(폰의 앱 설정 화면) · 캐시 삭제 · 앱 정보
// 알림·위치는 앱이 마음대로 바꿀 수 없는 폰 권한이라 폰 설정 화면으로 보내고,
// 폰 설정이 없는 마케팅 수신 동의만 앱 안 스위치로 둔다 (상태는 SharedPreferences "setting" 에 저장).
// 다크모드는 구현이 어려워서 뺐다 (앱은 항상 밝은 화면, MainActivity 참고).
class SettingActivity : AppCompatActivity() {

    companion object {
        private const val PREFS = "setting"
        private const val KEY_MARKETING = "marketing"   // 마케팅 정보 수신 (처음엔 꺼짐, 켜야 동의)
    }

    private lateinit var txtCacheSize: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_setting)

        // 상태바 / 내비게이션바에 가리지 않게 위아래 여백을 맞춘다.
        val root = findViewById<View>(R.id.layoutSettingRoot)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }

        findViewById<ImageView>(R.id.btnBackSetting).setOnClickListener { finish() }

        val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        // 알림 설정: 알림 권한은 앱이 마음대로 못 바꾸니까 위치처럼 폰의 이 앱 알림 설정 화면을 연다
        findViewById<View>(R.id.menuNotification).setOnClickListener { openNotificationSettings() }

        // 마케팅 정보 수신: 폰 설정이 따로 없어서 앱 안에서 바로 켜고 끈다.
        // 바꿀 때마다 오늘 날짜와 함께 동의/철회 결과를 알려준다.
        val switchMarketing = findViewById<MaterialSwitch>(R.id.switchMarketing)
        switchMarketing.isChecked = prefs.getBoolean(KEY_MARKETING, false)
        switchMarketing.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean(KEY_MARKETING, isChecked).apply()

            val today = SimpleDateFormat("yyyy.MM.dd", Locale.KOREA).format(Date())
            val message = if (isChecked) {
                "$today 마케팅 정보 수신에 동의했어요"
            } else {
                "$today 마케팅 정보 수신 동의를 철회했어요"
            }
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        }

        // 스위치가 아니라 줄 아무 곳이나 눌러도 켜지고 꺼지게
        findViewById<View>(R.id.menuMarketing).setOnClickListener { switchMarketing.toggle() }

        // 위치 설정: 위치 권한은 폰 설정에서 바꾸므로 이 앱의 설정 화면을 연다 (원래 동작 그대로)
        findViewById<View>(R.id.menuLocation).setOnClickListener { openAppDetailsSettings() }

        // 캐시 삭제: 오른쪽에 지금 캐시 크기를 보여주고, 누르면 한 번 물어본 뒤 지운다
        txtCacheSize = findViewById(R.id.txtCacheSize)
        findViewById<View>(R.id.menuCache).setOnClickListener { confirmClearCache() }
        updateCacheSize()

        // 앱 정보: 오른쪽에 버전, 누르면 원래 있던 앱 정보 창
        val version = appVersionName()
        findViewById<TextView>(R.id.txtAppVersion).text = "v$version"
        findViewById<View>(R.id.menuInfo).setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("앱 정보")
                .setMessage(
                    """
                    달핀

                    버전 : $version

                    케이크 가게 검색 및 추천 앱

                    개발자 : 한마음
                    """.trimIndent()
                )
                .setPositiveButton("확인", null)
                .show()
        }
    }

    // ── 폰 설정 화면 열기 ─────────────────────────────────────────

    // 폰의 '이 앱 알림' 설정 화면 (안드로이드 8 이상). 그보다 낮거나 이 화면이 없는 폰은 앱 정보 화면으로.
    private fun openNotificationSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            try {
                startActivity(intent)
                return
            } catch (e: ActivityNotFoundException) {
                // 아래 앱 정보 화면으로
            }
        }
        openAppDetailsSettings()
    }

    // 폰의 '앱 정보' 화면 (권한 · 알림 · 저장공간 등)
    private fun openAppDetailsSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        intent.data = Uri.fromParts("package", packageName, null)
        startActivity(intent)
    }

    // ── 캐시 삭제 ──────────────────────────────────────────────

    // 캐시 폴더(폰 안 + 외부 저장소의 이 앱 캐시) 크기를 세서 오른쪽에 보여준다
    private fun updateCacheSize() {
        thread {
            val bytes = cacheDirs().sumOf { folderSize(it) }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                txtCacheSize.text = Formatter.formatShortFileSize(this, bytes)
            }
        }
    }

    private fun confirmClearCache() {
        AlertDialog.Builder(this)
            .setTitle("캐시 삭제")
            .setMessage("사진 검색에 쓴 사진, 지도 데이터처럼 잠깐 저장해 둔 파일을 지울까요?\n북마크와 리뷰는 지워지지 않아요.")
            .setPositiveButton("삭제") { _, _ -> clearCache() }
            .setNegativeButton("취소", null)
            .show()
    }

    // 캐시 폴더 안의 파일을 모두 지우고, 네이버 지도 캐시도 비운다.
    // (지도 캐시는 앱을 켤 때마다 MainMap.applyCustomStyle 에서도 비우고 있어서, 같은 함수를 한 번 더 부르는 것)
    private fun clearCache() {
        thread {
            cacheDirs().forEach { dir ->
                dir.listFiles()?.forEach { it.deleteRecursively() }
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                NaverMapSdk.getInstance(applicationContext).flushCache {
                    runOnUiThread {
                        if (!isFinishing && !isDestroyed) updateCacheSize()
                    }
                }
                updateCacheSize()
                Toast.makeText(this, "캐시를 삭제했어요", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun cacheDirs(): List<File> = listOfNotNull(cacheDir, externalCacheDir)

    private fun folderSize(dir: File): Long =
        dir.walkBottomUp().filter { it.isFile }.sumOf { it.length() }

    private fun appVersionName(): String =
        try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "1.0"
        } catch (e: Exception) {
            "1.0"
        }
}
