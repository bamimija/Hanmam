package com.example.hanmamtest

// 케이크 가게 정보
// anniversary, character, concept, decoration, object, season, shape, style, target, taste 는
// 파이어스토어에 anniversary1, anniversary2... 처럼 번호가 붙은 개별 필드로 저장되어 있어서
// 불러올 때 null이 아닌 것만 모아 List<String>으로 합쳐서 담는다.
data class CakeStore(
    val name: String = "",               // 문서 ID (가게 이름)
    val address: String = "",
    val description: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val instagramUrl: String = "",
    val anniversaries: List<String> = emptyList(),   // 기념일 (군대, 효도, 1주년...)
    val cakeTypes: List<String> = emptyList(),        // 케이크 종류 (레터링, 디자인)
    val characters: List<String> = emptyList(),       // 캐릭터 (루피, 산리오...)
    val concepts: List<String> = emptyList(),         // 컨셉 (캐릭터, 그림, 애니...)
    val decorations: List<String> = emptyList(),      // 데코 (술, 학사모, 티아라...)
    val objects: List<String> = emptyList(),          // 오브젝트 (동물, 곰돌이, 토끼...)
    val particulars: String = "",                     // 특이사항 (당일 예약 가능 등)
    val seasons: List<String> = emptyList(),          // 시즌
    val shapes: List<String> = emptyList(),           // 모양 (도시락, 2단, 컵...)
    val styles: List<String> = emptyList(),           // 스타일 (귀여운, 감성, 화려한...)
    val targets: List<String> = emptyList(),          // 타겟
    val tastes: List<String> = emptyList()            // 맛
) {
    // 검색 페이지에서 쓰는 함수.
    // 가게 이름, 주소뿐 아니라 캐릭터/컨셉/데코/모양/스타일/맛 등 모든 태그를 통틀어
    // 검색어(keyword)가 포함되어 있으면 true를 반환한다. 대소문자는 구분하지 않는다.
    fun matchesKeyword(keyword: String): Boolean {
        if (keyword.isBlank()) return true

        val q = keyword.trim()

        val simpleFields = listOf(name, address, description, particulars)
        if (simpleFields.any { it.contains(q, ignoreCase = true) }) return true

        val tagFields = listOf(
            anniversaries, cakeTypes, characters, concepts,
            decorations, objects, seasons, shapes, styles, targets, tastes
        )
        return tagFields.any { tags -> tags.any { it.contains(q, ignoreCase = true) } }
    }
}