package com.bbolbbol.app.ui.userquest

import android.Manifest
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.location.LocationCompat
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.toRoute
import com.bbolbbol.app.data.ApiException
import com.bbolbbol.app.data.CompletionRequest
import com.bbolbbol.app.data.UserQuestCodes
import com.bbolbbol.app.data.UserQuestDetail
import com.bbolbbol.app.data.UserQuestMemberItem
import com.bbolbbol.app.data.UserQuestNetwork
import com.bbolbbol.app.data.UserQuestReportRequest
import com.bbolbbol.app.data.UserQuestVerifyResponse
import com.bbolbbol.app.data.userQuestCall
import com.bbolbbol.app.data.userQuestCallNoData
import com.bbolbbol.app.ui.map.granted
import com.bbolbbol.app.ui.mypage.CARD_BODY_V_PADDING
import com.bbolbbol.app.ui.mypage.CARD_H_PADDING
import com.bbolbbol.app.ui.mypage.CARD_V_PADDING
import com.bbolbbol.app.ui.mypage.CardHeader
import com.bbolbbol.app.ui.mypage.CenteredError
import com.bbolbbol.app.ui.mypage.InfoRow
import com.bbolbbol.app.ui.mypage.MyPageCard
import com.bbolbbol.app.ui.mypage.SubPageLayout
import com.bbolbbol.app.ui.mypage.TextLink
import com.bbolbbol.app.ui.mypage.fetchCategoryNames
import com.bbolbbol.app.ui.theme.Celebration
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// =====================================================================================
// 같이 퀘스트 상세 (목록·내 퀘스트의 카드, 홈의 진행 중인 퀘스트 줄, 코드로 참여, 만들기 직후 → 이 화면)
//
// 위에서 아래로:
//   1. 제목·상태·수행일·모집·인원  설명이 있으면 설명도
//   2. 상태 안내               "12월 12일(토)에 만나요! 그날 장소에서 2명 이상 인증하면…", "1명 더 인증하면 성공하고…" 등 (statusNotice)
//   3. 장소                    [지도에서 보기]는 뽈뽈에 있는 장소이고 동작 중이 아닐 때만
//   4. 만든 사람               닉네임과, 만든 사람이 공개한 연령대·성별·관심 카테고리만 (비공개로 고른 값은 서버가 안 줌)
//   5. 참여자                  참여한 사람에게만 보임. 참여하지 않은 사람에게는 서버가 빈 목록을 주고 인원은 위의 "참여 N/M명"만 앎
//   6. 초대 코드와 [공유하기]    모집 중일 때 (참여하지 않은 사람에게도 보임)
//   7. 버튼들                  [참여하기] [도착 인증하기] [참여 취소] [수정] [삭제] [신고하기] (actionsFor가 정함)
//                              도착 인증은 수행일 당일에만 (그 전에는 흐린 버튼과 "수행일 당일에만 인증할 수 있어요.")
//
// 쓰는 API (UserQuestApi.kt): 상세, 참여, 참여 취소, 내보내기, 인증, 삭제, 신고, place-categories
//
// 동작(참여·취소·인증·삭제·내보내기·신고)은 서버가 상태와 규칙을 최종 판단함. 한 번에 하나만 보내고(연타 방지),
// 서버에서 끝난 동작은 상세를 다시 받아 화면을 맞춤. 다시 받기가 끝날 때까지 버튼을 막아서 옛 상세의 버튼이 눌리지 않게 함.
// 상태 바꾸는 규칙은 아래 internal 함수들(begin, afterSuccess, afterFailure, withDetail, withGone ...)이 정해서 화면 없이 테스트함
// =====================================================================================

/** 동작이 잘 끝났다는 안내가 떠 있는 시간(ms) */
private const val NOTICE_MS = 4000L

/**
 * 맨 위 카드의 "수행일"·"모집"·"인원" 줄에서 이름 칸의 폭. 마이페이지 InfoRow의 기본(96dp)은 짧은 이름에 너무 넓어서 값 칸이 좁아졌음
 * ("12.12(토) · 인증 1명" 같은 값이 큰 글꼴에서 말줄임됨). 세 줄이 같은 값이라야 값의 왼쪽 시작선이 맞음
 */
private val INFO_LABEL_WIDTH = 64.dp

data class UserQuestDetailUiState(
    val loading: Boolean = true, // 처음 받는 중 (상세가 아직 없음). 다시 받는 중에는 화면이 상세를 그대로 보여줌
    val detail: UserQuestDetail? = null,
    val categoryNames: Map<String, String> = emptyMap(), // 카테고리 코드 → 이름 (GET /place-categories)
    val error: String? = null, // 상세를 못 받은 이유 (보여줄 상세가 없을 때)
    val notFound: Boolean = false, // 삭제됐거나, 참여자가 아닌데 끝났거나 숨겨졌음 (USERQUEST404)
    val busy: DetailAction? = null, // 서버로 나가 있거나, 끝난 뒤 상세를 다시 받는 중인 동작. 있으면 다른 동작을 못 함
    val kickingUserId: Long? = null, // busy가 KICK일 때 내보내는 참여자
    val locating: Boolean = false, // busy가 VERIFY이고 아직 위치를 잡는 중 (요청은 안 나감)
    val settling: Boolean = false, // busy인 동작이 서버에서 끝났고 상세를 다시 받는 중. 그 상세가 오면 busy도 풀림
    val settledOk: Boolean = false, // settling일 때, 그 동작이 원하던 대로 됐는지. 실패해서 상세를 맞추러 가는 중이면 false (withGone)
    val actionError: String? = null, // 마지막 동작이 실패한 이유. 다음 동작을 시작하면 지움
    val refreshError: String? = null, // 보이는 상세를 조용히 다시 받다가 실패한 이유. 다시 받기에 성공하거나 다음 동작을 시작하면 지움
    val notice: String? = null, // 동작이 잘 끝났다는 안내 ("참여했어요."). 몇 초 뒤 사라짐
    val celebration: String? = null, // 인증으로 퀘스트가 성공했을 때 축하 창에 보일 문구
    val leave: String? = null, // 이 화면을 떠나야 함 (삭제함, 참여 취소로 더 볼 수 없음). 문구를 Toast로 알리고 이전 화면으로. 떠나는 동안 화면은 비움
)

// ---------------- 상태 바꾸는 규칙 (화면 없이 테스트함: UserQuestDetailStateTest) ----------------

/** 한 번 해 본 동작의 결과: 새 화면 상태와, 상세를 다시 받아야 하는지 */
internal data class ActionResult(val state: UserQuestDetailUiState, val reload: Boolean)

/**
 * 새 동작을 시작함. 다른 동작이 나가 있거나(연타 포함) 보여줄 상세가 없으면 null.
 * locating이 true면 인증하려고 위치를 잡는 중
 */
internal fun UserQuestDetailUiState.begin(action: DetailAction, kickingUserId: Long? = null, locating: Boolean = false): UserQuestDetailUiState? =
    if (busy != null || detail == null) {
        null
    } else {
        copy(busy = action, kickingUserId = kickingUserId, locating = locating, actionError = null, refreshError = null, notice = null)
    }

/** 동작을 끝냄 (상세를 다시 받지 않는 경우) */
internal fun UserQuestDetailUiState.finished(): UserQuestDetailUiState =
    copy(busy = null, kickingUserId = null, locating = false, settling = false, settledOk = false)

/**
 * 동작이 서버에서 끝났고 상세를 다시 받으러 감. 다시 받기가 끝날 때까지 busy를 풀지 않아서 옛 상세의 버튼이 눌리지 않음.
 * succeeded = 동작이 원하던 대로 됐는지 (잘 끝났거나 이미 원하던 상태였음). 실패해서 상세를 맞추러 가는 것이면 false:
 * 다시 받았더니 퀘스트가 사라졌을 때, 하지 못한 동작을 "참여를 취소했어요"처럼 된 것으로 알리면 안 되기 때문 (withGone)
 */
internal fun UserQuestDetailUiState.settling(succeeded: Boolean): UserQuestDetailUiState =
    copy(locating = false, settling = true, settledOk = succeeded)

/** 동작 뒤의 다시 받기였으면(settling) 그것이 끝났으니 막아 둔 동작을 풂 */
private fun UserQuestDetailUiState.settled(): UserQuestDetailUiState = if (settling) finished() else this

/** 상세를 받았음. 동작 뒤의 다시 받기였으면 새 상세와 함께 한 번에 버튼이 풀림. 다시 받기 실패 문구는 지움 */
internal fun UserQuestDetailUiState.withDetail(d: UserQuestDetail): UserQuestDetailUiState =
    settled().copy(loading = false, detail = d, error = null, refreshError = null, notFound = false)

/**
 * 상세가 보이지 않게 됐음 (USERQUEST404). 동작이 방금 원하던 대로 끝난 뒤라면(참여 취소가 퀘스트를 성공시킨 경우 등)
 * "찾을 수 없어요" 화면 대신 그 동작의 안내를 알리고 떠남 (leaveNoticeWhenGone). 동작이 실패해서 상세를 맞추러 가던 중이면
 * (settledOk가 false) 그 동작이 된 것처럼 알리지 않고 "찾을 수 없어요". 이미 떠나는 중이면(삭제함 등) 그 안내를 그대로 둠.
 * 떠나는 동안에는 상세를 두고 안내(notice)는 지움: 상세를 지우면 떠나는 동안 빈 오류 글자와 [다시 시도]가 비치고,
 * 안내를 두면 곧 뜨는 Toast와 같은 문구가 두 번 보임
 */
internal fun UserQuestDetailUiState.withGone(): UserQuestDetailUiState {
    val leaving = (if (settling && settledOk) leaveNoticeWhenGone(busy) else null) ?: leave
    val base = settled()
    return if (leaving != null) {
        base.copy(loading = false, error = null, notFound = false, notice = null, leave = leaving)
    } else {
        base.copy(loading = false, detail = null, error = null, notFound = true)
    }
}

/**
 * 상세를 못 받았음 (그 밖의 실패). 보이던 상세가 있으면 그대로 두고 이유만 알리고(refreshError), 없으면 오류 화면.
 * 동작의 실패(actionError)와 따로 둠: 다시 받기에 성공하면 이 문구만 지우고, 동작 실패 문구는 다음 동작까지 둠
 */
internal fun UserQuestDetailUiState.withLoadError(message: String): UserQuestDetailUiState {
    val base = settled()
    return if (base.detail != null) base.copy(loading = false, refreshError = message) else base.copy(loading = false, error = message)
}

/** 동작이 서버에서 잘 끝났을 때. 인증이면 verified에 서버 응답을 줌 */
internal fun UserQuestDetailUiState.afterSuccess(action: DetailAction, verified: UserQuestVerifyResponse? = null): ActionResult = when (action) {
    DetailAction.JOIN -> ActionResult(settling(succeeded = true).copy(notice = "참여했어요."), reload = true)
    DetailAction.CANCEL -> ActionResult(settling(succeeded = true).copy(notice = CANCELLED_NOTICE), reload = true)
    DetailAction.KICK -> ActionResult(settling(succeeded = true).copy(notice = "참여자를 내보냈어요."), reload = true)
    DetailAction.VERIFY -> {
        // 퀘스트가 성공했으면 축하 창. 아직이면 한 줄 배너만 (몇 명이 더 인증해야 하는지는 다시 받은 상세의 상태 안내가 알림)
        val success = verified?.succeeded == true
        ActionResult(
            settling(succeeded = true).copy(
                celebration = verified?.takeIf { success }?.let(::verifySuccessMessage),
                notice = VERIFIED_NOTICE.takeUnless { success },
            ),
            reload = true,
        )
    }
    DetailAction.DELETE -> ActionResult(finished().copy(leave = DELETED_NOTICE), reload = false)
    DetailAction.REPORT -> ActionResult(finished().copy(notice = "신고했어요. 여러 명이 신고하면 퀘스트가 숨겨져요."), reload = false)
}

/**
 * 동작이 실패했을 때. 실패를 classifyActionFailure로 나눠서 다룸:
 *   - wanted에 든 코드는 원하던 상태가 이미 된 것이라 오류로 보이지 않고 상세를 다시 받아 맞춤 (이미 참여함, 이미 참여자가 아님)
 *     leaveIfWanted가 있으면 다시 받지 않고 그 안내를 알리고 떠남 (삭제하려는데 이미 삭제됨)
 *   - 퀘스트가 사라졌으면(USERQUEST404) "찾을 수 없어요"
 *   - 앱이 아는 상태가 서버와 어긋나 있었으면(정원 참, 수행일이 아님, 모집이 끝남 등) 이유를 알리고 상세를 다시 받아 맞춤
 *   - 그 밖(위치 거절, 권한, 인터넷 끊김 등)은 이유만 알림
 * reload가 false면 어긋난 경우에도 다시 받지 않음 (신고: 신고가 쌓여 퀘스트가 숨겨지면 신고한 비참여자는 다시 받을 때 404가 됨)
 */
internal fun UserQuestDetailUiState.afterFailure(
    e: Throwable,
    wanted: Set<String> = emptySet(),
    reload: Boolean = true,
    leaveIfWanted: String? = null,
): ActionResult {
    val code = (e as? ApiException)?.code
    return when (classifyActionFailure(code, wanted)) {
        FailureKind.WANTED_STATE -> when {
            leaveIfWanted != null -> ActionResult(finished().copy(leave = leaveIfWanted), reload = false)
            reload -> ActionResult(settling(succeeded = true), reload = true) // 이미 원하던 상태: 된 것으로 봄
            else -> ActionResult(finished(), reload = false)
        }
        FailureKind.GONE -> ActionResult(finished().copy(detail = null, notFound = true, loading = false), reload = false)
        FailureKind.STALE ->
            if (reload) ActionResult(settling(succeeded = false).copy(actionError = questErrorMessage(e)), reload = true) // 하지 못했음
            else ActionResult(finished().copy(actionError = questErrorMessage(e)), reload = false)
        FailureKind.SHOW_ONLY -> ActionResult(finished().copy(actionError = questErrorMessage(e)), reload = false)
    }
}

// ---------------- ViewModel ----------------

class UserQuestDetailViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
    private val questId = savedStateHandle.toRoute<UserQuestDetailRoute>().id

    private val _ui = MutableStateFlow(UserQuestDetailUiState())
    val ui = _ui.asStateFlow()

    // 먼저 보낸 요청이 늦게 도착해서 새 상세를 덮지 않도록 취소하려고 들고 있음
    private var loadJob: Job? = null
    private var noticeJob: Job? = null

    // shouldRefreshOnResume이 보는 값: 화면이 보이기 시작한 횟수와, 전에 다시 보인 적이 있는지
    private var starts = 0
    private var resumedBefore = false

    init {
        // 카테고리 이름. 실패해도 코드로 대신 보여주면 돼서 에러로 치지 않음
        viewModelScope.launch {
            fetchCategoryNames().onSuccess { names -> _ui.update { it.copy(categoryNames = names) } }
        }
        // 상세는 화면이 열리는 전환(약 0.7초)이 끝나기를 기다리지 않고 만들어질 때 바로 받음
        load(silent = false)
    }

    /** 화면이 보이기 시작할 때마다 부름 (ON_START). 전환이 끝나기 전에 떠났다 돌아온 것도 세려고 onResume과 따로 둠 */
    fun onStart() {
        starts++
    }

    /**
     * 화면이 보일 때마다 부름 (ON_RESUME). 처음 들어온 것은 받지 않음 (init에서 이미 받음).
     * 그 밖에(수정하고 돌아옴, 들어오자마자 떠났다 돌아옴, 공유 창·권한 창·다른 앱에서 돌아옴 등)는
     * 보이는 상세가 있으면 화면은 그대로 두고 조용히 새로 받음 (shouldRefreshOnResume)
     */
    fun onResume() {
        val due = shouldRefreshOnResume(starts, resumedBefore)
        resumedBefore = true
        if (due) load(silent = _ui.value.detail != null)
    }

    /** 상세를 못 받았을 때 [다시 시도] */
    fun reload() = load(silent = false)

    private fun load(silent: Boolean) {
        loadJob?.cancel()
        if (!silent) _ui.update { it.copy(loading = true, error = null, notFound = false) }
        loadJob = viewModelScope.launch {
            userQuestCall { UserQuestNetwork.api.detail(questId) }
                .onSuccess { d -> _ui.update { it.withDetail(d) } }
                .onFailure { e ->
                    if ((e as? ApiException)?.code == UserQuestCodes.NOT_FOUND) _ui.update { it.withGone() }
                    else _ui.update { it.withLoadError(questErrorMessage(e)) }
                }
        }
    }

    // ---- 동작

    fun join() = perform(DetailAction.JOIN, wanted = setOf(UserQuestCodes.ALREADY_JOINED)) {
        userQuestCall { UserQuestNetwork.api.join(questId) }
    }

    fun cancel() = perform(DetailAction.CANCEL, wanted = setOf(UserQuestCodes.NOT_A_MEMBER)) {
        userQuestCallNoData { UserQuestNetwork.api.cancel(questId) }
    }

    /** 만든 사람이 인증하지 않은 참여자를 내보냄. userId는 참여자 줄의 userId */
    fun kick(userId: Long) = perform(DetailAction.KICK, kickingUserId = userId, wanted = setOf(UserQuestCodes.NOT_A_MEMBER)) {
        userQuestCallNoData { UserQuestNetwork.api.kick(questId, userId) }
    }

    /** 이미 없어진 퀘스트를 지우려 한 것도 원하던 상태라서 삭제한 것처럼 떠남 */
    fun delete() = perform(DetailAction.DELETE, wanted = setOf(UserQuestCodes.NOT_FOUND), leaveIfWanted = DELETED_NOTICE) {
        userQuestCallNoData { UserQuestNetwork.api.delete(questId) }
    }

    fun report(reason: String) = perform(DetailAction.REPORT, reload = false) {
        userQuestCallNoData { UserQuestNetwork.api.report(questId, UserQuestReportRequest(reason)) }
    }

    /**
     * [도착 인증하기]. freshLocation으로 누른 시점의 위치를 받아 서버에 보냄 (지도 화면의 도착 인증과 같음).
     * 반경 안인지, 모의 위치가 아닌지는 서버가 판정함.
     * gpsOn = 기기의 위치(GPS)가 켜져 있는지. 꺼져 있으면 위치를 기다리지 않고 바로 켜라고 알리고,
     * 위치를 기다리다 못 받았을 때도 꺼져서인지 다시 확인해 알맞은 문구를 보임 (locationFailedMessage)
     */
    fun verify(freshLocation: suspend () -> Location?, gpsOn: () -> Boolean) = perform(DetailAction.VERIFY, locating = true) {
        if (!gpsOn()) return@perform Result.failure(ApiException("LOCATION", locationFailedMessage(gpsOn = false)))
        // 위치 권한이 그 사이 꺼졌으면 위치 요청이 SecurityException을 던짐: 앱이 죽지 않게 위치를 못 받은 것으로 봄
        val location = try {
            freshLocation()
        } catch (e: SecurityException) {
            null
        }
        if (location == null) {
            Result.failure(ApiException("LOCATION", locationFailedMessage(gpsOn())))
        } else {
            _ui.update { it.copy(locating = false) }
            val body = CompletionRequest(
                lat = location.latitude,
                lng = location.longitude,
                accuracy = location.accuracy.toDouble(),
                isMockLocation = LocationCompat.isMock(location),
            )
            userQuestCall { UserQuestNetwork.api.verify(questId, body) }
        }
    }

    /** 새 동작을 시작해도 되면 보내고, 끝나면 결과를 반영함. 다른 동작이 나가 있으면(연타 포함) 아무것도 안 함 */
    private fun perform(
        action: DetailAction,
        kickingUserId: Long? = null,
        locating: Boolean = false,
        wanted: Set<String> = emptySet(),
        reload: Boolean = true,
        leaveIfWanted: String? = null,
        request: suspend () -> Result<Any>,
    ) {
        val started = _ui.value.begin(action, kickingUserId, locating) ?: return
        _ui.value = started
        viewModelScope.launch {
            request()
                .onSuccess { data -> applyResult(_ui.value.afterSuccess(action, data as? UserQuestVerifyResponse)) }
                .onFailure { e -> applyResult(_ui.value.afterFailure(e, wanted, reload, leaveIfWanted)) }
        }
    }

    private fun applyResult(result: ActionResult) {
        _ui.value = result.state
        if (result.state.notice != null) clearNoticeLater()
        if (result.reload) load(silent = true)
    }

    private fun clearNoticeLater() {
        noticeJob?.cancel()
        noticeJob = viewModelScope.launch {
            delay(NOTICE_MS)
            _ui.update { it.copy(notice = null) }
        }
    }

    /** 위치 권한 거절 같은, 서버까지 가지 않은 실패를 알림 (동작 중이면 건드리지 않음) */
    fun showError(message: String) = _ui.update { if (it.busy == null) it.copy(actionError = message) else it }

    /** 축하 창을 닫음 */
    fun celebrated() = _ui.update { it.copy(celebration = null) }
}

// ---------------- 화면 ----------------

/**
 *   onBack     : 왼쪽 위 화살표. 삭제하거나 참여 취소로 더 볼 수 없을 때도 이전 화면으로 돌아감
 *   onEdit     : [수정] → 만들기·수정 화면
 *   onShowOnMap: [지도에서 보기] → 지도 탭에서 그 장소를 엶 (뽈뽈에 있는 장소일 때만)
 */
@Composable
fun UserQuestDetailScreen(
    onBack: () -> Unit,
    onEdit: (id: Long) -> Unit,
    onShowOnMap: (placeId: Long) -> Unit,
    vm: UserQuestDetailViewModel = viewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = LocalActivity.current

    // 화면이 보일 때마다 부름: 처음 들어왔을 때는 ViewModel이 이미 받았으므로 건너뛰고,
    // 수정하고 돌아오거나(들어오자마자 떠났다 돌아온 것도) 공유 창·권한 창에서 돌아오면 조용히 다시 받음
    StartAndResumeEffect(onStart = vm::onStart, onResume = vm::onResume)

    // 화면을 떠나야 할 때(삭제함, 참여 취소로 더 볼 수 없음): 안내를 알리고 이전 화면으로.
    // leave를 비우지 않음: 이동이 막혀서(이미 다른 화면으로 가는 중이라 onBack이 아무 일도 안 함) 못 떠났어도,
    // 이 화면이 다시 보이면 다시 떠나게 하려고. 떠나는 동안 화면은 비워 둠 (아래 when의 첫 줄)
    LaunchedEffect(ui.leave) {
        ui.leave?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            onBack()
        }
    }

    // ---- 도착 인증: 정확한 위치 권한이 없으면 여기서 바로 요청함
    // 내 위치는 장소까지 거리를 안내하는 데 씀 (권한이 있을 때만 받음). Activity가 ViewModel에 남지 않게 applicationContext로 만듦
    val myLocation = rememberFineLocation()
    val locationClient = remember { LocationServices.getFusedLocationProviderClient(context.applicationContext) }
    // 기기의 위치(GPS)가 켜져 있는지: 인증을 누를 때마다 새로 확인함. 인증 요청이 Activity를 붙들고 있지 않게 applicationContext로 확인
    val appContext = context.applicationContext
    val gpsOn = { LocationManagerCompat.isLocationEnabled(appContext.getSystemService(LocationManager::class.java)) }
    var needSettings by rememberSaveable { mutableStateOf(false) } // 시스템 권한 창을 더 못 띄우는 상태
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            vm.verify({ locationClient.freshLocation() }, gpsOn)
        } else {
            // 거부로 끝났는데 shouldShowRequestPermissionRationale이 false면 더 띄울 수 없는 상태로 봄 (지도 화면과 같은 방식)
            needSettings = activity?.shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION) != true
            vm.showError(verifyPermissionMessage(result[Manifest.permission.ACCESS_COARSE_LOCATION] == true, needSettings))
        }
    }
    val onVerify = {
        when {
            context.granted(Manifest.permission.ACCESS_FINE_LOCATION) -> vm.verify({ locationClient.freshLocation() }, gpsOn)
            needSettings -> openAppSettings(context)
            else -> permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }

    // ---- 확인 창들 (돌리거나 앱을 잠깐 나갔다 와도 유지)
    var confirmCancel by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var kickTarget by rememberSaveable { mutableStateOf<Long?>(null) }
    var reportOpen by rememberSaveable { mutableStateOf(false) }
    var reportReason by rememberSaveable { mutableStateOf<String?>(null) }

    val d = ui.detail
    SubPageLayout(title = "파티 퀘스트", onBack = onBack, notice = ui.notice) {
        when {
            // 떠나는 중: 상세나 빈 오류 글자가 떠나는 동안 비치지 않게 비워 둠
            ui.leave != null -> Box(Modifier.fillMaxSize())
            d != null -> DetailBody(
                d = d,
                ui = ui,
                distance = myLocation?.metersTo(d.lat, d.lng),
                onJoin = vm::join,
                onVerify = onVerify,
                onCancel = { confirmCancel = true },
                onEdit = { onEdit(d.userQuestId) },
                onDelete = { confirmDelete = true },
                onReport = { reportOpen = true },
                onKick = { userId -> kickTarget = userId },
                onShare = { shareQuest(context, d) },
                onShowOnMap = onShowOnMap,
            )
            ui.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            // 없어진 퀘스트는 다시 해도 같아서 [다시 시도]를 붙이지 않음
            ui.notFound -> Box(Modifier.fillMaxSize().padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
                CenteredError(QUEST_NOT_FOUND_MESSAGE)
            }
            else -> Column(
                Modifier.fillMaxSize().padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                CenteredError(ui.error.orEmpty())
                TextButton(onClick = vm::reload) { Text("다시 시도") }
            }
        }
    }

    if (confirmCancel) {
        ConfirmDialog(
            title = "참여를 취소할까요?",
            text = "모집 마감 전이고 정원이 남아 있으면 다시 참여할 수 있어요.",
            confirmLabel = "참여 취소",
            onConfirm = {
                confirmCancel = false
                vm.cancel()
            },
            onDismiss = { confirmCancel = false },
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "퀘스트를 삭제할까요?",
            text = "삭제하면 참여한 사람들도 더 볼 수 없어요. 되돌릴 수 없어요.",
            confirmLabel = "삭제하기",
            destructive = true,
            onConfirm = {
                confirmDelete = false
                vm.delete()
            },
            onDismiss = { confirmDelete = false },
        )
    }
    kickTarget?.let { userId ->
        val nickname = d?.members?.firstOrNull { it.userId == userId }?.nickname ?: "이 참여자"
        ConfirmDialog(
            title = "${nickname}님을 내보낼까요?",
            text = "모집 중에만, 아직 인증하지 않은 참여자만 내보낼 수 있어요. 내보낸 사람도 모집 마감 전에는 다시 참여할 수 있어요.",
            confirmLabel = "내보내기",
            destructive = true,
            onConfirm = {
                kickTarget = null
                vm.kick(userId)
            },
            onDismiss = { kickTarget = null },
        )
    }
    if (reportOpen) {
        ReportDialog(
            selected = reportReason,
            onSelect = { reportReason = it },
            onConfirm = {
                reportReason?.let(vm::report)
                reportOpen = false
                reportReason = null
            },
            onDismiss = {
                reportOpen = false
                reportReason = null
            },
        )
    }

    // 인증으로 퀘스트가 성공했으면 폭죽과 함께 축하 창
    ui.celebration?.let { Celebration("파티 퀘스트 성공!", listOf(it), vm::celebrated) }
}

/** 상세 내용과 버튼들. 전체가 스크롤됨 */
@Composable
private fun DetailBody(
    d: UserQuestDetail,
    ui: UserQuestDetailUiState,
    distance: Float?,
    onJoin: () -> Unit,
    onVerify: () -> Unit,
    onCancel: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onReport: () -> Unit,
    onKick: (userId: Long) -> Unit,
    onShare: () -> Unit,
    onShowOnMap: (placeId: Long) -> Unit,
) {
    // 오늘은 remember로 고정하지 않고 그릴 때마다 새로 봄. 다만 버튼과 안내는 서버가 준 상태(status)를 함께 보므로,
    // 화면을 연 채 자정을 넘겨도 바로 바뀌지는 않고 다시 그리거나 화면에 돌아와 상세를 다시 받을 때(onResume) 반영됨.
    // 인증할 수 있는지는 결국 서버가 정함 (수행일이 아니면 USERQUEST4001)
    val today = todayInKorea()
    val actions = actionsFor(d, today)
    val notice = statusNotice(d, today)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 1. 제목·상태·수행일·모집·인원
        MyPageCard {
            Column(
                Modifier.padding(horizontal = CARD_H_PADDING, vertical = CARD_V_PADDING),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusChip(d.status)
                    d.category?.let {
                        QuestChip(ui.categoryNames[it] ?: it, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
                Text(d.title, style = MaterialTheme.typography.titleLarge)
                if (d.description.isNotBlank()) Text(d.description, style = MaterialTheme.typography.bodyMedium)
                InfoRow("수행일", dayText(d.questDate), labelWidth = INFO_LABEL_WIDTH)
                InfoRow("모집", recruitLine(d), labelWidth = INFO_LABEL_WIDTH)
                InfoRow("인원", detailMemberLine(d), labelWidth = INFO_LABEL_WIDTH)
            }
        }

        // 2. 상태 안내
        notice?.let {
            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                Text(it, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }

        // 3. 장소
        MyPageCard {
            Column {
                CardHeader(
                    title = "장소",
                    action = if (canShowOnMap(d, busy = ui.busy != null)) "지도에서 보기" else null,
                    onAction = { d.placeId?.let(onShowOnMap) },
                )
                Column(
                    Modifier.padding(horizontal = CARD_H_PADDING, vertical = CARD_BODY_V_PADDING),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(d.placeName, style = MaterialTheme.typography.titleSmall)
                    if (d.address.isNotBlank()) {
                        Text(d.address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("인증 반경 ${d.radius}m", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // 4. 만든 사람: 공개된 값만 (서버가 비공개 값을 null로 줌)
        MyPageCard {
            Column {
                CardHeader(title = "만든 사람")
                Text(
                    creatorLine(d.creator, ui.categoryNames),
                    Modifier.padding(horizontal = CARD_H_PADDING, vertical = CARD_BODY_V_PADDING),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        // 5. 참여자: 참여한 사람에게만 서버가 줌
        if (d.members.isNotEmpty()) {
            MyPageCard {
                Column {
                    CardHeader(title = "참여자")
                    Column(
                        Modifier.padding(horizontal = CARD_H_PADDING, vertical = CARD_BODY_V_PADDING),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        d.members.forEach { m -> MemberRow(d, m, ui, onKick) }
                    }
                }
            }
        }

        // 6. 초대 코드: 모집이 끝난 퀘스트의 코드는 쓸모가 없어서 숨김
        if (actions.share.visible) {
            MyPageCard {
                Column {
                    CardHeader(title = "초대 코드")
                    Column(
                        Modifier.padding(horizontal = CARD_H_PADDING, vertical = CARD_BODY_V_PADDING),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(d.shareCode, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                        Text(
                            "친구가 홈의 [파티 퀘스트] 카드에서 [코드로 참여]를 눌러 이 코드를 넣으면 참여할 수 있어요.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(onClick = onShare, enabled = actions.share.enabled, modifier = Modifier.fillMaxWidth()) { Text("공유하기") }
                    }
                }
            }
        }

        // 7. 버튼들
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // 같은 이유가 버튼 아래에 이미 보이면 오류는 숨김 (정원이 가득 찼어요가 두 번 안 보이게)
            visibleActionError(ui.actionError, d, today)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            // 보이는 상세를 조용히 다시 받다가 실패했을 때: 상세는 그대로 두고 이유만. 다시 받기에 성공하면 사라짐
            ui.refreshError?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            ActionButton(actions.join, "참여하기", "참여하는 중...", ui.busy == DetailAction.JOIN, ui.busy != null, onClick = onJoin)

            // 장소까지 멀면 거리를 알려 주고 막음. 거리를 모르면(권한 없음 등) 막지 않고 눌렀을 때 권한을 요청함
            val blocker = verifyBlocker(d.radius, distance)
            val verifyAct = if (actions.verify is Act.Enabled && blocker != null) Act.Disabled(blocker) else actions.verify
            ActionButton(
                verifyAct, "도착 인증하기", if (ui.locating) "위치 확인 중..." else "인증하는 중...",
                ui.busy == DetailAction.VERIFY, ui.busy != null, onClick = onVerify,
            )
            if (verifyAct is Act.Enabled && distance != null) {
                Text("장소에 도착했어요! 도착 인증하기를 눌러 주세요.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }

            ActionButton(actions.cancel, "참여 취소", "취소하는 중...", ui.busy == DetailAction.CANCEL, ui.busy != null, primary = false, onClick = onCancel)
            // 모집이 끝나 취소 버튼이 숨겨졌으면 왜 없는지 알려 줌
            cancelClosedNotice(d, today)?.let {
                Text(
                    it,
                    Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton(actions.edit, "수정", "수정", false, ui.busy != null, Modifier.weight(1f), primary = false, onClick = onEdit)
                ActionButton(actions.delete, "삭제", "삭제하는 중...", ui.busy == DetailAction.DELETE, ui.busy != null, Modifier.weight(1f), primary = false, onClick = onDelete)
            }
            if (actions.report.visible) {
                TextButton(onClick = onReport, enabled = actions.report.enabled && ui.busy == null, modifier = Modifier.fillMaxWidth()) {
                    Text(if (ui.busy == DetailAction.REPORT) "신고하는 중..." else "신고하기")
                }
            }
        }
    }
}

/** 참여자 한 줄: [닉네임 (나) / 만든 사람] ...... [인증 완료/대기 중] [내보내기] */
@Composable
private fun MemberRow(d: UserQuestDetail, m: UserQuestMemberItem, ui: UserQuestDetailUiState, onKick: (userId: Long) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(
                if (m.isMe) "${m.nickname} (나)" else m.nickname,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (m.isCreator) Text("만든 사람", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            if (m.verified) "인증 완료" else "대기 중",
            style = MaterialTheme.typography.labelLarge,
            color = if (m.verified) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // 만든 사람만, 아직 인증하지 않은 다른 참여자를 내보낼 수 있음
        val userId = m.userId
        if (canKick(d, m) && userId != null) {
            TextLink(
                if (ui.kickingUserId == userId) "내보내는 중..." else "내보내기",
                enabled = ui.busy == null,
                onClick = { onKick(userId) },
            )
        }
    }
}

/**
 * 동작 버튼 하나. act가 숨김이면 아무것도 안 그림, 눌리지 않게 보이는 이유(Disabled)가 있으면 버튼 아래에 이유를 적음.
 * working = 이 버튼의 동작이 나가 있음(글자가 workingLabel로 바뀜), anyBusy = 어떤 동작이든 나가 있음(모든 버튼이 눌리지 않음)
 */
@Composable
private fun ActionButton(
    act: Act,
    label: String,
    workingLabel: String,
    working: Boolean,
    anyBusy: Boolean,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    onClick: () -> Unit,
) {
    if (!act.visible) return
    val enabled = act.enabled && !anyBusy
    val text = if (working) workingLabel else label
    if (primary) {
        Button(onClick = onClick, enabled = enabled, modifier = modifier.fillMaxWidth().height(56.dp)) {
            Text(text, style = MaterialTheme.typography.titleLarge)
        }
    } else {
        OutlinedButton(onClick = onClick, enabled = enabled, modifier = modifier.fillMaxWidth()) { Text(text) }
    }
    (act as? Act.Disabled)?.let {
        Text(it.reason, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** 신고 이유를 고르는 창. 이유를 고르면 [신고하기]가 켜짐 */
@Composable
private fun ReportDialog(selected: String?, onSelect: (String) -> Unit, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("퀘스트 신고") },
        text = {
            Column {
                Text(
                    "신고 이유를 골라 주세요. 여러 명이 신고하면 퀘스트가 숨겨져요.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                REPORT_REASON_OPTIONS.forEach { (code, label) ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onSelect(code) }.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selected == code, onClick = { onSelect(code) })
                        Text(label)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onConfirm, enabled = selected != null) { Text("신고하기") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

/** 공유 창을 엶: 제목, 장소, 수행일, 모집 마감일, 초대 코드 (좌표는 넣지 않음). 공유할 수 있는 앱이 없으면 아무 일도 안 함 */
private fun shareQuest(context: Context, d: UserQuestDetail) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, shareSubject(d))
        putExtra(Intent.EXTRA_TEXT, shareText(d))
    }
    runCatching { context.startActivity(Intent.createChooser(intent, "파티 퀘스트 공유")) }
}
