package com.example.hanmamtest

import android.location.Location

// 리스트 뷰 전체 화면 좌표를 받아오는 코드입니다.
object LocationUtils {

    fun calculateDistance(

        myLat: Double,

        myLng: Double,

        store: CakeStore

    ): Float {

        val result = FloatArray(1)

        Location.distanceBetween(

            myLat,

            myLng,

            store.latitude,

            store.longitude,

            result

        )

        return result[0]

    }

}