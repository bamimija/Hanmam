package com.example.hanmamtest

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore

// 리뷰 한 건
data class Review(
    val id: String = "",
    val storeName: String = "",     // 어떤 가게의 리뷰인지 (가게 이름 = 문서 ID)
    val nickname: String = "",
    val rating: Int = 0,            // 별점 1~5
    val content: String = "",
    val createdAt: Long = 0L,       // 작성 시각 (밀리초)
    val authorId: String = ""       // 작성한 폰의 고유 ID (UserIdentity). "내 리뷰" 구분용
)

// 파이어스토어 "reviews" 컬렉션에 리뷰를 저장하고 불러오는 저장소.
// 리뷰 한 건이 문서 하나이고, 가게별로 storeName 필드로 구분한다.
object ReviewRepository {

    private val db = FirebaseFirestore.getInstance()

    // 리뷰 저장
    fun addReview(
        review: Review,
        onSuccess: () -> Unit,
        onError: (Exception) -> Unit
    ) {
        val data = hashMapOf(
            "storeName" to review.storeName,
            "nickname" to review.nickname,
            "rating" to review.rating,
            "content" to review.content,
            "createdAt" to review.createdAt,
            "authorId" to review.authorId
        )

        db.collection("reviews")
            .add(data)
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e -> onError(e) }
    }

    // 특정 가게의 리뷰를 최신순으로 불러온다.
    // (whereEqualTo + orderBy를 같이 쓰면 파이어스토어 색인을 따로 만들어야 해서,
    //  조건으로만 불러오고 정렬은 앱에서 한다)
    fun loadReviews(
        storeName: String,
        onComplete: (List<Review>) -> Unit,
        onError: (Exception) -> Unit
    ) {
        db.collection("reviews")
            .whereEqualTo("storeName", storeName)
            .get()
            .addOnSuccessListener { snapshot ->
                onComplete(snapshot.documents.map { toReview(it) }.sortedByDescending { it.createdAt })
            }
            .addOnFailureListener { e -> onError(e) }
    }

    // 내가 쓴 리뷰(authorId가 내 ID인 것)를 모든 가게에서 최신순으로 불러온다. 마이페이지용.
    fun loadMyReviews(
        authorId: String,
        onComplete: (List<Review>) -> Unit,
        onError: (Exception) -> Unit
    ) {
        db.collection("reviews")
            .whereEqualTo("authorId", authorId)
            .get()
            .addOnSuccessListener { snapshot ->
                onComplete(snapshot.documents.map { toReview(it) }.sortedByDescending { it.createdAt })
            }
            .addOnFailureListener { e -> onError(e) }
    }

    // 모든 가게의 평균 별점과 리뷰 개수를 한 번에 불러온다. (가게 이름 -> (평균 별점, 리뷰 개수))
    // 리스트 뷰 화면처럼 가게가 여러 개 나오는 곳에서, 가게마다 따로 불러오지 않으려고 쓴다.
    fun loadRatingSummaries(
        onComplete: (Map<String, Pair<Double, Int>>) -> Unit,
        onError: (Exception) -> Unit
    ) {
        db.collection("reviews")
            .get()
            .addOnSuccessListener { snapshot ->
                val grouped = snapshot.documents
                    .map { toReview(it) }
                    .groupBy { it.storeName }

                onComplete(
                    grouped.mapValues { (_, list) ->
                        Pair(list.map { it.rating }.average(), list.size)
                    }
                )
            }
            .addOnFailureListener { e -> onError(e) }
    }

    // 파이어스토어 문서 -> Review 변환
    private fun toReview(doc: DocumentSnapshot): Review {
        return Review(
            id = doc.id,
            storeName = doc.getString("storeName") ?: "",
            nickname = doc.getString("nickname") ?: "익명",
            rating = (doc.get("rating") as? Number)?.toInt() ?: 0,
            content = doc.getString("content") ?: "",
            createdAt = (doc.get("createdAt") as? Number)?.toLong() ?: 0L,
            authorId = doc.getString("authorId") ?: ""
        )
    }
}