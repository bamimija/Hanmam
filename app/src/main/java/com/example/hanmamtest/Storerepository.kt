package com.example.hanmamtest

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore

// 파이어스토어 "stores" 컬렉션을 불러와서 앱 전체(MainActivity, SearchActivity 등)가
// 공유해서 쓸 수 있게 해주는 저장소.
// 한 번 불러온 뒤에는 메모리에 캐싱해두고, 두 번째 호출부터는 재사용한다.
object StoreRepository {

    private val db = FirebaseFirestore.getInstance()

    var stores: List<CakeStore> = listOf()
        private set

    // Firestore에 latitude/longitude가 숫자(Number)로 들어있든, 실수로 문자열(String)로
    // 들어있든 상관없이 안전하게 Double로 변환해주는 헬퍼 함수.
    private fun getDoubleField(doc: DocumentSnapshot, field: String): Double {
        return when (val value = doc.get(field)) {
            is Number -> value.toDouble()
            is String -> value.toDoubleOrNull() ?: 0.0
            else -> 0.0
        }
    }

    // 파이어스토어에서 "stores" 컬렉션을 읽어와 stores 리스트를 채운다.
    // 이미 불러온 적이 있으면(stores가 비어있지 않으면) 네트워크 요청 없이 바로 콜백을 호출한다.
    fun loadStores(
        onComplete: (List<CakeStore>) -> Unit,
        onError: ((Exception) -> Unit)? = null
    ) {
        if (stores.isNotEmpty()) {
            onComplete(stores)
            return
        }

        db.collection("stores")
            .get()
            .addOnSuccessListener { snapshot ->

                stores = snapshot.documents.map { doc ->
                    // 가게 이름은 별도 필드가 아니라 문서 ID
                    val name = doc.id
                    val address = doc.getString("address") ?: ""
                    val description = doc.getString("description") ?: ""
                    val latitude = getDoubleField(doc, "latitude")
                    val longitude = getDoubleField(doc, "longitude")
                    val instagramUrl = doc.getString("instagramUrl") ?: ""
                    val imageUrl = doc.getString("imageUrl") ?: ""
                    // 작은 사진 주소 목록 (없으면 빈 목록 → 상세페이지 사진 줄이 안 보임)
                    val photoUrls = (doc.get("photoUrls") as? List<*>)?.filterIsInstance<String>() ?: emptyList()
                    val particulars = doc.getString("particulars") ?: ""

                    // anniversary1, anniversary2 ... 처럼 번호 붙은 필드들을
                    // null이 아닌 것만 모아 리스트로 합친다.
                    val anniversaries = (1..8).mapNotNull { doc.getString("anniversary$it") }
                    val cakeTypes = (1..2).mapNotNull { doc.getString("cake type $it") }
                    val characters = (1..7).mapNotNull { doc.getString("character$it") }
                    val concepts = (1..5).mapNotNull { doc.getString("concept$it") }
                    val decorations = (1..9).mapNotNull { doc.getString("decoration$it") }
                    val objects = (1..5).mapNotNull { doc.getString("object$it") }
                    val seasons = (1..5).mapNotNull { doc.getString("season$it") }
                    val shapes = (1..6).mapNotNull { doc.getString("shape$it") }
                    val styles = (1..5).mapNotNull { doc.getString("style$it") }
                    val targets = (1..2).mapNotNull { doc.getString("target$it") }
                    val tastes = (1..9).mapNotNull { doc.getString("taste$it") }

                    CakeStore(
                        name = name,
                        address = address,
                        description = description,
                        latitude = latitude,
                        longitude = longitude,
                        instagramUrl = instagramUrl,
                        imageUrl = imageUrl,
                        photoUrls = photoUrls,
                        anniversaries = anniversaries,
                        cakeTypes = cakeTypes,
                        characters = characters,
                        concepts = concepts,
                        decorations = decorations,
                        objects = objects,
                        particulars = particulars,
                        seasons = seasons,
                        shapes = shapes,
                        styles = styles,
                        targets = targets,
                        tastes = tastes
                    )
                }

                onComplete(stores)
            }
            .addOnFailureListener { e ->
                onError?.invoke(e)
            }
    }
}