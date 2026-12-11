package com.bbolbbol.app.ui.mypage

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

import com.bbolbbol.app.R
import com.bbolbbol.app.ui.title.TitleCode
import com.bbolbbol.app.ui.title.TitleInfo
import com.bbolbbol.app.ui.title.TitleState
import com.bbolbbol.app.ui.title.nextTitleText
import com.bbolbbol.app.ui.title.titleCaption
import com.bbolbbol.app.ui.title.titleInfo

// =====================================================================================
// 마이페이지 "내 칭호" 카드 (20단계). 규칙과 문구는 ui/title/ (MyTitles.kt)
//
//   내 칭호                              받은 칭호 2/4
//     (카)         (궁)         (새)         (임)
//   카페 탐험가   궁궐 지킴이   새벽 산책자   임무 해결사
//     Lv.2         2/5          획득         9/10
//   다음 칭호까지: 사진 임무 1번 더
//
// - 배지: 칭호마다 다른 동그란 그림 (res/drawable/ic_title_*.xml, 발바닥 테마). 받은 칭호 = 원래 색, 못 받았거나 아직 모르는 칭호 = 흑백 + 반투명
// - 배지 아래 둘째 줄: 받았으면 "Lv.2"나 "획득", 못 받았으면 진행 "7/10", 받는 중이면 "확인 중", 요청이 실패했으면 "모름"
// - "받은 칭호 2/4"는 네 칭호를 모두 알 때만 보임 (활동 일지와 코스 진행률이 따로 와서, 한쪽만 온 수를 보였다가 바뀌지 않게)
// - 배지를 누르면 받는 조건과 지금 진행을 알려 주는 작은 창 (TitleInfoDialog)
// - 맨 아래 한 줄: 가장 가까운 다음 칭호 하나 "다음 칭호까지: 카페 2곳 더"
// - 쓰는 값: MyPageUiState.titleLog / titleFailed (마이 탭에 들어올 때마다 활동 일지 전체), courseProgress (연작 퀘스트 카드와 같은 값)
// 서버에 칭호 API는 없음 (명세에 없는 앱 화면 기능). 랭킹 옆 표시는 서버가 필요해서 하지 않음
// =====================================================================================

/** 배지 그림의 지름 (카드 칸) */
private val BADGE_SIZE = 48.dp

/** 못 받은 칭호의 배지 그림 투명도. 흑백으로 바꾼 뒤 이만큼만 보이게 해서 "아직"인 느낌을 줌 */
private const val LOCKED_ALPHA = 0.45f

/** 못 받은 칭호의 배지 그림을 흑백으로 바꾸는 필터 (채도 0). 매번 만들지 않게 한 번만 만들어 둠 */
private val LockedFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/**
 * 칭호마다 쓰는 배지 그림 (res/drawable/). 48x48 동그라미 벡터이고, 앱 발바닥(ui/theme/Paw.kt의 PawPath)을 그림마다 찍어 둠
 *   카페 탐험가 = 발자국 찍힌 커피잔 (ic_title_cafe)
 *   궁궐 지킴이 = 현판에 발자국 찍힌 궁궐 대문 (ic_title_palace)
 *   새벽 산책자 = 해 뜨는 언덕 위 발자국 길 (ic_title_dawn)
 *   임무 해결사 = 발바닥 도장 찍힌 퀘스트 의뢰서 (ic_title_quest)
 * 그림 안에 색이 들어 있어서 Icon(tint) 대신 Image로 그림
 */
@DrawableRes
private fun titleIconRes(code: TitleCode): Int = when (code) {
    TitleCode.CAFE_EXPLORER -> R.drawable.ic_title_cafe
    TitleCode.PALACE_KEEPER -> R.drawable.ic_title_palace
    TitleCode.DAWN_WALKER -> R.drawable.ic_title_dawn
    TitleCode.MISSION_SOLVER -> R.drawable.ic_title_quest
}

/**
 * 배지 줄 아래 한 줄의 글.
 *   활동 일지를 받았으면 다음 칭호 (ui/title/의 nextTitleText), 요청이 실패했으면 실패 안내, 그 밖에는 확인하는 중
 */
internal fun titleCardText(titles: List<TitleState>, loaded: Boolean, failed: Boolean): String = when {
    loaded -> nextTitleText(titles)
    failed -> "칭호를 불러오지 못했어요. 마이 탭에 다시 들어와 주세요"
    else -> "칭호를 확인하는 중…"
}

/**
 * 제목 줄 오른쪽의 "받은 칭호 2/4". 네 칭호를 모두 알 때만 보이고, 하나라도 모르면 null(숨김):
 * 활동 일지와 코스 진행률이 따로 와서, 한쪽만 온 수를 보였다가 바뀌거나 모르는 칭호를 못 받은 것으로 세지 않게
 */
internal fun titleCountText(titles: List<TitleState>): String? =
    if (titles.all { it.count != null }) "받은 칭호 ${titles.count { it.earned }}/${titles.size}" else null

/**
 * 내 칭호 카드.
 *   titles = 칭호 네 개의 상태 (ui/title/의 earnedTitles). 아직 모르는 칭호도 들어 있어서 배지 네 칸은 늘 그림 (받아 오면서 카드 높이가 바뀌지 않음)
 *   loaded = 활동 일지를 받았는지, failed = 그 요청이 실패했는지
 */
@Composable
internal fun TitleCard(titles: List<TitleState>, loaded: Boolean, failed: Boolean) {
    val colors = MaterialTheme.colorScheme
    // 설명 창을 띄운 칭호. null이면 닫힘. 코드만 기억해서, 창이 떠 있는 동안 진행이 바뀌어도 새 값으로 보임
    var opened by remember { mutableStateOf<TitleCode?>(null) }
    MyPageCard {
        Column(Modifier.fillMaxWidth().padding(horizontal = CARD_H_PADDING, vertical = CARD_V_PADDING)) {
            // 제목 줄: 내 칭호 ........ 받은 칭호 2/4
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                OneLineText("내 칭호", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.weight(1f))
                titleCountText(titles)?.let { OneLineText(it, style = MaterialTheme.typography.labelLarge, color = colors.primary) }
            }
            Spacer(Modifier.height(14.dp))
            // 배지 네 칸. 칸마다 같은 폭이라 이름이 원 바로 아래 가운데에 옴
            Row(Modifier.fillMaxWidth()) {
                titles.forEach { title -> TitleBadgeCell(title, onClick = { opened = title.code }, modifier = Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(12.dp))
            // 한 줄로 자르지 않음: 좁은 화면이나 큰 글자 설정에서 "…"으로 잘리지 않고 다음 줄로 넘어가게 (연작 퀘스트 카드와 같음)
            Text(
                titleCardText(titles, loaded, failed),
                style = MaterialTheme.typography.bodyMedium,
                color = when {
                    loaded -> colors.onSurface
                    failed -> colors.error
                    else -> colors.onSurfaceVariant
                },
            )
        }
    }
    opened?.let { code -> titles.firstOrNull { it.code == code } }?.let { title ->
        TitleInfoDialog(title, titleInfo(title), onDismiss = { opened = null })
    }
}

/**
 * 배지: 칭호 그림 하나 (titleIconRes). 카드의 칸(48dp)과 설명 창(64dp)이 같이 씀.
 *   받은 칭호 = 그림 원래 색 그대로
 *   못 받았거나 아직 모르는 칭호(확인 중·모름) = 흑백(LockedFilter) + 반투명(LOCKED_ALPHA)
 * 바로 아래에 칭호 이름이 글자로 있어서 그림은 읽어 주지 않음 (contentDescription = null)
 */
@Composable
private fun TitleBadge(title: TitleState, size: Dp = BADGE_SIZE) {
    val earned = title.earned
    Image(
        painter = painterResource(titleIconRes(title.code)),
        contentDescription = null,
        modifier = Modifier.size(size),
        colorFilter = if (earned) null else LockedFilter, // 못 받았으면 흑백
        alpha = if (earned) 1f else LOCKED_ALPHA, // 못 받았으면 흐리게
    )
}

/** 배지 한 칸: 원 + 칭호 이름 + 둘째 줄(단계나 진행). 칸 전체가 눌리고, 누르면 받는 조건을 보여 줌 */
@Composable
private fun TitleBadgeCell(title: TitleState, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        // 물결은 둥근 네모 안에만 (연작 퀘스트 카드의 도장 칸과 같음)
        modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(onClickLabel = "받는 조건 보기", onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TitleBadge(title)
        Spacer(Modifier.height(6.dp))
        // 이름("카페 탐험가")은 보통 한 줄. 큰 글자 설정처럼 네 칸으로 나눈 폭에 안 들어가면 띄어쓰기에서 두 줄("카페 / 탐험가")로 넘기고,
        // 그래도 넘치면 글자를 줄임. 네 이름의 글자 수와 띄어쓰기 자리가 같아서 줄 수가 칸마다 같음. 끝까지 안 들어가면 "…"
        Text(
            title.name,
            modifier = Modifier.padding(horizontal = 2.dp),
            style = MaterialTheme.typography.labelMedium,
            color = if (title.earned) colors.onSurface else colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 12.sp, stepSize = 0.5.sp),
        )
        Spacer(Modifier.height(2.dp))
        OneLineText(
            titleCaption(title), // "Lv.2" / "획득" / "7/10" / "확인 중" / "모름"
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (title.earned) FontWeight.SemiBold else FontWeight.Normal),
            color = if (title.earned) colors.primary else colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** 배지를 누르면 뜨는 설명 창: 배지, 칭호 이름, 받는 조건, 지금 진행. [확인]이나 창 밖을 누르면 닫힘 */
@Composable
private fun TitleInfoDialog(title: TitleState, info: TitleInfo, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { TitleBadge(title, size = 64.dp) },
        title = { Text(info.title, textAlign = TextAlign.Center) },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(info.condition)
                Text(info.status, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("확인") } },
    )
}