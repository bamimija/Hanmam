package com.example.hanmamtest

// 임시로 마커에 이름, 주소, 좌표등의 정보를 입혀둔 코드입니다. 파이어베이스 사용 이후 고칠 예정입니다.
data class CakeStore(
    val name: String,
    val address: String,
    val description: String,
    val latitude: Double,
    val longitude: Double,
    val instagramUrl: String
)