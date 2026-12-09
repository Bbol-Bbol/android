package com.bbolbbol.app.data

/**
 * 더 받을 것이 없는 칭호(마지막 단계까지 받음)의 코드 (ui/title/의 TitleCode 이름). 앱이 켜져 있는 동안만 들고 있음.
 * 도착 인증 뒤 "새 칭호"를 확인하려고 활동 일지 전체를 받을지 정할 때 씀 (ui/title/MyTitles.kt의 mayGainTitle):
 * 카페 탐험가 Lv.3을 이미 받은 것을 알면 카페 인증으로는 일지를 받지 않음.
 * 활동 일지를 받아 칭호를 셀 때마다 통째로 바꿔 끼움 (마이페이지, 지도). 받은 적이 없으면 비어 있고, 그때는 일지를 받아 봄.
 * 화면의 ViewModel이 아니라 여기에 두는 까닭: 로그아웃할 때 비워야 다음에 로그인한 계정이 앞 사람의 칭호 때문에 새 칭호 알림을 놓치지 않음
 * (지도 ViewModel은 로그아웃 뒤에도 살아 있을 수 있음. MissionDoneStore와 같은 자리에서 비움)
 */
object TitleDoneStore {
    @Volatile
    private var codes: Set<String> = emptySet()

    /** 이 칭호를 마지막 단계까지 받은 것을 아는지 */
    fun has(code: String): Boolean = code in codes

    /** 방금 받은 활동 일지로 센 값으로 바꿔 끼움 */
    fun replace(codes: Set<String>) {
        this.codes = codes
    }

    /** 로그아웃·탈퇴 시 (TokenStore.clear) */
    fun clear() {
        codes = emptySet()
    }
}
