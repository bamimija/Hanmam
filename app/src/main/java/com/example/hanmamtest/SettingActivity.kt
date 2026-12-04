package com.example.hanmamtest

import android.content.Context
import android.os.Bundle
import android.widget.Switch
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog

class SettingActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_setting)

        // 다크모드 스위치
        val switchDark = findViewById<Switch>(R.id.switchDark)

        val prefs = getSharedPreferences(
            "setting",
            Context.MODE_PRIVATE
        )

        // 저장된 상태 불러오기
        switchDark.isChecked =
            prefs.getBoolean("darkMode", false)

        // 스위치 변경 시
        switchDark.setOnCheckedChangeListener { _, isChecked ->

            prefs.edit()
                .putBoolean("darkMode", isChecked)
                .apply()

            if (isChecked) {
                AppCompatDelegate.setDefaultNightMode(
                    AppCompatDelegate.MODE_NIGHT_YES
                )
            } else {
                AppCompatDelegate.setDefaultNightMode(
                    AppCompatDelegate.MODE_NIGHT_NO
                )
            }
        }
        findViewById<LinearLayout>(R.id.menuLocation).setOnClickListener {

            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS
            )

            intent.data = Uri.fromParts(
                "package",
                packageName,
                null
            )

            startActivity(intent)
        }

        findViewById<LinearLayout>(R.id.menuInfo).setOnClickListener {

            AlertDialog.Builder(this)
                .setTitle("앱 정보")
                .setMessage(
                    """
            달핀
            
            버전 : 1.0
            
            케이크 가게 검색 및 추천 앱
            
            개발자 : 한마음
            """.trimIndent()
                )
                .setPositiveButton("확인", null)
                .show()
        }

    }
}