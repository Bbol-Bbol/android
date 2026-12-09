package com.bbolbbol.app.ui.title

import com.bbolbbol.app.data.ApiService
import com.bbolbbol.app.data.CompletionLogItem
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.apiCall

/** 활동 일지를 한 번에 받는 줄 수 (서버 최대, api-docs: size 1~50) */
const val TITLE_LOG_PAGE_SIZE = 50

/** 이어 받는 쪽 수의 상한. 50줄 × 20쪽 = 최근 인증 1,000번까지 보고 멈춤 (서버가 다음 쪽이 있다고만 계속 답해도 끝없이 돌지 않게) */
const val TITLE_LOG_MAX_PAGES = 20

/**
 * 칭호 계산에 쓸 활동 일지 전체를 받음: GET /users/me/completions를 기간 없이(가입한 날부터 지금까지) 최신순 50줄씩,
 * 응답의 nextCursor로 다음 쪽을 이어 받음 (활동 일지 화면과 같은 completionLog).
 *   - hasNext가 false거나 nextCursor가 없으면 끝
 *   - 서버가 같은 커서를 다시 주면 거기서 멈춤 (같은 쪽을 되풀이해 받지 않게)
 *   - maxPages쪽을 받았으면 더 있어도 멈춤
 * 한 쪽이라도 실패하면 failure: 일부만 받은 일지로 칭호를 세면 받은 칭호가 안 받은 것처럼 보임.
 * 캐시하지 않음 (연작 퀘스트 진행률과 같음): 마이 탭에 들어올 때마다 새로 받아서 방금 한 인증이 바로 반영됨
 *   api = 테스트에서 가짜 서버를 끼울 때만 넘김
 */
suspend fun loadAllCompletions(api: ApiService = Network.api, maxPages: Int = TITLE_LOG_MAX_PAGES): Result<List<CompletionLogItem>> {
    val all = mutableListOf<CompletionLogItem>()
    var cursor: Long? = null
    repeat(maxPages) {
        val page = apiCall { api.completionLog(cursor = cursor, size = TITLE_LOG_PAGE_SIZE) }.getOrElse { return Result.failure(it) }
        all += page.completions
        val next = page.nextCursor
        if (!page.hasNext || next == null || next == cursor) return Result.success(all)
        cursor = next
    }
    return Result.success(all)
}
