package com.bbolbbol.app.ui.mypage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bbolbbol.app.data.ApiException
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.NicknameChangeRequest
import com.bbolbbol.app.data.TokenStore
import com.bbolbbol.app.data.apiCall
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay

// =====================================================================================
// 개인정보 관리 (마이페이지 닉네임 옆 톱니바퀴 → 이 화면)
//
//   PersonalInfoUiState  : 화면 상태 (계정 정보 + 닉네임/탈퇴 다이얼로그)
//   PersonalInfoViewModel: 아래 API 호출
//   SettingScreen        : 화면 (AppNavHost의 composable<Route.PersonalInfo>에서 부름)
//   ※ 파일·화면 이름은 Setting, 상태·ViewModel·라우트 이름은 PersonalInfo로 섞여 있음 (같은 화면임)
//
// 와이어프레임 메모의 기능 3가지:
//   1. 닉네임 수정  PATCH  /users/me          (다이얼로그에서 입력)
//   2. 로그아웃     POST   /auth/logout       → 저장된 토큰 삭제 → 시작 화면
//   3. 탈퇴        DELETE /users/me          (확인 다이얼로그) → 저장된 토큰 삭제 → 시작 화면
// 화면을 열 때 GET /users/me 로 지금 닉네임, 이메일, 로그인 방식을 받아서 보여줌.
//
// 토큰을 지우면 AppNavHost가 TokenStore.isLoggedIn 변화를 보고 알아서 시작 화면으로 보냄
// (그래서 이 화면은 로그아웃/탈퇴 뒤 이동을 직접 하지 않음).
// =====================================================================================

/** 안내 알림(닉네임을 바꿨어요 등)을 보여주는 시간. 다음에 바꿀 수 있는 날짜까지 읽을 수 있게 4초 */
private const val NOTICE_SHOW_MILLIS = 4_000L

/** api-docs 닉네임 규칙: 2~10자 한글·영문·숫자 (회원가입, 온보딩과 같은 규칙) */
private val NICKNAME_REGEX = Regex("^[가-힣a-zA-Z0-9]{2,10}$")

data class PersonalInfoUiState(
    val loading: Boolean = false,
    val error: String? = null, // 불러오기 실패. 화면 가운데에 문구를 보여줌 (다시 열면 새로 받음)
    val notice: String? = null, // 위쪽에 떠 있는 안내 알림 (예: "닉네임을 바꿨어요."). 몇 초 뒤 자동으로 사라짐

    // 계정 정보 (GET /users/me)
    val nickname: String = "", // 닉네임이 없는 계정이면 빈 문자열
    val email: String? = null, // 카카오 가입자가 이메일 제공에 동의 안 했으면 null
    val loginType: String = "", // EMAIL 또는 KAKAO

    // 닉네임 변경 다이얼로그
    val nicknameDialogOpen: Boolean = false,
    val nicknameInput: String = "",
    val nicknameError: String? = null, // 입력칸 아래 문구 (중복, 금칙어, 30일 제한 등)
    val nicknameSaving: Boolean = false,

    // 로그아웃
    val loggingOut: Boolean = false,

    // 회원 탈퇴 확인 다이얼로그
    val withdrawDialogOpen: Boolean = false,
    val withdrawing: Boolean = false,
    val withdrawError: String? = null,
) {
    /** 입력한 닉네임이 규칙에 맞는지. 맞지 않으면 [저장] 버튼을 비활성화 */
    val nicknameValid: Boolean get() = NICKNAME_REGEX.matches(nicknameInput.trim())
}

class PersonalInfoViewModel : ViewModel() {
    private val _ui = MutableStateFlow(PersonalInfoUiState())
    val ui = _ui.asStateFlow()

    init {
        // 이 화면은 열 때마다 새로 만들어져서(뒤로 가면 사라짐) init에서 한 번만 불러오면 됨
        load()
    }

    /** GET /users/me. 화면을 열 때(init) 부름 */
    fun load() {
        _ui.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            apiCall { Network.api.me() }
                .onSuccess { me ->
                    _ui.update {
                        it.copy(nickname = me.nickname ?: "", email = me.email, loginType = me.loginType)
                    }
                }
                .onFailure { e -> _ui.update { it.copy(error = e.message) } }
            _ui.update { it.copy(loading = false) }
        }
    }

    // ---------------- 1. 닉네임 수정 ----------------

    /** 다이얼로그를 열 때 지금 닉네임을 입력칸에 채워 둠 */
    fun openNicknameDialog() = _ui.update {
        it.copy(nicknameDialogOpen = true, nicknameInput = it.nickname, nicknameError = null, notice = null)
    }

    fun closeNicknameDialog() = _ui.update { it.copy(nicknameDialogOpen = false) }

    fun onNicknameInput(value: String) = _ui.update { it.copy(nicknameInput = value, nicknameError = null) }

    /**
     * PATCH /users/me { nickname }.
     * 성공하면 다이얼로그를 닫고, 응답의 nextChangeableAt(다음에 바꿀 수 있는 시각)을 안내함.
     * 형식 검사는 화면에서도 하지만(버튼 비활성화) 서버도 한 번 더 검사함.
     */
    fun saveNickname() {
        val s = _ui.value
        val input = s.nicknameInput.trim()
        if (!s.nicknameValid || s.nicknameSaving) return
        _ui.update { it.copy(nicknameSaving = true, nicknameError = null) }
        viewModelScope.launch {
            apiCall { Network.api.changeNickname(NicknameChangeRequest(input)) }
                .onSuccess { res ->
                    val next = res.nextChangeableAt?.let { " ${formatDateTime(it)}부터 다시 바꿀 수 있어요." } ?: ""
                    _ui.update {
                        it.copy(
                            nickname = res.nickname ?: input,
                            nicknameDialogOpen = false,
                            notice = "닉네임을 바꿨어요.$next",
                        )
                    }
                    showNoticeForAWhile()
                }
                .onFailure { e -> _ui.update { it.copy(nicknameError = nicknameErrorMessage(e)) } }
            _ui.update { it.copy(nicknameSaving = false) }
        }
    }

    // 안내 알림을 지우는 예약. 알림이 새로 뜨면 이전 예약은 취소하고 다시 셈
    private var noticeJob: Job? = null

    /** 안내 알림(notice)을 NOTICE_SHOW_MILLIS 동안만 보여주고 지움 (지도·마이페이지 에러 알림처럼 위에 떠 있다가 사라짐) */
    private fun showNoticeForAWhile() {
        noticeJob?.cancel()
        noticeJob = viewModelScope.launch {
            delay(NOTICE_SHOW_MILLIS)
            _ui.update { it.copy(notice = null) }
        }
    }

    /**
     * 닉네임 관련 에러 코드만 화면용 문구로 바꿈 (ApiService.changeNickname 주석, API.numbers 에러 코드 표):
     *   USER4092 이미 사용 중 (지금 내 닉네임과 같은 값도 여기에 걸림)
     *   USER4001 금칙어 포함
     *   USER4002 바꾼 뒤 30일이 안 지남. data.nextChangeableAt에 바꿀 수 있는 시각이 옴
     * 나머지(네트워크 오류, 형식 오류 등)는 서버/apiCall 문구 그대로
     */
    private fun nicknameErrorMessage(e: Throwable): String? {
        val api = e as? ApiException
        return when (api?.code) {
            "USER4092" -> "이미 사용 중인 닉네임이에요."
            "USER4001" -> "쓸 수 없는 단어가 들어 있어요."
            "USER4002" -> {
                val next = runCatching {
                    api.data?.jsonObject?.get("nextChangeableAt")?.jsonPrimitive?.contentOrNull
                }.getOrNull()
                if (next != null) "닉네임은 30일에 한 번 바꿀 수 있어요. ${formatDateTime(next)}부터 바꿀 수 있어요."
                else "닉네임은 30일에 한 번 바꿀 수 있어요."
            }
            else -> e.message
        }
    }

    // ---------------- 2. 로그아웃 ----------------

    /**
     * POST /auth/logout 후 저장된 토큰을 지움.
     * 서버 요청이 실패해도(네트워크 등) 기기에서는 로그아웃되어야 하니까 결과와 상관없이 토큰을 지움.
     */
    fun logout() {
        if (_ui.value.loggingOut) return
        _ui.update { it.copy(loggingOut = true) }
        viewModelScope.launch {
            runCatching { Network.api.logout() }
            TokenStore.clear() // → AppNavHost가 시작 화면으로 보냄
        }
    }

    // ---------------- 3. 회원 탈퇴 ----------------

    fun openWithdrawDialog() = _ui.update { it.copy(withdrawDialogOpen = true, withdrawError = null) }

    fun closeWithdrawDialog() = _ui.update { it.copy(withdrawDialogOpen = false) }

    /**
     * DELETE /users/me. 되돌릴 수 없어서 확인 다이얼로그의 [탈퇴하기]에서만 부름.
     * 성공하면 서버가 모든 기기에서 로그아웃시키고, 앱은 저장된 토큰을 지움 → 시작 화면.
     * 실패하면 다이얼로그 안에 문구를 보여주고 그대로 둠.
     */
    fun withdraw() {
        if (_ui.value.withdrawing) return
        _ui.update { it.copy(withdrawing = true, withdrawError = null) }
        viewModelScope.launch {
            apiCall { Network.api.withdraw() }
                .onSuccess { TokenStore.clear() }
                .onFailure { e -> _ui.update { it.copy(withdrawError = e.message) } }
            _ui.update { it.copy(withdrawing = false) }
        }
    }
}

/**
 * onBack: 왼쪽 위 화살표 → 마이페이지 (마이페이지는 돌아오면 새로 불러와서 바뀐 닉네임이 바로 보임)
 */
@Composable
fun SettingScreen(
    onBack: () -> Unit,
    vm: PersonalInfoViewModel = viewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()

    SubPageLayout(
        title = "개인정보 관리",
        onBack = onBack,
        // 불러오기 실패 문구는 다른 하위 화면과 같이 상단 바 아래 영역 정가운데에
        // (MyPageCommon.kt의 SubPageLayout). 위의 계정 카드 칸은 실패하면 "-"로 보임
        centerMessage = ui.error?.let { CenterMessage.Error(it) }, // 화면을 다시 열면 새로 받음
        // 닉네임 변경 성공 안내: 인터넷 에러 알림과 같은 알약 모양으로 위쪽에 떠 있다가 4초 뒤 사라짐
        notice = ui.notice,
    ) {
        // 스크롤 없이 화면 높이에 맞춤: 내용이 계정 카드 하나와 버튼 한 줄뿐이라 작은 폰에서도 다 들어감.
        // 스크롤이 없어야 "남는 공간(weight 1f)"을 쓸 수 있음 (verticalScroll 안에서는 높이가 무한대라 weight가 동작하지 않음)
        //
        //   [계정 카드]
        //   (남는 공간 weight 1f)  ← 빈 칸 (불러오기 실패 문구는 SubPageLayout이 화면 정가운데에 겹쳐 그림)
        //   [로그아웃][회원 탈퇴]  ← 남는 공간이 위에서 밀어 줘서 항상 화면 맨 아래
        Column(
            modifier = Modifier
                .fillMaxSize()
                // bottom 24dp: 맨 아래 버튼이 화면 끝에 딱 붙지 않게.
                // 시스템 내비게이션 바 높이는 AppNavHost의 Scaffold padding이 이미 빼 줘서 따로 안 더함
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AccountCard(ui, onEditNickname = vm::openNicknameDialog)

            // 계정 카드와 버튼 사이 남는 공간을 전부 차지해서 버튼을 맨 아래로 밀어 줌
            Spacer(Modifier.weight(1f))

            // 로그아웃 / 회원 탈퇴: 같은 모양의 테두리 버튼 두 개를 화면 맨 아래 가운데에 나란히.
            // 버튼 폭은 fillMaxWidth를 빼서 글자 길이 + 좌우 여백(ACCOUNT_BUTTON_PADDING)만큼만 차지함
            Row(
                modifier = Modifier.align(Alignment.CenterHorizontally),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AccountButton(
                    text = if (ui.loggingOut) "로그아웃 중..." else "로그아웃",
                    enabled = !ui.loggingOut,
                    onClick = vm::logout,
                )
                // 누르면 바로 탈퇴하지 않고 확인 다이얼로그(WithdrawDialog)를 먼저 띄움
                AccountButton(
                    text = "회원 탈퇴",
                    onClick = vm::openWithdrawDialog,
                )
            }
        }
    }

    if (ui.nicknameDialogOpen) NicknameDialog(ui, vm)
    if (ui.withdrawDialogOpen) WithdrawDialog(ui, vm)
}

/** 로그아웃/회원 탈퇴 버튼의 글자 좌우 여백. 기본값(24dp)보다 줄여서 버튼이 글자보다 조금만 크게 */
private val ACCOUNT_BUTTON_PADDING = PaddingValues(horizontal = 16.dp, vertical = 8.dp)

/**
 * 로그아웃, 회원 탈퇴가 같이 쓰는 버튼. 두 버튼이 똑같은 모양이 되도록 한곳에서 정의함.
 * 폭을 지정하지 않아서(fillMaxWidth 없음) 글자 길이에 맞춰 줄어듦
 */
@Composable
private fun AccountButton(text: String, onClick: () -> Unit, enabled: Boolean = true) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        contentPadding = ACCOUNT_BUTTON_PADDING,
    ) { Text(text, maxLines = 1) }
}

/**
 *   계정
 *   ─────────────────────────────────────────
 *   닉네임   (고정 96dp)           뽈뽈이   변경
 *   이메일                    abc@example.com
 *   로그인 방식                    이메일 로그인
 *
 * InfoRow(MyPageCommon.kt)를 써서 이름 칸 고정, 값 칸 오른쪽 정렬 한 줄 → 값 길이와 상관없이 위치 고정
 */
@Composable
private fun AccountCard(ui: PersonalInfoUiState, onEditNickname: () -> Unit) {
    MyPageCard {
        Column {
            CardHeader(title = "계정")
            Column(
                modifier = Modifier.padding(horizontal = CARD_H_PADDING, vertical = CARD_BODY_V_PADDING), // MyPageCommon.kt
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                InfoRow(
                    "닉네임",
                    ui.nickname.ifEmpty { "-" },
                    action = "변경",
                    actionEnabled = !ui.loading, // 지금 닉네임을 받기 전에는 못 누르게
                    onAction = onEditNickname,
                )
                InfoRow("이메일", ui.email ?: "-")
                InfoRow("로그인 방식", loginTypeLabel(ui.loginType).ifEmpty { "-" })
            }
        }
    }
}

/** 닉네임 변경 다이얼로그. 규칙에 안 맞으면 [저장] 비활성화 + 입력칸 아래 안내 */
@Composable
private fun NicknameDialog(ui: PersonalInfoUiState, vm: PersonalInfoViewModel) {
    AlertDialog(
        onDismissRequest = vm::closeNicknameDialog,
        title = { Text("닉네임 변경") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = ui.nicknameInput,
                    onValueChange = vm::onNicknameInput,
                    label = { Text("새 닉네임") },
                    singleLine = true,
                    isError = ui.nicknameError != null,
                    modifier = Modifier.fillMaxWidth(),
                )
                // 서버 에러가 있으면 그것을, 없으면 규칙 안내를 보여줌
                Text(
                    ui.nicknameError ?: "2~10자 한글·영문·숫자. 30일에 한 번 바꿀 수 있어요.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (ui.nicknameError != null) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = vm::saveNickname,
                enabled = ui.nicknameValid && !ui.nicknameSaving,
            ) { Text(if (ui.nicknameSaving) "저장 중..." else "저장") }
        },
        dismissButton = { TextButton(onClick = vm::closeNicknameDialog) { Text("취소") } },
    )
}

/** 회원 탈퇴 확인 다이얼로그. 되돌릴 수 없다는 안내 후 [탈퇴하기]를 눌러야만 진행 */
@Composable
private fun WithdrawDialog(ui: PersonalInfoUiState, vm: PersonalInfoViewModel) {
    AlertDialog(
        onDismissRequest = { if (!ui.withdrawing) vm.closeWithdrawDialog() }, // 탈퇴 요청 중에는 바깥을 눌러도 안 닫힘
        title = { Text("정말 탈퇴할까요?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // api-docs "회원 탈퇴": 이메일·닉네임·비밀번호·연령대·성별·관심 카테고리는 바로 지우고, 모든 기기에서 로그아웃.
                // 도착 인증 기록과 포인트는 통계용으로 서버에 남음(사진·좌표는 지움). 그래서 "기록이 모두 사라진다"고 하면 틀림.
                // 탈퇴한 계정으로는 다시 로그인할 수 없으니 사용자 입장에서는 포인트와 기록을 다시 볼 수 없음
                Text("탈퇴하면 계정 정보가 바로 지워지고, 포인트와 활동 기록도 다시 볼 수 없어요. 되돌릴 수 없어요.")
                ui.withdrawError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = vm::withdraw, enabled = !ui.withdrawing) {
                Text(
                    if (ui.withdrawing) "탈퇴 중..." else "탈퇴하기",
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = vm::closeWithdrawDialog, enabled = !ui.withdrawing) { Text("취소") }
        },
    )
}
