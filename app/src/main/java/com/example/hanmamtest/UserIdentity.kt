package com.example.hanmamtest

import android.content.Context
import java.util.UUID

// 로그인이 없어서 "내가 쓴 리뷰"를 구분할 수단으로 쓰는, 이 폰의 고유 ID.
// 처음 한 번만 만들어서 폰에 저장해두고 계속 같은 값을 쓴다.
// (나중에 로그인 기능을 붙이면 이 자리를 로그인한 사용자 ID로 바꾸면 된다)
object UserIdentity {

    fun getId(context: Context): String {
        val prefs = context.getSharedPreferences("user", Context.MODE_PRIVATE)

        val saved = prefs.getString("deviceId", null)
        if (saved != null) return saved

        val newId = UUID.randomUUID().toString()
        prefs.edit().putString("deviceId", newId).apply()
        return newId
    }
}