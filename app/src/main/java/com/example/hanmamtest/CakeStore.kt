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
    val imageUrl: String = "",                        // 가게 사진 주소 (없으면 임시 이미지 표시)
    val photoUrls: List<String> = emptyList(),        // 상세페이지 작은 사진 주소들 (Firestore photoUrls)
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
    companion object {
        // 특이사항 중에서 키워드로 보여줄 것들. 나중에 "주차 가능" 같은 걸 넣고 싶으면 여기에 추가한다.
        val PARTICULAR_KEYWORDS = listOf("당일 예약")

        // 가게 데이터에 빈칸 대신 "-" 가 들어간 칸이 있어서, 글자·숫자가 하나도 없는 값은 태그로 안 쓴다.
        // (필터 목록, 자동완성, 결과 카드의 "#-" 가 이걸로 빠진다)
        fun isRealTag(tag: String): Boolean = tag.any { it.isLetterOrDigit() }
    }

    // 특이사항 문장 안에 정해둔 키워드가 들어 있으면 그 키워드만 돌려준다.
    // 예: "당일 예약 가능", "당일 예약 가능 문의", "당일 예약 가능, 다양한 맛" -> 전부 "당일 예약" 하나로 묶인다
    // (띄어쓰기는 무시하고 비교한다)
    fun particularKeywords(): List<String> {
        val plain = particulars.replace(" ", "")
        return PARTICULAR_KEYWORDS.filter { plain.contains(it.replace(" ", "")) }
    }

    // 자동완성 후보로 쓰기 위해 모든 태그(기념일, 캐릭터, 컨셉, 데코 등)를 한 리스트로 합친다.
    fun allTags(): List<String> {
        // 특이사항은 문장 전체가 아니라, 정해둔 키워드(예: "당일 예약")만 같이 넣는다.
        return (listOf(
            anniversaries, cakeTypes, characters, concepts,
            decorations, objects, seasons, shapes, styles, targets, tastes
        ).flatten() + particularKeywords()).filter { isRealTag(it) }
    }

    // 검색 결과 카드에 보여줄 대표 태그 (최대 4개)
    fun displayTags(): List<String> {
        return (cakeTypes + concepts + characters + styles + shapes)
            .filter { isRealTag(it) }
            .distinct()
            .take(4)
    }

    // 검색 페이지에서 쓰는 함수.
    // 가게 이름, 주소뿐 아니라 캐릭터/컨셉/데코/모양/스타일/맛 등 모든 태그를 통틀어
    // 검색어(keyword)가 포함되어 있으면 true를 반환한다. 대소문자는 구분하지 않는다.
    fun matchesKeyword(keyword: String): Boolean {
        if (keyword.isBlank()) return true

        // 띄어쓰기는 무시하고 비교한다. ("당일예약"을 쳐도 "당일 예약 가능"이 잡히도록)
        val q = keyword.replace(" ", "")

        val simpleFields = listOf(name, address, description, particulars)
        if (simpleFields.any { it.replace(" ", "").contains(q, ignoreCase = true) }) return true

        val tagFields = listOf(
            anniversaries, cakeTypes, characters, concepts,
            decorations, objects, seasons, shapes, styles, targets, tastes
        )
        return tagFields.any { tags -> tags.any { it.replace(" ", "").contains(q, ignoreCase = true) } }
    }
}