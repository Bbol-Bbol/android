package com.bbolbbol.app.data

/**
 * 서버(같이 퀘스트를 이식한 local 서버, 시드 데이터)가 실제로 준 응답 표본. docs/reports/stage-9-samples/의 파일을 옮긴 것.
 * 9-3단계(모집 마감일 + 수행일)에서 날짜 칸을 서버의 새 응답 모양(UserQuestDtos.kt)에 맞춰 손으로 고침:
 * startDate·endDate → questDate·recruitUntil, recruiting·verifiedCount 추가, 상태는 새 6가지. "오늘"은 2026-12-02로 봄.
 * 서버의 새 계약 골든이 나오면 그 JSON으로 바꿀 것.
 * 토큰과 비밀값은 없음. UserQuestSamplesTest가 읽어서 모델과 맞는지 확인함 (서버가 필드 이름을 바꾸면 여기서 먼저 깨짐)
 */
internal object UserQuestSamples {
    /** 장소 검색(GET user-quests/place-candidates?query=카페&lat=37.5796&lng=126.977). 뽈뽈 카테고리 STUDY_CAFE, 이미 있는 장소(placeId)와 새 장소(null)가 섞여 있음 */
    const val PLACE_CANDIDATES =
        """{"success":true,"code":"COMMON200","message":"요청에 성공했습니다.","data":{"candidates":[{"kakaoPlaceId":"FAKE-1001","name":"뽈뽈 테스트 카페 광화문점","address":"서울 종로구 세종로 100","lat":37.5725,"lng":126.9765,"category":"CAFE","kakaoCategory":"음식점 > 카페 > 커피전문점","placeId":null,"distance":791},{"kakaoPlaceId":"FAKE-1005","name":"뽈뽈 스터디카페 안국점","address":"서울 종로구 안국동 50","lat":37.576,"lng":126.985,"category":"STUDY_CAFE","kakaoCategory":"서비스,산업 > 스터디카페","placeId":null,"distance":811},{"kakaoPlaceId":"SAMPLE-030","name":"어니언 안국(한옥 카페)","address":"서울 종로구 계동 140-26","lat":37.5764,"lng":126.9856,"category":"CAFE","kakaoCategory":"음식점 > 카페 > 커피전문점","placeId":30,"distance":837},{"kakaoPlaceId":"FAKE-1006","name":"카공 테스트 스터디카페","address":"서울 종로구 관철동 20","lat":37.57,"lng":126.985,"category":"STUDY_CAFE","kakaoCategory":"음식점 > 카페 > 스터디카페","placeId":null,"distance":1279},{"kakaoPlaceId":"1746397370","name":"스타벅스 중앙대점","address":"서울 동작구 흑석동 205-5","lat":37.5069760639586,"lng":126.958134851629,"category":"CAFE","kakaoCategory":"음식점 > 카페 > 커피전문점 > 스타벅스","placeId":37,"distance":8245}]}}"""

    /** 퀘스트 만들기(POST user-quests, 201). 만든 사람 혼자 */
    const val CREATE =
        """{"success":true,"code":"COMMON201","message":"퀘스트를 만들었습니다.","data":{"userQuestId":6,"title":"카페 같이 가요","description":"광화문에서 같이 커피 마셔요","placeName":"뽈뽈 테스트 카페 광화문점","address":"서울 종로구 세종로 100","lat":37.5725,"lng":126.9765,"radius":100,"category":"CAFE","placeId":null,"questDate":"2026-12-02","recruitUntil":"2026-12-02","capacity":3,"memberCount":1,"verifiedCount":0,"status":"TODAY","recruiting":true,"succeededAt":null,"shareCode":"3CUKX8","showCreatorProfile":true,"creator":{"nickname":"뽈뽈이","ageGroup":"TWENTIES","gender":"FEMALE","interests":["CAFE","PARK"]},"members":[{"userId":1,"nickname":"뽈뽈이","isCreator":true,"isMe":true,"verified":false}],"isCreator":true,"isMember":true,"verified":false,"myRewardPoint":0,"createdAt":"2026-12-02T04:12:01"}}"""

    /** 초대 코드로 찾기 (참여하지 않은 사람이 봄: members가 빈 배열) */
    const val CODE_LOOKUP =
        """{"success":true,"code":"COMMON200","message":"요청에 성공했습니다.","data":{"userQuestId":6,"title":"카페 같이 가요","description":"광화문에서 같이 커피 마셔요","placeName":"뽈뽈 테스트 카페 광화문점","address":"서울 종로구 세종로 100","lat":37.5725,"lng":126.9765,"radius":100,"category":"CAFE","placeId":null,"questDate":"2026-12-02","recruitUntil":"2026-12-02","capacity":3,"memberCount":1,"verifiedCount":0,"status":"TODAY","recruiting":true,"succeededAt":null,"shareCode":"3CUKX8","showCreatorProfile":true,"creator":{"nickname":"뽈뽈이","ageGroup":"TWENTIES","gender":"FEMALE","interests":["CAFE","PARK"]},"members":[],"isCreator":false,"isMember":false,"verified":false,"myRewardPoint":0,"createdAt":"2026-12-02T04:12:01"}}"""

    /** 참여(POST user-quests/{id}/members, 201) */
    const val JOIN =
        """{"success":true,"code":"COMMON201","message":"퀘스트에 참여했습니다.","data":{"userQuestId":6,"memberCount":2,"capacity":3}}"""

    /** 인증(POST user-quests/{id}/verifications, 201): 첫 사람, 아직 성공 아님 */
    const val VERIFY_FIRST =
        """{"success":true,"code":"COMMON201","message":"퀘스트를 인증했습니다.","data":{"verifiedAt":"2026-12-02T04:12:04","succeeded":false,"earnedPoint":0,"totalPoint":1050,"remainingCount":1}}"""

    /** 인증: 마지막 사람, 성공 +100점 */
    const val VERIFY_SUCCESS =
        """{"success":true,"code":"COMMON201","message":"퀘스트를 인증했습니다.","data":{"verifiedAt":"2026-12-02T04:12:06","succeeded":true,"earnedPoint":100,"totalPoint":850,"remainingCount":0}}"""

    /** 상세, 참여자(만든 사람이 아님)가 봄: userId는 내 줄에만 */
    const val DETAIL_MEMBER =
        """{"success":true,"code":"COMMON200","message":"요청에 성공했습니다.","data":{"userQuestId":6,"title":"카페 같이 가요","description":"광화문에서 같이 커피 마셔요","placeName":"뽈뽈 테스트 카페 광화문점","address":"서울 종로구 세종로 100","lat":37.5725,"lng":126.9765,"radius":100,"category":"CAFE","placeId":null,"questDate":"2026-12-02","recruitUntil":"2026-12-02","capacity":3,"memberCount":2,"verifiedCount":1,"status":"TODAY","recruiting":true,"succeededAt":null,"shareCode":"3CUKX8","showCreatorProfile":true,"creator":{"nickname":"뽈뽈이","ageGroup":"TWENTIES","gender":"FEMALE","interests":["CAFE","PARK"]},"members":[{"userId":null,"nickname":"뽈뽈이","isCreator":true,"isMe":false,"verified":true},{"userId":4,"nickname":"종로탐험가","isCreator":false,"isMe":true,"verified":false}],"isCreator":false,"isMember":true,"verified":false,"myRewardPoint":0,"createdAt":"2026-12-02T04:12:01"}}"""

    /** 상세, 참여하지 않은 사람이 봄 (시드 퀘스트라 createdAt에 마이크로초가 붙음) */
    const val DETAIL_NONMEMBER =
        """{"success":true,"code":"COMMON200","message":"요청에 성공했습니다.","data":{"userQuestId":1,"title":"경복궁 같이 산책","description":"경복궁에서 만나 한 바퀴 돌아요. 편한 신발을 신고 오세요!","placeName":"경복궁","address":"서울 종로구 세종로 1-1","lat":37.5796,"lng":126.977,"radius":300,"category":"HERITAGE","placeId":1,"questDate":"2026-12-04","recruitUntil":"2026-12-03","capacity":4,"memberCount":1,"verifiedCount":0,"status":"RECRUITING","recruiting":true,"succeededAt":null,"shareCode":"GBGJ23","showCreatorProfile":true,"creator":{"nickname":"종로탐험가","ageGroup":null,"gender":"MALE","interests":["LIBRARY"]},"members":[],"isCreator":false,"isMember":false,"verified":false,"myRewardPoint":0,"createdAt":"2026-12-01T04:08:35.363194"}}"""

    /** 상세, 만든 사람이 본 성공한 퀘스트 */
    const val DETAIL_SUCCEEDED =
        """{"success":true,"code":"COMMON200","message":"요청에 성공했습니다.","data":{"userQuestId":6,"title":"카페 같이 가요","description":"광화문에서 같이 커피 마셔요","placeName":"뽈뽈 테스트 카페 광화문점","address":"서울 종로구 세종로 100","lat":37.5725,"lng":126.9765,"radius":100,"category":"CAFE","placeId":null,"questDate":"2026-12-02","recruitUntil":"2026-12-02","capacity":3,"memberCount":2,"verifiedCount":2,"status":"SUCCEEDED","recruiting":true,"succeededAt":"2026-12-02T04:12:06","shareCode":"3CUKX8","showCreatorProfile":true,"creator":{"nickname":"뽈뽈이","ageGroup":"TWENTIES","gender":"FEMALE","interests":["CAFE","PARK"]},"members":[{"userId":1,"nickname":"뽈뽈이","isCreator":true,"isMe":true,"verified":true},{"userId":4,"nickname":"종로탐험가","isCreator":false,"isMe":false,"verified":true}],"isCreator":true,"isMember":true,"verified":true,"myRewardPoint":100,"createdAt":"2026-12-02T04:12:01"}}"""

    /** 공개 목록(위치를 보냄, size=2): distance가 있고 hasNext */
    const val LIST_PUBLIC =
        """{"success":true,"code":"COMMON200","message":"요청에 성공했습니다.","data":{"items":[{"userQuestId":4,"title":"광화문 카페 같이 인증","placeName":"뽈뽈 테스트 카페 광화문점","address":"서울 종로구 세종로 100","category":"CAFE","lat":37.5725,"lng":126.9765,"questDate":"2026-12-04","recruitUntil":"2026-12-03","status":"RECRUITING","recruiting":true,"memberCount":2,"verifiedCount":0,"capacity":3,"distance":791,"creator":{"nickname":"종로탐험가","ageGroup":null,"gender":"MALE"},"isMember":true,"verified":false,"rewardPoint":0},{"userQuestId":3,"title":"서촌 시장 구경","placeName":"통인시장","address":"서울 종로구 통인동 33","category":"SHOPPING","lat":37.5805,"lng":126.9694,"questDate":"2026-12-05","recruitUntil":"2026-12-05","status":"RECRUITING","recruiting":true,"memberCount":1,"verifiedCount":0,"capacity":5,"distance":677,"creator":{"nickname":"종로탐험가","ageGroup":null,"gender":null},"isMember":false,"verified":false,"rewardPoint":0}],"nextCursor":3,"hasNext":true}}"""

    /** 공개 목록(위치를 안 보냄): distance가 모두 null */
    const val LIST_PUBLIC_NOCOORDS =
        """{"success":true,"code":"COMMON200","message":"요청에 성공했습니다.","data":{"items":[{"userQuestId":4,"title":"광화문 카페 같이 인증","placeName":"뽈뽈 테스트 카페 광화문점","address":"서울 종로구 세종로 100","category":"CAFE","lat":37.5725,"lng":126.9765,"questDate":"2026-12-04","recruitUntil":"2026-12-03","status":"RECRUITING","recruiting":true,"memberCount":2,"verifiedCount":0,"capacity":3,"distance":null,"creator":{"nickname":"종로탐험가","ageGroup":null,"gender":"MALE"},"isMember":true,"verified":false,"rewardPoint":0},{"userQuestId":3,"title":"서촌 시장 구경","placeName":"통인시장","address":"서울 종로구 통인동 33","category":"SHOPPING","lat":37.5805,"lng":126.9694,"questDate":"2026-12-05","recruitUntil":"2026-12-05","status":"RECRUITING","recruiting":true,"memberCount":1,"verifiedCount":0,"capacity":5,"distance":null,"creator":{"nickname":"종로탐험가","ageGroup":null,"gender":null},"isMember":false,"verified":false,"rewardPoint":0},{"userQuestId":2,"title":"정독도서관 조용히 책 읽기","placeName":"정독도서관","address":"서울 종로구 화동 2-1","category":"LIBRARY","lat":37.5811,"lng":126.9847,"questDate":"2026-12-02","recruitUntil":"2026-12-02","status":"TODAY","recruiting":true,"memberCount":1,"verifiedCount":0,"capacity":3,"distance":null,"creator":{"nickname":"뽈뽈이","ageGroup":"TWENTIES","gender":"FEMALE"},"isMember":true,"verified":false,"rewardPoint":0},{"userQuestId":1,"title":"경복궁 같이 산책","placeName":"경복궁","address":"서울 종로구 세종로 1-1","category":"HERITAGE","lat":37.5796,"lng":126.977,"questDate":"2026-12-04","recruitUntil":"2026-12-03","status":"RECRUITING","recruiting":true,"memberCount":1,"verifiedCount":0,"capacity":4,"distance":null,"creator":{"nickname":"종로탐험가","ageGroup":null,"gender":"MALE"},"isMember":false,"verified":false,"rewardPoint":0}],"nextCursor":null,"hasNext":false}}"""

    /** 공개 목록 둘째 쪽(cursor 사용): 끝 */
    const val LIST_PUBLIC_PAGE2 =
        """{"success":true,"code":"COMMON200","message":"요청에 성공했습니다.","data":{"items":[{"userQuestId":2,"title":"정독도서관 조용히 책 읽기","placeName":"정독도서관","address":"서울 종로구 화동 2-1","category":"LIBRARY","lat":37.5811,"lng":126.9847,"questDate":"2026-12-02","recruitUntil":"2026-12-02","status":"TODAY","recruiting":true,"memberCount":1,"verifiedCount":0,"capacity":3,"distance":699,"creator":{"nickname":"뽈뽈이","ageGroup":"TWENTIES","gender":"FEMALE"},"isMember":true,"verified":false,"rewardPoint":0},{"userQuestId":1,"title":"경복궁 같이 산책","placeName":"경복궁","address":"서울 종로구 세종로 1-1","category":"HERITAGE","lat":37.5796,"lng":126.977,"questDate":"2026-12-04","recruitUntil":"2026-12-03","status":"RECRUITING","recruiting":true,"memberCount":1,"verifiedCount":0,"capacity":4,"distance":0,"creator":{"nickname":"종로탐험가","ageGroup":null,"gender":"MALE"},"isMember":false,"verified":false,"rewardPoint":0}],"nextCursor":null,"hasNext":false}}"""

    /** 내 목록: 성공한 퀘스트(rewardPoint 100)도 나옴 */
    const val LIST_MINE =
        """{"success":true,"code":"COMMON200","message":"요청에 성공했습니다.","data":{"items":[{"userQuestId":6,"title":"카페 같이 가요","placeName":"뽈뽈 테스트 카페 광화문점","address":"서울 종로구 세종로 100","category":"CAFE","lat":37.5725,"lng":126.9765,"questDate":"2026-12-02","recruitUntil":"2026-12-02","status":"SUCCEEDED","recruiting":true,"memberCount":2,"verifiedCount":2,"capacity":3,"distance":null,"creator":{"nickname":"뽈뽈이","ageGroup":"TWENTIES","gender":"FEMALE"},"isMember":true,"verified":true,"rewardPoint":100},{"userQuestId":4,"title":"광화문 카페 같이 인증","placeName":"뽈뽈 테스트 카페 광화문점","address":"서울 종로구 세종로 100","category":"CAFE","lat":37.5725,"lng":126.9765,"questDate":"2026-12-04","recruitUntil":"2026-12-03","status":"RECRUITING","recruiting":true,"memberCount":2,"verifiedCount":0,"capacity":3,"distance":null,"creator":{"nickname":"종로탐험가","ageGroup":null,"gender":"MALE"},"isMember":true,"verified":false,"rewardPoint":0},{"userQuestId":2,"title":"정독도서관 조용히 책 읽기","placeName":"정독도서관","address":"서울 종로구 화동 2-1","category":"LIBRARY","lat":37.5811,"lng":126.9847,"questDate":"2026-12-02","recruitUntil":"2026-12-02","status":"TODAY","recruiting":true,"memberCount":1,"verifiedCount":0,"capacity":3,"distance":null,"creator":{"nickname":"뽈뽈이","ageGroup":"TWENTIES","gender":"FEMALE"},"isMember":true,"verified":false,"rewardPoint":0}],"nextCursor":null,"hasNext":false}}"""

    /** 포인트 내역: 같이 퀘스트 성공 보너스(USER_QUEST_BONUS) 줄이 섞여 있음 */
    const val POINT_HISTORIES =
        """{"success":true,"code":"COMMON200","message":"요청에 성공했습니다.","data":{"histories":[{"historyId":72,"type":"QUEST_COMPLETE","point":300,"completionId":63,"placeId":1,"userQuestId":null,"placeName":"경복궁","category":"HERITAGE","createdAt":"2026-12-02T04:12:07"},{"historyId":70,"type":"USER_QUEST_BONUS","point":100,"completionId":null,"placeId":null,"userQuestId":6,"placeName":"카페 같이 가요","category":"CAFE","createdAt":"2026-12-02T04:12:06"},{"historyId":4,"type":"QUEST_COMPLETE","point":300,"completionId":4,"placeId":28,"userQuestId":null,"placeName":"정독도서관","category":"LIBRARY","createdAt":"2026-11-30T15:20:00"},{"historyId":3,"type":"QUEST_COMPLETE","point":150,"completionId":3,"placeId":2,"userQuestId":null,"placeName":"창덕궁","category":"HERITAGE","createdAt":"2026-11-29T11:00:00"},{"historyId":2,"type":"QUEST_COMPLETE","point":300,"completionId":2,"placeId":11,"userQuestId":null,"placeName":"북촌한옥마을","category":"HERITAGE","createdAt":"2026-11-26T14:00:00"},{"historyId":1,"type":"QUEST_COMPLETE","point":300,"completionId":1,"placeId":2,"userQuestId":null,"placeName":"창덕궁","category":"HERITAGE","createdAt":"2026-11-23T10:30:00"}],"nextCursor":null,"hasNext":false}}"""

    /** 일반 도착 인증(POST places/{id}/completions): 수락 없이 됨(이 서버에는 수락 강제가 없음) */
    const val COMPLETION_NO_ACCEPT =
        """{"success":true,"code":"COMMON201","message":"퀘스트를 완료했습니다.","data":{"completionId":63,"placeId":1,"placeName":"경복궁","isFirstVisit":true,"earnedPoint":300,"totalPoint":1450,"completedAt":"2026-12-02T04:12:07","photoBonusPoint":50,"photoDeadline":"2026-12-02T05:12:07"}}"""

    /** 없는 퀘스트(404) */
    const val ERROR_404 =
        """{"success":false,"code":"USERQUEST404","message":"존재하지 않거나 삭제된 퀘스트입니다.","data":null}"""

    /** 입력값 오류(400): 한 칸 */
    const val ERROR_400_FIELDS =
        """{"success":false,"code":"COMMON400","message":"입력값을 다시 확인해 주세요.","data":{"errors":[{"field":"title","reason":"제목은 2자 이상 30자 이하여야 합니다."}]}}"""

    /** 입력값 오류(400): 여러 칸 */
    const val ERROR_400_FIELDS_MULTI =
        """{"success":false,"code":"COMMON400","message":"입력값을 다시 확인해 주세요.","data":{"errors":[{"field":"title","reason":"제목은 2자 이상 30자 이하여야 합니다."},{"field":"capacity","reason":"정원은 2명 이상 10명 이하여야 합니다(만든 사람 포함)."}]}}"""

    /** 수행일이 아닌 날 인증(400) */
    const val ERROR_NOT_QUEST_DAY =
        """{"success":false,"code":"USERQUEST4001","message":"수행일이 아닙니다.","data":null}"""

    /** 모집 마감이 지난 뒤 참여·참여 취소·내보내기·마감일 수정(400) */
    const val ERROR_RECRUIT_CLOSED =
        """{"success":false,"code":"USERQUEST4007","message":"모집이 끝났습니다.","data":null}"""

    /** 끝났거나 모집에 실패한 퀘스트에 인증·수정(400) */
    const val ERROR_QUEST_CLOSED =
        """{"success":false,"code":"USERQUEST4008","message":"끝났거나 모집에 실패한 퀘스트입니다.","data":null}"""

    /** 성공한 뒤 새로 참여·수정(409) */
    const val ERROR_ALREADY_SUCCEEDED =
        """{"success":false,"code":"USERQUEST4094","message":"이미 성공한 퀘스트입니다.","data":null}"""

    /** 로그인이 필요함(401) */
    const val ERROR_401 =
        """{"success":false,"code":"AUTH401","message":"로그인이 필요합니다.","data":null}"""
}
