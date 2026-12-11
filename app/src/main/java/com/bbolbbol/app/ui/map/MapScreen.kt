package com.bbolbbol.app.ui.map

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.location.Location
import android.location.LocationManager
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.graphics.PathParser
import androidx.core.location.LocationCompat
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bbolbbol.app.AppIcon
import com.bbolbbol.app.BuildConfig
import com.bbolbbol.app.data.AcceptedQuest
import com.bbolbbol.app.data.ApiException
import com.bbolbbol.app.data.Badge
import com.bbolbbol.app.data.Category
import com.bbolbbol.app.data.CompletionRequest
import com.bbolbbol.app.data.CompletionResponse
import com.bbolbbol.app.data.InterestCourseStore
import com.bbolbbol.app.data.MissionDoneStore
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.PhotoUploadResponse
import com.bbolbbol.app.data.Place
import com.bbolbbol.app.data.PlaceDetail
import com.bbolbbol.app.data.QuestStore
import com.bbolbbol.app.data.RecommendationSection
import com.bbolbbol.app.data.RecommendedPlace
import com.bbolbbol.app.data.apiCall
import com.bbolbbol.app.ui.course.CourseProgress
import com.bbolbbol.app.ui.course.CourseUi
import com.bbolbbol.app.ui.course.PALACE_TOUR
import com.bbolbbol.app.ui.course.acceptCourseNext
import com.bbolbbol.app.ui.course.activeCourses
import com.bbolbbol.app.ui.course.courseCandidate
import com.bbolbbol.app.ui.course.courseUiOf
import com.bbolbbol.app.ui.course.loadCourseProgress
import com.bbolbbol.app.ui.guide.GiveUpDialog
import com.bbolbbol.app.ui.guide.GuideCamera
import com.bbolbbol.app.ui.guide.GuideCameraEffect
import com.bbolbbol.app.ui.guide.GuideLayout
import com.bbolbbol.app.ui.guide.PlaceOpen
import com.bbolbbol.app.ui.guide.QuestGuideCard
import com.bbolbbol.app.ui.guide.guideAfterOpening
import com.bbolbbol.app.ui.guide.guideCameraAfterFit
import com.bbolbbol.app.ui.guide.onlyGuided
import com.bbolbbol.app.ui.guide.resolvePlaceOpen
import com.bbolbbol.app.ui.guide.shouldCloseGuide
import com.bbolbbol.app.ui.guide.withSelected
import com.bbolbbol.app.ui.home.GeoPoint
import com.bbolbbol.app.ui.home.distanceMeters
import com.bbolbbol.app.ui.mission.MissionDialogAction
import com.bbolbbol.app.ui.mission.MissionLabeler
import com.bbolbbol.app.ui.mission.MissionReport
import com.bbolbbol.app.ui.mission.MissionResult
import com.bbolbbol.app.ui.mission.MissionResultDialog
import com.bbolbbol.app.ui.mission.MissionUi
import com.bbolbbol.app.ui.mission.PhotoUpload
import com.bbolbbol.app.ui.mission.judged
import com.bbolbbol.app.ui.mission.missionDeadlineAfter
import com.bbolbbol.app.ui.mission.missionDialogText
import com.bbolbbol.app.ui.mission.missionDone
import com.bbolbbol.app.ui.mission.missionFor
import com.bbolbbol.app.ui.mission.missionPassedPlaces
import com.bbolbbol.app.ui.mission.missionReward
import com.bbolbbol.app.ui.mission.openPoint
import com.bbolbbol.app.ui.mission.parseServerTime
import com.bbolbbol.app.ui.mission.report
import com.bbolbbol.app.ui.mission.seoulNow
import com.bbolbbol.app.ui.mission.seoulToday
import com.bbolbbol.app.ui.mission.uploadPhotoWithMission
import com.bbolbbol.app.ui.mission.earlierBonus
import com.bbolbbol.app.ui.share.ShareCardData
import com.bbolbbol.app.ui.share.ShareCardDialog
import com.bbolbbol.app.ui.share.loadCardPhoto
import com.bbolbbol.app.ui.share.shareCardDate
import com.bbolbbol.app.ui.theme.BbolPastels
import com.bbolbbol.app.ui.theme.CategoryChips
import com.bbolbbol.app.ui.theme.Celebration
import com.bbolbbol.app.ui.theme.FloatingErrorBanner
import com.bbolbbol.app.ui.theme.PawAvatar
import com.bbolbbol.app.ui.theme.PawIcon
import com.bbolbbol.app.ui.theme.PawPath
import com.bbolbbol.app.ui.theme.PlaceIcon
import com.bbolbbol.app.ui.theme.categoryColor
import com.bbolbbol.app.ui.title.doneTitles
import com.bbolbbol.app.ui.title.loadAllCompletions
import com.bbolbbol.app.ui.title.mayGainTitle
import com.bbolbbol.app.ui.title.newTitleLines
import com.bbolbbol.app.ui.title.rememberDoneTitles
import com.bbolbbol.app.ui.title.titlesGainedBy
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.kakao.vectormap.KakaoMap
import com.kakao.vectormap.KakaoMapReadyCallback
import com.kakao.vectormap.LatLng
import com.kakao.vectormap.MapLifeCycleCallback
import com.kakao.vectormap.MapView
import com.kakao.vectormap.camera.CameraAnimation
import com.kakao.vectormap.camera.CameraPosition
import com.kakao.vectormap.camera.CameraUpdateFactory
import com.kakao.vectormap.label.CompetitionType
import com.kakao.vectormap.label.CompetitionUnit
import com.kakao.vectormap.label.LabelLayerOptions
import com.kakao.vectormap.label.LabelOptions
import com.kakao.vectormap.label.LabelStyle
import com.kakao.vectormap.label.LabelStyles
import com.kakao.vectormap.label.LabelTextBuilder
import com.kakao.vectormap.label.OrderingType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import kotlin.coroutines.resume
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.Color as ComposeColor

// 내 위치를 모를 때(위치 권한이 없거나 아직 못 받음) 지도를 처음 열면 보여줄 위치(경복궁)와 첫 장소 검색 기준.
// 지도는 어딘가를 띄워야 해서 남겨 둠. 추천은 이 위치를 쓰지 않음 (내 위치나 지금 보고 있는 지도 한가운데 기준)
private val JONGNO: LatLng = LatLng.from(37.5796, 126.9770)

// 처음 들어올 때, 내 위치·고른 장소로 지도를 옮길 때 찾는 반경(m). 아직 화면 크기를 모를 수 있어서 고정.
// [이 지역 재검색]은 이 값 대신 지금 화면에 보이는 범위로 반경을 계산함 (searchRadiusFor)
private const val SEARCH_RADIUS_M = 2000

// [이 지역 재검색]으로 받을 최대 장소 수(서버 최대 200). 서버는 가까운 순으로 주므로 화면 가운데부터 채워짐
private const val VIEWPORT_SEARCH_SIZE = 200

// 지도를 너무 축소해서 화면 범위로 찾을 수 없을 때 안내. 지도를 다시 움직이면 사라짐
internal const val ZOOM_IN_NOTICE = "지도를 조금 더 확대한 뒤 다시 검색해 주세요."

/** 마지막으로 검색한 자리에서 지도 가운데를 이만큼(m) 넘게 옮기면 [이 지역 재검색]을 보여줌 */
private const val RESEARCH_MOVE_M = 200.0

/** 지도 가운데(center)가 마지막으로 검색한 자리(searched)에서 충분히 멀어져서 [이 지역 재검색]을 보여줄지 */
internal fun needsResearch(searched: GeoPoint, center: GeoPoint): Boolean = distanceMeters(searched, center) > RESEARCH_MOVE_M

/**
 * 방금 끝난 지도 이동(끝난 자리 center)을 "사용자가 검색한 자리를 벗어남"으로 볼지 (MapViewModel.cameraMoved).
 * 의뢰서가 떠 있는 동안(sheetOpen)에 끝난 이동은 자리로 따지지 않음: 그동안은 의뢰서의 덮개가 지도 터치를 막아서 손으로는 지도를 옮길 수 없고(QuestScrollPanel),
 * 끝나는 이동은 앱이 옮긴 것뿐임 (목록에서 연 장소를 한가운데로, 그 핀을 의뢰서 위쪽 틈으로: ScrollPinLift.kt).
 * 따지면 안 되는 까닭: 앱이 연달아 두 번 옮길 때(한가운데로 옮긴 직후 핀을 올림) 첫 이동의 "끝남" 알림이 둘째 이동을 시작한 뒤에 늦게 올 수 있는데,
 * 그때는 "검색한 자리"가 이미 둘째 이동에 맞춰 옮겨져 있어서(cameraLifted) 벗어난 것으로 잘못 보게 됨.
 * 의뢰서를 닫은 뒤의 이동은 옮겨 둔 "검색한 자리"를 기준으로 예전처럼 따짐
 */
internal fun leftSearchedSpot(searched: GeoPoint, center: GeoPoint, sheetOpen: Boolean): Boolean = !sheetOpen && needsResearch(searched, center)

/**
 * 지도 위쪽 줄(카테고리 버튼, [이 지역 재검색], 안내)의 바깥 여백. 그 줄의 높이(GuideLayout.top)에는 위아래 여백이 들어 있어서,
 * 줄의 내용이 끝나는 자리 = 높이 − 이 여백. 의뢰서가 뜰 때 핀을 올려 둘 틈의 위 끝을 구할 때 씀 (MapScreen의 centerLifting, ScrollPinLift.kt).
 * 카테고리 버튼은 누르는 영역(48dp)이 보이는 버튼(36dp)보다 위아래로 6dp씩 커서, 버튼만 떠 있을 때 이 자리는 보이는 버튼보다 6dp 아래임
 */
private val MAP_TOP_PADDING = 12.dp

/** 지도 위쪽 줄 안에서 위아래로 놓인 것들(카테고리 버튼, [이 지역 재검색], 안내) 사이의 간격 */
private val MAP_TOP_SPACING = 8.dp

/**
 * 지금 떠 있는 의뢰서가 나타나기 시작하며 알려 준 것 (QuestScrollPanel의 onAppear): 어느 장소의 의뢰서인지와, 다 펼쳐진 윗막대의 위 끝(px, 지도 화면의 위 끝 기준).
 * MapScreen이 이것으로 지도를 옮겨 그 장소의 핀을 의뢰서 위쪽 틈에 보이게 함 (ScrollPinLift.kt)
 */
private class ScrollAppeared(val placeId: Long, val rodTop: Float)

data class MapUiState(
    val places: List<Place> = emptyList(),
    val loading: Boolean = false,
    // [이 지역 재검색]을 보여줌. 지도를 손으로 옮겨서 검색한 자리를 벗어나면 true, 그 자리에서 다시 검색에 성공하면 false
    val showResearch: Boolean = false,
    val researchNotice: String? = null, // [이 지역 재검색]을 눌렀지만 찾지 않은 이유(너무 축소함). 지도를 움직이면 비움
    val error: String? = null,
    // 장소 목록(GET /places)을 못 받았을 때의 문구(apiCall이 정해 줌: "인터넷 연결을 확인해 주세요." 등).
    // null이 아니면 [다시 시도]가 있는 안내 카드(MapNoticeCard)를 띄움.
    // 상세 열기 실패 같은 다른 오류는 그대로 error(위쪽 빨간 알림)에 둠
    val placesError: String? = null,
    // 장소 검색에 한 번이라도 성공했는지. 첫 응답이 오기 전에 "퀘스트가 없어요"가 잠깐 보이지 않게 함
    val searched: Boolean = false,
    val selected: Place? = null, // 마커를 눌러 고른 장소. null이 아니면 바텀시트를 띄움
    val detail: PlaceDetail? = null, // selected의 상세. 불러오는 중이거나 실패했으면 null
    val detailError: String? = null,
    val moveTo: Place? = null, // 지도를 이 장소로 옮겨야 함(랭킹에서 장소를 골랐을 때). 옮기고 나면 null
    val checkingIn: Boolean = false, // 도착 인증 요청 중
    val checkIn: CompletionResponse? = null, // 이 시트에서 방금 성공한 도착 인증
    val celebrate: Boolean = false, // 방금 인증에 성공해서 축하 창(폭죽)을 띄움. 닫으면 false
    val checkInError: String? = null,
    // 사진을 올릴 수 있는 인증의 completionId(오늘 이 장소에서 한 인증 중 아직 사진이 없는 것). 없으면 null.
    // 방금 인증했으면 그 인증이고, 이미 인증해 둔 장소를 열었으면 활동 일지에서 찾음 (앱을 껐다 켜도 올릴 수 있게)
    val photoFor: Long? = null,
    val uploadingPhoto: Boolean = false,
    val photo: PhotoUploadResponse? = null, // 이 시트에서 방금 올린 사진
    val photoError: String? = null,
    // 올리려 했더니 이 인증에 사진이 이미 올라가 있었음(COMPLETION4091): 앞서 올린 것이 서버에는 닿았는데 응답만 못 받았거나, 다른 기기에서 올림.
    // 사진은 올린 것으로 보지만(목표 줄 체크, photoDone) 그때 받은 보너스는 몰라서 임무 칸과 "임무 완료" 도장은 보이지 않음
    val photoAlready: Boolean = false,
    // 다시 연 장소의 오늘 인증이 받은 점수(활동 일지 earnedPoint, 받은 보너스 포함). 다 끝난 의뢰서의 받은 점수 칸에 씀 (QuestScroll.kt earnedSummary)
    val todayEarned: Int? = null,
    // 오늘 인증해 둔 장소를 열었을 때, 그 인증의 기록(활동 일지의 사진·점수 → 포인트 내역의 받은 보너스)을 다 찾아봤는지 (MapViewModel.findPhotoTarget).
    // 찾음·못 찾음·요청 실패 모두 "끝남"(true). 두루마리는 이것까지 기다렸다가 뜸 (scrollReady): 그 결과로 받은 점수 칸이나 [사진 올리기]가 생겨서,
    // 종이를 펼친 뒤에 오면 종이가 늦게 늘어남. 시트를 닫거나 다른 장소를 열면 false로 (withoutSheet)
    val todayLookupDone: Boolean = false,
    val categories: List<Category> = emptyList(), // 지도 위 카테고리 버튼. 못 받았으면 버튼 없이 전체를 보여줌
    val category: String? = null, // 마커를 보여줄 카테고리 코드. null = 전체
    val showRecommended: Boolean = false, // 추천 장소 목록 시트를 띄움
    val recommended: List<RecommendationSection>? = null, // 추천 구역. 불러오는 중이거나 실패했으면 null
    val recommendedError: String? = null,
    // 길잡이 카드를 보여주는 장소(진행 중인 퀘스트)의 id. null이면 길잡이 없이 진행 중 띠를 보여줌 (ui/guide/)
    val guiding: Long? = null,
    val guideCamera: GuideCamera = GuideCamera.DONE, // 길잡이를 연 뒤 지도를 맞췄는지
    // 목록(홈·지도의 추천, 랭킹, 파티의 [지도에서 보기], 진행 중 [도착 완료])에서 연 장소의 id. 상세 시트가 떠 있는 동안 지도에 이 핀만 그림.
    // 시트를 닫거나 지도에서 다른 핀을 누르면 비움(withoutSheet)
    val focus: Long? = null,
    // 의뢰서에 붙는 장소 한줄평: 한줄평 띠, 인증 뒤 [한줄평 남기기]와 그 쓰기 시트 (QuestReview.kt). 시트를 닫거나 다른 장소를 열면 비움(withoutSheet)
    val review: QuestReviewUi = QuestReviewUi(),
    // 의뢰서에 붙는 장소 임무: 오늘의 임무, 임무 보너스 마감, 찍은 사진의 판정과 결과 창 (ui/mission/QuestMission.kt). 시트를 닫거나 다른 장소를 열면 비움(withoutSheet)
    val mission: MissionUi = MissionUi(),
    // 의뢰서에 붙는 연작 퀘스트 띠 "궁궐 순례 2/5 · 다음: 창경궁 ›" (ui/course/, QuestCourseStrip.kt). 코스 장소(다섯 궁, 내 관심사 코스의 장소)의 의뢰서에만 있음.
    // 시트를 닫거나 다른 장소를 열면 비움(withoutSheet)
    val course: CourseUi = CourseUi(),
    // 이 시트에서 방금 한 도착 인증으로 새로 받은 칭호의 이름 ("카페 탐험가 Lv.1"). 축하 창에 "새 칭호: …" 한 줄로 보임 (ui/title/의 newTitleLines).
    //   null    = 칭호를 받을 수 없는 인증 (또는 인증 전) → 축하 창에 줄이 없음
    //   빈 목록 = 칭호를 받을 수도 있는 인증: 축하 창이 뜰 때부터 줄 자리를 잡아 둠. 인증한 뒤 활동 일지를 받아 견주므로 이름은 조금 뒤에 채워지고,
    //            새 칭호가 없으면 빈 자리로 남음 (늦게 온 줄이 아래의 키워드 칩과 버튼을 밀어 내지 않게)
    // 시트를 닫거나 다른 장소를 열면 비움(withoutSheet)
    val newTitles: List<String>? = null,
) {
    /** 바텀시트를 닫거나 다른 장소를 열 때 시트에 쓰는 값을 모두 비움. 길잡이(guiding)는 그대로 둬서 시트를 닫으면 길잡이로 돌아옴 */
    fun withoutSheet() = copy(
        selected = null, detail = null, detailError = null,
        checkingIn = false, checkIn = null, celebrate = false, checkInError = null,
        photoFor = null, uploadingPhoto = false, photo = null, photoError = null, photoAlready = false, todayEarned = null, todayLookupDone = false,
        focus = null,
        review = review.cleared(), // 띠와 쓰기 시트를 비움. 받아 둔 키워드 목록만 남김
        mission = MissionUi(), // 임무, 마감, 판정 결과 창을 비움. 하던 판정은 MapViewModel.dropMissionPhoto가 그만둠
        course = CourseUi(), // 연작 퀘스트 띠를 비움. 받던 진행률은 detailJob과 같이 취소됨
        newTitles = null, // 축하 창의 "새 칭호" 줄을 비움. 받던 활동 일지의 늦은 응답은 인증 id로 걸러 냄 (loadNewTitles)
    )

    /** 장소 상세를 열 때: 길잡이 장소가 아닌 다른 장소를 열면 길잡이를 닫음 (guideAfterOpening) */
    fun closingGuideUnless(placeId: Long) =
        if (guideAfterOpening(guiding, placeId) == guiding) this else copy(guiding = null, guideCamera = GuideCamera.DONE)

    /** 이 인증에 사진이 올라가 있는지: 이 시트에서 방금 올렸거나, 올리려 했더니 이미 올라가 있었음. 의뢰서의 둘째 목표 줄을 체크함 */
    val photoDone: Boolean get() = photo != null || photoAlready
}

/**
 * 두루마리(QuestScroll.kt의 QuestScrollPanel)를 띄워도 되는지 = 의뢰서의 다 펼쳐진 높이가 정해졌는지.
 * 종이는 다 펼쳐진 높이를 재서 펼치므로, 높이를 바꾸는 응답을 다 받은 뒤에 띄워야 펼친 뒤에 종이가 늘어나지 않음.
 *   상세를 못 받음 (detailError)        바로 띄움 (오류 글만 보임)
 *   상세를 아직 못 받음                 기다림
 *   오늘 인증해 둔 곳을 다시 엶           그 인증의 기록 찾기(findPhotoTarget: 활동 일지 → 포인트 내역)가 끝날 때까지 기다림 (todayLookupDone).
 *                                     찾은 결과로 받은 점수 칸이나 [사진 올리기]와 안내 글이 생김
 *   그 밖                              상세만 받으면 띄움: 인증 안 한 곳은 찾을 기록이 없고,
 *                                     이 시트에서 방금 인증한 곳(checkIn)은 이미 떠 있는 시트라 다시 기다리게 하지 않음
 * 기다리는 요청이 끝나지 않아도 QuestScrollPanel이 1.5초(PANEL_WAIT_MS) 뒤에는 그냥 띄움
 */
internal fun MapUiState.scrollReady(): Boolean {
    val detail = detail
    return when {
        detailError != null -> true
        detail == null -> false
        detail.isCompleted && checkIn == null -> todayLookupDone
        else -> true
    }
}

/** 방금 한 도착 인증으로 새 칭호를 받았는지 견줄 값 (MapViewModel.titleCheckFor → loadNewTitles): 인증 id와 인증 전·후의 궁궐 순례 진행률 */
private class TitleCheck(val completionId: Long, val courseBefore: CourseProgress?, val courseAfter: CourseProgress?)

class MapViewModel : ViewModel() {
    private val _ui = MutableStateFlow(MapUiState())
    val ui = _ui.asStateFlow()
    private var loadJob: Job? = null
    private var detailJob: Job? = null
    private var recommendJob: Job? = null

    // 의뢰서의 장소 한줄평(한줄평 띠, [한줄평 남기기] 쓰기 시트)의 서버 요청을 맡음 (QuestReview.kt).
    // 띠 요청도 detailJob처럼 한 번에 하나만: 다른 장소를 열면 앞 요청을 취소함
    internal val reviewActions = QuestReviewController(_ui, viewModelScope)

    // 장소 임무 (ui/mission/): 찍은 사진을 휴대폰에서 판정하고, 결과 창에서 올리기로 하면 임무 결과와 함께 올림 (photoTaken, uploadJudged)
    private val missionLabeler = MissionLabeler()
    private var judgeJob: Job? = null // 사진 판정. 시트를 닫거나 다른 장소를 열면 취소해서 결과를 버림
    // 판정을 마치고 결과 창이 떠 있는 동안 들고 있는 사진(줄인 JPEG). 큰 바이트 배열이라 화면 상태(MapUiState)에는 넣지 않음
    private var judgedPhoto: JudgedPhoto? = null

    // 다른 탭에 갔다 오면 지도 화면이 새로 만들어지므로, 돌아왔을 때 이어서 보여줄 것을 여기에 남겨 둠
    var lastCamera: CameraPosition? = null // 마지막으로 보던 자리와 확대 정도
    var lastLocation: Location? = null // 마지막으로 받은 내 위치
    var cameraPlaced = false // 지도를 내 위치나 고른 장소로 한 번이라도 옮겼는지. 옮긴 뒤로는 보던 자리를 그대로 둠
    private var searchedAt: GeoPoint? = null // 마지막으로 장소를 검색한 자리. [이 지역 재검색]을 보여줄지 정할 때 씀
    // 마지막으로 검색한 뒤 처음 본 확대 정도. 확대·축소만 해도 [이 지역 재검색]을 보여주려고 씀 (null = 검색 뒤 아직 지도 이동 없음)
    private var searchedZoom: Int? = null
    private var missionDoneJob: Job? = null // 오늘 활동 일지에서 "사진 임무까지 해낸 장소"를 받는 요청 (loadMissionDone)
    // [도착 완료]를 보냈는데 응답을 못 받은 장소 (CheckInRecovery.kt의 unansweredAfter). 그 뒤에 서버가 "오늘은 이미 인증함"이라고 하면,
    // 이 장소일 때만 그 인증을 방금 한 것으로 되살림 (표시가 없으면 다른 기기가 한 인증일 수 있음). 성공하거나 되살리면 지우고, 의뢰서를 새로 열 때도 지움
    private var unansweredCheckIn: Long? = null

    init {
        loadPlaces(JONGNO.latitude, JONGNO.longitude)
        loadCategories()
    }

    /**
     * 지도 위 카테고리 버튼 목록(GET /place-categories)을 받음. 못 받으면 버튼 줄 없이 전체를 보여줌.
     * 앱을 켤 때 부르고, 그때 서버가 안 돼서 못 받았으면 장소 검색이 성공할 때(서버가 다시 됨) 한 번 더 부름 (loadPlaces)
     */
    private fun loadCategories() {
        viewModelScope.launch {
            apiCall { Network.api.placeCategories() }.onSuccess { data -> _ui.update { it.copy(categories = data.categories) } }
        }
    }

    // 마지막으로 보낸 장소 검색(자리·화면 범위·확대 정도 그대로). 안내 카드의 [다시 시도]가 같은 조건으로 다시 보낼 때 씀
    private var lastSearch: (() -> Unit)? = null

    /** 안내 카드의 [다시 시도]를 누르면 부름. 마지막으로 보낸 검색을 같은 조건으로 다시 보냄 */
    fun retryPlaces() {
        lastSearch?.invoke()
    }

    /** 지도 위 카테고리 버튼을 누르면 부름. null = 전체 */
    fun selectCategory(code: String?) = _ui.update { it.copy(category = code) }

    /**
     * 지도 화면에 들어올 때마다 부름: 오늘 활동 일지를 받아, 사진 임무까지 해낸 장소 목록을 서버 기준으로 바꿔 끼움
     * (data/MissionDoneStore.kt → 그 장소의 회색 핀에 보라 점, MapPin.kt).
     * 매번 다시 받는 까닭: 다른 기기에서 한 것, 날짜가 바뀐 것, 로그아웃 뒤 다른 계정으로 들어온 것을 따라잡으려고.
     * 이 앱에서 방금 올린 임무 사진은 저장소가 따로 들고 있어서, 늦게 온 응답이 그 점을 지우지 않음.
     * 앞 요청이 아직 안 끝났으면 또 보내지 않고, 못 받으면 전에 받은 목록을 그대로 둠
     */
    fun loadMissionDone() {
        if (missionDoneJob?.isActive == true) return
        missionDoneJob = viewModelScope.launch {
            val today = seoulToday() // 서버의 "오늘"과 같게 한국 시간
            apiCall { Network.api.myCompletions(from = today.toString(), to = today.toString()) }
                .onSuccess { log -> MissionDoneStore.replaceServer(today, missionPassedPlaces(log.completions)) }
        }
    }

    /**
     * (lat, lng) 주변 장소를 불러옴. 처음 들어올 때, 내 위치·고른 장소로 지도를 옮길 때, [이 지역 재검색]을 누를 때 부름.
     * 성공하면 [이 지역 재검색]을 숨기고, 실패하면 다시 누를 수 있게 그대로 둠.
     *
     * area를 넘기면([이 지역 재검색]) 그 화면 범위를 덮는 반경으로 찾고, 화면 안 장소만 남김.
     * 너무 축소해서 반경이 서버 최대를 넘으면 찾지 않고 확대해 달라고 안내함.
     * zoom: 검색할 때의 확대 정도. 모르면 null이고, 검색 뒤 처음 끝난 지도 이동의 확대 정도를 씀
     */
    internal fun loadPlaces(lat: Double, lng: Double, area: VisibleArea? = null, zoom: Int? = null) {
        val center = GeoPoint(lat, lng)
        val radius = if (area == null) SEARCH_RADIUS_M else searchRadiusFor(center, area) ?: run {
            _ui.update { it.copy(researchNotice = ZOOM_IN_NOTICE) }
            return
        }
        loadJob?.cancel() // 먼저 보낸 요청이 늦게 도착해서 새 결과를 덮어쓰지 않게
        searchedAt = center
        searchedZoom = zoom
        lastSearch = { loadPlaces(lat, lng, area, zoom) } // 실패하면 [다시 시도]가 같은 조건으로 다시 보냄
        // 다시 찾기 시작하면 앞의 실패 안내 카드(placesError)는 지움
        _ui.update { it.copy(loading = true, error = null, researchNotice = null, placesError = null) }
        loadJob = viewModelScope.launch {
            apiCall { Network.api.places(lat, lng, radius, size = if (area == null) null else VIEWPORT_SEARCH_SIZE) }
                .onSuccess { data ->
                    // 원은 화면 사각형보다 넓으므로 화면 밖(원의 가장자리) 장소는 뺌
                    val places = if (area == null) data.places else data.places.filter { area.contains(GeoPoint(it.lat, it.lng)) }
                    _ui.update { it.copy(places = places, showResearch = false, searched = true) }
                    // 처음에 서버가 안 돼서 카테고리를 못 받았으면, 서버가 돌아온 지금 다시 받음 ([다시 시도]·[이 지역 재검색] 모두)
                    if (_ui.value.categories.isEmpty()) loadCategories()
                }
                // 실패 문구는 apiCall이 정해 줌. 위쪽 빨간 알림 대신 [다시 시도]가 있는 안내 카드로 보여줌 (mapNotice)
                .onFailure { e -> _ui.update { it.copy(placesError = e.message ?: "잠시 후 다시 시도해 주세요.") } }
            _ui.update { it.copy(loading = false) }
        }
    }

    /**
     * 지도 이동이 끝날 때마다 부름. 검색한 자리에서 충분히 벗어났거나, 검색한 뒤로 확대·축소했으면 [이 지역 재검색]을 보여줌.
     * 검색할 때의 확대 정도를 모르면(처음 들어올 때, 내 위치로 옮길 때) 검색 뒤 처음 끝난 이동의 확대 정도를 기준으로 삼음.
     * 의뢰서가 떠 있는 동안 끝난 이동은 벗어났는지를 따지지 않음 (앱이 옮긴 것뿐임: leftSearchedSpot). 확대 정도는 그때도 봄
     */
    fun cameraMoved(lat: Double, lng: Double, zoom: Int) {
        _ui.update { if (it.researchNotice == null) it else it.copy(researchNotice = null) }
        val searched = searchedAt ?: return
        val zoomChanged = searchedZoom?.let { it != zoom } ?: run { searchedZoom = zoom; false }
        val left = leftSearchedSpot(searched, GeoPoint(lat, lng), sheetOpen = _ui.value.selected != null)
        if (zoomChanged || left) _ui.update { it.copy(showResearch = true) }
    }

    /**
     * 의뢰서가 뜰 때 그 장소의 핀이 의뢰서 위쪽 틈에 보이게 지도를 옮기기 직전에 부름 (ScrollPinLift.kt). (latDelta, lngDelta) = 지도 한가운데가 옮겨 갈 위경도 차이.
     * 이 이동을 사용자가 지도를 옮긴 것으로 치지 않게 "마지막으로 검색한 자리"를 지도와 같이 옮겨 둠:
     * 검색한 자리에서 벗어난 거리가 옮기기 전과 같아서, 의뢰서를 닫은 뒤 지도를 조금만 움직여도 [이 지역 재검색]이 뜨는 일이 없음 (이미 떠 있었으면 그대로 있음).
     * 이 이동이 끝날 때의 cameraMoved는 의뢰서가 떠 있는 동안이라 자리를 따지지 않음 (leftSearchedSpot).
     * 확대 정도는 바꾸지 않는 이동이라 searchedZoom은 그대로 둠. 장소를 다시 불러오지도 않음 (조금 옮기는 것이고, 의뢰서가 떠 있는 동안 고른 핀은 늘 그려짐)
     */
    fun cameraLifted(latDelta: Double, lngDelta: Double) {
        searchedAt = searchedAt?.shifted(latDelta, lngDelta)
    }

    /** 마커를 누르면 부름. 바텀시트를 바로 띄우고 상세를 불러옴 */
    fun selectPlace(place: Place) {
        detailJob?.cancel() // 먼저 누른 장소의 응답이 늦게 도착해서 지금 장소를 덮어쓰지 않게
        dropMissionPhoto()
        unansweredCheckIn = null // 새로 받는 상세가 오늘 인증됐는지 알려 주므로 "응답을 못 받은 [도착 완료]" 표시는 지움
        _ui.update { it.withoutSheet().closingGuideUnless(place.placeId).copy(selected = place) }
        reviewActions.open(place.placeId) // 한줄평 띠는 상세와 따로 받음 (상세 표시를 기다리게 하지 않음)
        detailJob = viewModelScope.launch {
            apiCall { Network.api.place(place.placeId) }
                .onSuccess { data ->
                    _ui.update { it.copy(detail = data, mission = it.mission.copy(current = todayMission(data)), course = courseSlot(data)) }
                    launch { loadCourse(data) } // 연작 퀘스트 띠는 아래 일(사진 올릴 인증 찾기)을 기다리게 하지 않고 따로 받음
                    findPhotoTarget(data)
                }
                .onFailure { e ->
                    val message = detailFailure(place.placeId, e) // update { } 밖에서 한 번만 부름 (진행 중에서 빼는 일이 들어 있음)
                    _ui.update { it.copy(detailError = message) }
                }
        }
    }

    /** 이 장소의 오늘 임무 (ui/mission/PlaceMission.kt). 장소 상세를 받을 때 정해 두고 시트가 떠 있는 동안 그대로 씀. 날짜는 서버의 "오늘"과 같게 한국 시간 */
    private fun todayMission(detail: PlaceDetail) = missionFor(detail.category, detail.placeId, seoulToday())

    /**
     * 장소 상세를 받을 때 연작 퀘스트 띠의 자리를 잡아 둠 (ui/course/): 코스 장소면 그 코스, 아니면 띠 없음.
     *   - 코스 = 지금 돌 수 있는 코스 (activeCourses): 궁궐 순례와, 마이페이지에서 만들어 휴대폰에 저장해 둔 내 관심사 코스("카페 탐방" 등)
     *   - 코스 장소 = 저장해 둔 장소 id가 같거나, 이름과 자리가 같은 곳 (courseCandidate)
     *   - 한 장소가 두 코스에 들면 관심사 순서가 앞선 코스의 띠 하나만
     * 상세와 같은 순간에 넣어야 의뢰서가 처음 그려질 때부터 띠 높이가 들어가 있어서, 펼쳐지는 중에 종이 높이가 바뀌지 않음
     */
    private fun courseSlot(detail: PlaceDetail) = CourseUi(
        courseCandidate(detail.name, detail.lat, detail.lng, courses = activeCourses(InterestCourseStore.saved.value), placeId = detail.placeId),
    )

    /**
     * 연작 퀘스트 띠의 진행률을 한 번 받음 (GET /places 한 번, 캐시 없음). 코스 장소가 아니면 아무것도 안 함.
     * detailJob 안에서 부름 → 시트를 닫거나 다른 장소를 열면 같이 취소되고, 늦은 응답은 장소 id로 한 번 더 걸러 냄.
     * 못 받았거나, 연 장소가 코스에서 찾은 장소가 아니면(이름만 같은 다른 곳) 띠를 치움.
     * 받는 사이에 이 장소의 도착 인증이 끝났으면(상세의 visitedBefore) 받은 값을 인증한 것으로 맞춤 (courseUiOf)
     */
    private suspend fun loadCourse(detail: PlaceDetail) {
        val course = _ui.value.course.course ?: return
        val progress = loadCourseProgress(course).getOrNull()
        _ui.update {
            val open = it.detail
            if (open == null || open.placeId != detail.placeId) it
            else it.copy(course = if (progress == null) CourseUi() else courseUiOf(course, progress, open.placeId, visited = open.visitedBefore))
        }
    }

    /** 시트를 닫거나 다른 장소를 열 때: 하던 사진 판정을 그만두고 결과 창에 걸어 둔 사진을 버림. 상태(MapUiState.mission)는 withoutSheet()가 비움 */
    private fun dropMissionPhoto() {
        judgeJob?.cancel()
        judgedPhoto = null
    }

    /**
     * 장소 상세를 못 불러왔을 때 보여줄 문구.
     * 진행 중인 퀘스트의 장소가 서버에서 없어졌으면(questPlaceGone: 행사 기간이 끝남 등) 진행 중에서 빼고 그 안내를,
     * 그 밖의 실패(인터넷 끊김, 서버 오류)면 아무것도 빼지 않고 받은 문구를 그대로 돌려줌.
     * 진행 중에서 빼는 일을 하므로 _ui.update { } 안에서 부르지 않음 (update는 겹치면 다시 돌 수 있어서, 두 번째에는 이미 빠져 있어 문구가 달라짐)
     */
    private fun detailFailure(placeId: Long, e: Throwable): String? {
        if (!questPlaceGone(e, placeId, QuestStore.accepted.value.map { it.placeId })) return e.message
        QuestStore.remove(placeId)
        return QUEST_GONE_MESSAGE
    }

    /**
     * 오늘 이미 인증한 장소면, 그 인증에 아직 사진이 없는지 활동 일지에서 찾아서 [사진 올리기]를 보여줌.
     * 찾지 못하거나 요청이 실패하면 버튼만 안 보임.
     * 그 인증의 임무 보너스 마감(인증 시각 + 1시간)도 같이 둠. 사진을 올릴 인증이 없으면 마감도 없음(null)
     * 끝나면(찾음, 못 찾음, 요청 실패 모두. 사진이 올라가 있으면 포인트 내역까지 받은 뒤) todayLookupDone을 켬 → 두루마리가 그때 뜸 (scrollReady).
     * 시트를 닫거나 다른 장소를 열어 detailJob이 취소되면 켜지 않고 끝남 (그때는 withoutSheet가 값을 비워 둠)
     */
    private suspend fun findPhotoTarget(detail: PlaceDetail) {
        if (!detail.isCompleted) return
        QuestStore.remove(detail.placeId) // 다른 기기에서 완료했을 수도 있음. 오늘 인증한 곳은 진행 중에서 뺌
        val today = seoulToday() // 서버의 "오늘"은 한국 시간 기준
        apiCall { Network.api.myCompletions(from = today.toString(), to = today.toString()) }.onSuccess { log ->
            // 받은 김에 오늘 사진 임무까지 해낸 장소 목록도 이 일지로 바꿔 끼움 (지도 핀의 보라 점. 다른 기기에서 한 것도 여기서 따라잡음)
            MissionDoneStore.replaceServer(today, missionPassedPlaces(log.completions))
            val todays = log.completions.firstOrNull { it.placeId == detail.placeId }
            val target = todays?.takeIf { it.photoUrl == null }
            // 사진이 이미 올라가 있으면 올린 것으로 봄 (목표 줄 체크, [사진 올리기] 없음)
            val uploaded = todays != null && todays.photoUrl != null
            _ui.update {
                it.copy(
                    photoFor = target?.completionId, photoAlready = uploaded, todayEarned = todays?.earnedPoint,
                    mission = it.mission.copy(deadline = missionDeadlineAfter(target?.completedAt)),
                )
            }
            // 그 인증의 임무 결과(활동 일지, 서버 19)와 받은 사진 보너스(포인트 내역)를 찾음 → 다시 열어도 "임무 완료" 도장과 받은 점수 칸(목표 줄의 점수)이 그대로 보임.
            // 포인트 내역을 못 받으면 활동 일지만으로 정함. 옛 서버에서 둘 다 없으면 도장 없이 둠
            if (todays != null && uploaded) {
                val histories = apiCall { Network.api.pointHistories(size = 50) }.getOrNull()?.histories
                val earlier = earlierBonus(todays, histories)
                _ui.update { if (it.detail?.placeId == detail.placeId) it.copy(mission = it.mission.copy(earlier = earlier)) else it }
                // "임무 완료" 도장이 찍히는 인증이면 핀에도 보라 점 (옛 서버는 활동 일지에 임무 칸이 없어서 포인트 내역으로만 앎)
                if (earlier.passed) MissionDoneStore.add(today, detail.placeId)
            }
        }
        // 찾기가 끝남: 의뢰서의 높이를 바꿀 응답을 다 받았으니 두루마리를 띄워도 됨. 그 사이 다른 장소의 시트가 됐으면 건드리지 않음
        _ui.update { if (it.detail?.placeId == detail.placeId) it.copy(todayLookupDone = true) else it }
    }

    /**
     * 랭킹에서 고른 장소를 엶. 지금 지도에 없는 장소일 수 있어서,
     * 상세를 먼저 불러온 다음 시트를 띄우고 지도를 그 장소로 옮기게 함.
     * moveCamera = false면 지도를 옮기지 않음 (길잡이 카드의 [자세히 보기]·[도착 완료]: 길잡이가 맞춰 둔 화면을 그대로 둠).
     * checkInWith = 진행 중 띠나 홈의 [도착 완료]를 눌러 연 것이면 지금 위치를 받는 함수. 장소를 열자마자 도착 인증까지 함
     */
    fun openPlace(placeId: Long, moveCamera: Boolean = true, checkInWith: (suspend () -> Location?)? = null) {
        detailJob?.cancel()
        dropMissionPhoto()
        unansweredCheckIn = null // selectPlace와 같음
        // 지도를 그 장소로 옮기며 여는 것(목록에서 고름)이면 그 핀만 보이게. 길잡이 카드에서 연 것은 길잡이 핀 거르기를 그대로 씀
        _ui.update { it.withoutSheet().closingGuideUnless(placeId).copy(focus = if (moveCamera) placeId else null) }
        reviewActions.open(placeId) // 한줄평 띠는 상세와 따로 받음
        detailJob = viewModelScope.launch {
            apiCall { Network.api.place(placeId) }
                .onSuccess { detail ->
                    val place = Place(
                        placeId = detail.placeId,
                        name = detail.name,
                        lat = detail.lat,
                        lng = detail.lng,
                        isHot = detail.isHot,
                        isCompleted = detail.isCompleted,
                        category = detail.category,
                    )
                    _ui.update {
                        it.copy(
                            selected = place, detail = detail, moveTo = if (moveCamera) place else it.moveTo,
                            mission = it.mission.copy(current = todayMission(detail)),
                            course = courseSlot(detail),
                        )
                    }
                    launch { loadCourse(detail) } // 연작 퀘스트 띠 (selectPlace와 같음)
                    if (checkInWith != null && !detail.isCompleted) checkIn(placeId, checkInWith)
                    findPhotoTarget(detail)
                }
                .onFailure { e ->
                    val message = detailFailure(placeId, e) // update { } 밖에서 한 번만 부름 (진행 중에서 빼는 일이 들어 있음)
                    // 시트가 뜨지 않으니 focus도 비움. 남겨 두면 닫을 시트가 없어서 지도에 그 장소 핀만(= 핀이 하나도 안) 보이는 채로 남음
                    _ui.update { it.copy(error = message, focus = null) }
                }
        }
    }

    /** [추천 퀘스트]를 누르면 부름. 시트를 바로 띄우고, (lat, lng)에서 가까운 순으로 추천 장소를 불러옴 */
    fun loadRecommended(lat: Double, lng: Double) {
        recommendJob?.cancel() // 먼저 보낸 요청이 늦게 도착해서 새 결과를 덮어쓰지 않게
        _ui.update { it.copy(showRecommended = true, recommended = null, recommendedError = null) }
        recommendJob = viewModelScope.launch {
            apiCall { Network.api.recommendedPlaces(lat, lng) }
                .onSuccess { data -> _ui.update { it.copy(recommended = data.sections) } }
                .onFailure { e -> _ui.update { it.copy(recommendedError = e.message) } }
        }
    }

    fun closeRecommended() = _ui.update { it.copy(showRecommended = false) }

    /** 지도를 moveTo로 옮긴 뒤 부름 */
    fun moved() = _ui.update { it.copy(moveTo = null) }

    fun closePlace() {
        detailJob?.cancel()
        dropMissionPhoto()
        reviewActions.close()
        _ui.update { it.withoutSheet() }
    }

    /**
     * 진행 중인 퀘스트의 길잡이 카드를 띄움 (홈의 진행 중인 퀘스트 줄, 퀘스트 뽑기의 [퀘스트 수락], 지도의 진행 중 띠).
     * 떠 있던 시트는 닫음. 서버 요청은 없고, 지도는 화면이 내 위치와 장소에 맞춤 (GuideCameraEffect)
     */
    fun openGuide(placeId: Long) {
        detailJob?.cancel()
        dropMissionPhoto()
        reviewActions.close()
        _ui.update { it.withoutSheet().copy(showRecommended = false, guiding = placeId, guideCamera = GuideCamera.PENDING) }
    }

    /** 길잡이의 [닫기], 또는 길잡이 장소가 진행 중인 퀘스트에서 빠졌을 때. 진행 중 띠로 돌아감 */
    fun closeGuide() = _ui.update { it.copy(guiding = null, guideCamera = GuideCamera.DONE) }

    /** 길잡이 지도를 맞춘 뒤 부름. 내 위치를 몰라 장소로만 옮겼으면(withLocation = false) 위치를 알게 될 때 한 번 더 맞춤 */
    fun guideFitted(withLocation: Boolean) =
        _ui.update { if (it.guiding == null) it else it.copy(guideCamera = guideCameraAfterFit(withLocation)) }

    /**
     * [도착 완료]를 누르면 부름. freshLocation으로 누른 시점의 위치를 받아 서버에 보냄.
     * 반경 안인지는 서버가 다시 확인함 (화면의 버튼 활성화는 안내용)
     */
    fun checkIn(placeId: Long, freshLocation: suspend () -> Location?) {
        _ui.update { it.copy(checkingIn = true, checkInError = null) }
        reviewActions.loadTags() // 축하 창의 빠른 키워드(QuestReviewQuickPick.kt)에 쓸 목록을 인증하는 동안 미리 받음. 받아 뒀으면 아무것도 안 함
        viewModelScope.launch {
            val location = freshLocation()
            val answer = if (location == null) {
                Result.failure(Exception("지금 위치를 찾지 못했어요. 잠시 후 다시 시도해 주세요."))
            } else {
                val body = CompletionRequest(
                    lat = location.latitude,
                    lng = location.longitude,
                    accuracy = location.accuracy.toDouble(),
                    isMockLocation = LocationCompat.isMock(location),
                )
                apiCall { Network.api.complete(placeId, body) }
            }
            // 서버가 "오늘은 이미 인증함"(COMPLETION409)이라고 했고, 앞서 이 장소로 보낸 [도착 완료]의 응답을 못 받았던 것이면 (unansweredCheckIn):
            // 그 요청이 서버에는 저장된 것 (느린 와이파이). 오늘 활동 일지에서 그 인증을 찾아 방금 성공한 것처럼 이어 감 (CheckInRecovery.kt).
            // 그런 표시가 없거나(다른 기기가 한 인증일 수 있음) 되살리지 못하면 거절을 그대로 두고, 맨 아래에서 상세를 다시 받음
            val already = alreadyCheckedIn(answer.exceptionOrNull())
            val result = if (mayRecoverCheckIn(unansweredCheckIn, placeId, answer.exceptionOrNull())) recoverCheckIn(placeId) ?: answer else answer
            unansweredCheckIn = unansweredAfter(unansweredCheckIn, placeId, result)
            // 이 의뢰서에 이 장소의 인증이 이미 들어가 있으면(먼저 온 응답으로 성공했거나 되살림) 뒤늦게 온 이 결과는 버림:
            // 응답을 기다리는 동안 의뢰서를 닫았다 다시 열고 한 번 더 눌러서 요청이 둘이 된 것. 받아들이면 축하 창·인증 횟수·한줄평 초안·새 칭호가
            // 한 번 더 되거나(같은 인증의 성공), 떠 있는 축하 창과 [사진 올리기]가 지워짐(거절). holdsCheckIn (CheckInRecovery.kt)
            if (_ui.value.holdsCheckIn(placeId)) return@launch
            // 새 칭호 (ui/title/): 칭호를 받을 수도 있는 인증이면 견줄 값을 만들어 둠. 이 장소의 시트가 떠 있을 때만 (아니면 축하 창도 뜨지 않음).
            // 아래 update가 연작 퀘스트 진행률을 바꾸기 전의 값(인증 전)을 읽음
            val before = _ui.value.takeIf { it.selected?.placeId == placeId }
            val titleCheck = result.getOrNull()?.let { done -> before?.let { titleCheckFor(done, it) } }
            // 서버가 "없는 장소"(PLACE404: 행사 기간이 끝났거나 내려감)라고 거절했으면 상세를 못 받았을 때처럼 진행 중에서 빼고 그 안내를 의뢰서에 보임
            // (detailFailure. update { } 밖에서 한 번만 부름). 진행 중이 아니라서 뺄 것이 없으면 서버 문구("존재하지 않는 장소") 대신 앱 말투의 안내를 보임 (rejectMessage)
            val gone = result.exceptionOrNull()?.takeIf(::placeNotFound)?.let { e ->
                if (questPlaceGone(e, placeId, QuestStore.accepted.value.map { it.placeId })) detailFailure(placeId, e) else rejectMessage(e)
            }
            if (result.isSuccess) {
                AppIcon.onProgress() // 아이콘의 발바닥이 다시 기운을 차림
                QuestStore.remove(placeId) // 진행 중 → 완료
                // 한줄평 띠를 다시 받음: 방금 한 인증이 "한줄평을 안 쓴 방문"에 들어옴 (그 장소의 시트가 떠 있을 때만)
                reviewActions.reload(placeId)
            }
            _ui.update { ui ->
                // 성공했으면 마커를 회색(오늘 인증 완료)으로 바꾸고, 연작 퀘스트 띠도 그 장소를 가 본 곳으로 다시 셈
                // (이미 가 본 곳이면 그대로. 서버를 다시 부르지 않음)
                val marked = if (result.isFailure) ui else ui.afterCheckIn(placeId)
                // 그 사이에 시트를 닫았거나 다른 장소를 열었으면 시트는 건드리지 않음
                if (ui.selected?.placeId != placeId) return@update marked
                marked.copy(
                    checkingIn = false,
                    checkIn = result.getOrNull(),
                    celebrate = result.isSuccess,
                    // 없는 장소라는 거절은 상세를 못 받았을 때와 같은 자리에 보임 (detailError: 의뢰서에 그 안내만 남음). [도착 완료] 아래의 빨간 글로는 두지 않음:
                    // 진행 중에서 빠지면 그 버튼 자리가 [퀘스트 수락]으로 바뀌어 글이 같이 사라짐
                    checkInError = if (gone != null) null else rejectMessage(result.exceptionOrNull()),
                    detailError = gone ?: ui.detailError,
                    photoFor = result.getOrNull()?.completionId,
                    // 임무 보너스 마감은 서버가 정해 줌(인증 + 1시간). 임무를 모르는 옛 서버면 없음(null)
                    mission = result.getOrNull()?.let { ui.mission.copy(deadline = parseServerTime(it.missionDeadline)) } ?: ui.mission,
                    detail = if (result.isFailure) ui.detail else ui.detail?.let {
                        // 인증 횟수는 받아 둔 상세가 이 인증을 아직 모를 때만 올림. 상세가 이미 "오늘 인증함"이면(뒤늦게 온 성공: 그 사이 "이미 인증함" 거절로
                        // 상세를 다시 받아 둠, showCompletedToday) 서버가 이 인증까지 센 값이라 또 올리지 않음
                        it.copy(isCompleted = true, visitedBefore = true, completedCount = if (it.isCompleted) it.completedCount else it.completedCount + 1)
                    },
                    // 칭호를 받을 수도 있는 인증이면 축하 창이 뜨는 순간부터 새 칭호 줄의 자리를 잡아 둠 (이름은 loadNewTitles가 채움)
                    newTitles = if (titleCheck != null) emptyList() else null,
                )
            }
            // 축하 창 안에서 바로 키워드를 고를 수 있게 방금 한 방문의 쓰기 초안을 열어 둠 (그 사이 시트를 닫았으면 아무것도 안 함)
            if (result.isSuccess) reviewActions.startWrite()
            // 이번 인증으로 새로 받은 칭호가 있으면 잡아 둔 자리에 이름을 채움
            titleCheck?.let(::loadNewTitles)
            if (already) {
                val done = result.getOrNull()
                when {
                    // 되살린 인증: 활동 일지에는 누적 점수가 없어서 0으로 채워 둠 → 다시 받아 넣음. 못 받으면 그대로 둠 (지금 화면에 쓰는 곳은 없음)
                    done != null -> apiCall { Network.api.pointSummary() }
                        .onSuccess { point -> _ui.update { it.withTotalPoint(done.completionId, point.totalPoint) } }
                    // 되살리지 않은 "이미 인증함"(응답을 못 받은 [도착 완료]가 없었거나, 일지의 인증과 맞지 않음): 상세를 다시 받아 오늘 인증해 둔 곳으로 보임.
                    // 활동 일지를 못 받아서(인터넷 끊김) 실패한 것이면 위에서 그 문구를 보였고 여기서는 아무것도 안 함 (다시 누르면 또 되살리기를 해 봄)
                    alreadyCheckedIn(result.exceptionOrNull()) -> showCompletedToday(placeId)
                }
            }
        }
    }

    /**
     * 서버가 "오늘은 이미 인증함"(COMPLETION409)이라고 거절한 도착 인증을 오늘 활동 일지에서 찾아 되살림 (CheckInRecovery.kt의 recoveredCheckIn).
     * 이 휴대폰이 그 장소로 [도착 완료]를 보냈는데 응답을 못 받았을 때만 부름 (mayRecoverCheckIn)
     *   성공 = 되살린 인증. checkIn이 방금 성공한 것처럼 이어 감 (축하 창, [사진 올리기], 임무, 진행 중에서 빼기)
     *   실패 = 활동 일지를 못 받음 (인터넷 끊김 등). checkIn이 그 문구를 보여 주고, 표시가 남아 있어서 다시 누르면 또 되살리기를 해 봄
     *   null = 되살릴 수 없음: 그 장소의 의뢰서가 떠 있지 않거나, 일지의 인증이 방금 보낸 것과 맞지 않음 (사진이 이미 있음 등) → showCompletedToday
     */
    private suspend fun recoverCheckIn(placeId: Long): Result<CompletionResponse>? {
        val before = _ui.value.detail?.takeIf { it.placeId == placeId } ?: return null
        val today = seoulToday() // 서버의 "오늘"은 한국 시간 기준
        val log = apiCall { Network.api.myCompletions(from = today.toString(), to = today.toString()) }
            .getOrElse { return Result.failure(it) }
        return recoveredCheckIn(before, log.completions)?.let { Result.success(it) }
    }

    /**
     * [도착 완료]를 눌렀더니 오늘 이미 인증돼 있었는데(COMPLETION409) 방금 한 인증으로 되살리지 않았을 때 부름
     * (이 휴대폰이 응답을 못 받은 [도착 완료]가 없었음 = 다른 기기가 한 인증일 수 있음, 또는 되살릴 수 없었음).
     * 오늘 인증된 것은 맞으니 진행 중에서 빼고 핀을 회색으로 바꿈. 그 장소의 의뢰서가 떠 있으면 상세를 다시 받아 "오늘 인증해 둔 곳"으로 보임
     * (의뢰서를 닫았다 다시 여는 것과 같음: openPlace → findPhotoTarget이 CLEAR 도장, 사진을 안 올렸으면 [사진 올리기], 받은 점수를 채우고,
     *  그 사이 장소가 없어졌으면 detailFailure가 안내함). 지도는 옮기지 않음
     */
    private fun showCompletedToday(placeId: Long) {
        QuestStore.remove(placeId)
        _ui.update { it.markedCompleted(placeId) }
        if (_ui.value.selected?.placeId == placeId) openPlace(placeId, moveCamera = false)
    }

    /**
     * 방금 한 도착 인증(done)이 칭호를 새로 받을 수도 있는 인증이면 견줄 값을, 아니면 null (ui/title/의 mayGainTitle).
     * null이면 활동 일지를 받지 않고 축하 창에 새 칭호 줄의 자리도 잡지 않음.
     *   before = 인증 직전의 화면 상태: 장소의 카테고리, 궁궐 순례 진행률(다섯 궁의 의뢰서가 아니거나 아직 못 받았으면 없음 → 완주 칭호는 알리지 않음).
     *            관심사 코스의 띠가 떠 있을 때 그 진행률은 쓰지 않음: 완주 칭호(궁궐 지킴이)는 궁궐 순례만 줌
     * 새벽인지는 서버가 준 인증 시각으로 보고(안 주는 서버면 휴대폰 시각으로 넉넉히), 이미 다 받은 것을 아는 칭호는 뺌 (doneTitles)
     */
    private fun titleCheckFor(done: CompletionResponse, before: MapUiState): TitleCheck? {
        val courseBefore = before.course.progressOf(PALACE_TOUR)
        val courseAfter = courseBefore?.afterVisit(done.placeId)
        val category = before.detail?.category ?: before.selected?.category
        val may = mayGainTitle(category, parseServerTime(done.completedAt), seoulNow(), courseBefore, courseAfter, doneTitles())
        return if (may) TitleCheck(done.completionId, courseBefore, courseAfter) else null
    }

    /**
     * 방금 한 도착 인증으로 새로 받은 칭호를 찾아 축하 창에 "새 칭호: 카페 탐험가 Lv.1" 한 줄로 보임 (ui/title/MyTitles.kt).
     * 인증한 뒤의 활동 일지 전체를 받아, 그 인증을 뺀 것과 넣은 것의 칭호를 견줌 (titlesGainedBy).
     * 못 받았거나 새 칭호가 없으면 잡아 둔 자리를 빈 채로 둠.
     * 사진 임무로 받는 임무 해결사는 사진을 올릴 때 정해져서 여기서는 나오지 않음 (마이페이지의 내 칭호 카드에서 보임).
     * 받는 사이에 시트를 닫았거나 다른 장소를 열었으면 버림 (인증 id로 확인)
     */
    private fun loadNewTitles(check: TitleCheck) {
        viewModelScope.launch {
            val log = loadAllCompletions().getOrNull() ?: return@launch
            rememberDoneTitles(log) // 이번에 마지막 단계까지 받았으면 다음 인증부터는 일지를 받지 않음
            val names = titlesGainedBy(log, check.completionId, check.courseBefore, check.courseAfter)
            if (names.isNotEmpty()) _ui.update { if (it.checkIn?.completionId == check.completionId) it.copy(newTitles = names) else it }
        }
    }

    /** 축하 창을 닫음 */
    fun celebrated() = _ui.update { it.copy(celebrate = false) }

    /**
     * 카메라를 여는 순간에 부름: 이 장소의 임무를 판정할 모델을 미리 불러 둠 (MissionLabeler.warmUp).
     * 사진을 찍는 동안 모델을 다 읽어서 첫 판정이 늦지 않게 함. 화면이 멈추지 않게 뒤에서 하고, 이미 불러 뒀으면 아무 일도 없음
     */
    fun warmUpMission() {
        val mission = _ui.value.mission.current
        viewModelScope.launch(Dispatchers.Default) { missionLabeler.warmUp(mission) }
    }

    /**
     * 카메라로 찍은 사진을 받음. photo = 카메라 앱이 저장한 JPEG 파일.
     * 이 장소의 임무가 판정하는 임무면 휴대폰에서 사진을 본 뒤 결과 창을 띄움(MissionUi.result). 올릴지는 그 창에서 정함 (uploadJudged).
     *   저절로 올리지 않는 까닭: 사진은 인증 하나에 한 번만 올릴 수 있어서, 올려 버리면 다시 찍어 임무를 해낼 기회가 사라짐
     * 판정 없는 임무("사진 주제")면 전처럼 바로 올림
     */
    fun photoTaken(completionId: Long, photo: File) {
        val mission = _ui.value.mission.current
        if (mission?.judged != true) return uploadPhoto(completionId, photo)
        dropMissionPhoto() // 결과 창에서 [다시 찍기]로 새로 찍었으면 앞 사진을 여기서 버림 (결과 창은 아래에서 닫음)
        _ui.update { it.copy(photoError = null, mission = it.mission.copy(judging = true, result = null)) }
        judgeJob = viewModelScope.launch {
            // 사진을 줄이면서 만든 비트맵을 판정에 그대로 씀 (원본 해상도로 다시 읽지 않음). 판정은 5초 안에 끝나거나 "판정 못 함"이 됨
            val shot = runCatching { withContext(Dispatchers.IO) { photo.toUploadPhoto(forJudge = true) } }.getOrNull()
            ensureActive() // 그 사이에 시트를 닫았으면(취소됨) 여기서 끝냄. 위 runCatching이 취소도 삼켜서 직접 확인함
            val verdict = shot?.let { missionLabeler.judge(it.bitmap, it.rotation, mission) }
            // 시트를 닫았거나 다른 장소를 열었으면 결과를 버림 (그때 이 작업도 취소되지만, 올리기처럼 인증 id로 한 번 더 확인함)
            if (_ui.value.photoFor != completionId) return@launch
            if (shot != null) judgedPhoto = JudgedPhoto(completionId, shot.jpeg)
            _ui.update { it.afterJudging(completionId, verdict?.let { v -> MissionResult(mission, v) }) }
        }
    }

    /**
     * 결과 창의 [올리기]·[그냥 올리기]: 판정해 둔 사진을 임무 결과와 함께 올림.
     * 통과면 통과로, 불통과면 불통과로 전하고, 판정 못 함이면 임무 없이 사진만 올림 (MissionResult.report)
     */
    fun uploadJudged() {
        val result = _ui.value.mission.result ?: return
        val photo = judgedPhoto
        dismissMissionResult() // 창을 닫음. 연달아 눌러도 한 번만 올라감
        if (photo != null) upload(photo.completionId, result.report()) { photo.jpeg }
    }

    /**
     * 결과 창의 [잠시 뒤 다시]·뒤로 가기: 창을 닫고 찍은 사진을 버림. 올리지 않았으니 다시 찍을 수 있음.
     * [다시 찍기]는 이걸 부르지 않고 카메라만 엶: 새 사진을 찍어야 앞 사진이 바뀜 (photoTaken).
     * 카메라에서 찍지 않고 돌아오면 결과 창과 앞 사진이 그대로라서 [그냥 올리기]를 할 수 있음
     */
    fun dismissMissionResult() {
        judgedPhoto = null
        _ui.update { it.copy(mission = it.mission.copy(result = null)) }
    }

    /** 찍은 사진을 임무 확인 없이 도착 인증에 올림 (판정 없는 임무). photo = 카메라 앱이 저장한 JPEG 파일 */
    private fun uploadPhoto(completionId: Long, photo: File) = upload(completionId, report = null) {
        runCatching { withContext(Dispatchers.IO) { photo.toUploadJpeg() } }.getOrNull()
    }

    /**
     * 사진을 도착 인증에 올림. 실패해도 인증과 기본 점수는 이미 처리됐으므로 다시 시도할 수 있음.
     *   report = 같이 전할 임무 결과. 없으면 사진만 올림
     *   jpeg   = 올릴 JPEG를 만듦. 사진을 읽지 못했으면 null
     * 시트를 닫아도 올리기는 끝까지 함 (화면만 건드리지 않음)
     */
    private fun upload(completionId: Long, report: MissionReport?, jpeg: suspend () -> ByteArray?) {
        // 사진을 올리는 장소. 올리는 동안 시트를 닫아도 어느 핀에 "사진 임무 완료" 점을 붙일지 알게 미리 적어 둠
        val placeId = _ui.value.selected?.placeId
        _ui.update { it.copy(uploadingPhoto = true, photoError = null) }
        viewModelScope.launch {
            val bytes = jpeg()
            val result = if (bytes == null) {
                Result.failure(Exception(PHOTO_UNREADABLE))
            } else {
                // 임무 필드 때문에 서버가 입력값 오류로 거절하면 임무 없이 한 번 다시 올림 (ui/mission/MissionUpload.kt)
                uploadPhotoWithMission(Network.api, completionId, bytes, report)
            }
            _ui.update { it.afterUpload(completionId, result) }
            // 임무를 해낸 사진이었으면 그 장소의 회색 핀에 보라 점을 붙임 (MapPin.kt). 시트를 닫았어도 붙임
            if (placeId != null && result.getOrNull()?.missionDone() == true) MissionDoneStore.add(seoulToday(), placeId)
            // 사진이 이미 올라가 있었으면(앞서 올린 것이 서버에는 닿았는데 응답만 못 받음 등) 그때 받은 보너스를 모름.
            // 방금 한 인증의 누적 점수(checkIn.totalPoint)가 낡은 값으로 남지 않게 다시 받음. 못 받으면 그대로 둠
            // (그 값을 보여 주던 의뢰서의 "지금까지 모은 점수는 N점이에요" 글은 12-10에 뺐고, 지금은 화면에 쓰는 곳이 없음)
            if (photoAlreadyUploaded(result.exceptionOrNull())) {
                apiCall { Network.api.pointSummary() }
                    .onSuccess { point -> _ui.update { it.withTotalPoint(completionId, point.totalPoint) } }
            }
        }
    }

    fun photoFailed(message: String) = _ui.update { it.copy(photoError = message) }
}

/** 사진을 몇 분의 1 크기로 읽을지. 긴 변이 maxSide 이하가 되는 가장 작은 정수 (1 = 그대로) */
internal fun sampleSizeFor(longSide: Int, maxSide: Int = 1920): Int = (longSide + maxSide - 1) / maxSide

private const val PHOTO_UNREADABLE = "사진을 읽지 못했어요. 다시 찍어 주세요."

/**
 * 찍은 사진의 임무 판정이 끝났을 때의 화면 상태 (MapViewModel.photoTaken).
 *   completionId = 판정을 시작할 때 사진을 올리려던 인증.
 *                  그 사이에 시트를 닫았거나 다른 장소를 열었으면(photoFor가 달라짐) 아무것도 바꾸지 않음 = 결과를 버림
 *   result       = 띄울 결과 창. 사진을 읽지 못해서 판정하지 못했으면 null이고, 다시 찍으라고 알림
 */
internal fun MapUiState.afterJudging(completionId: Long, result: MissionResult?): MapUiState =
    if (photoFor != completionId) this
    else copy(photoError = if (result == null) PHOTO_UNREADABLE else null, mission = mission.copy(judging = false, result = result))

/**
 * 사진 올리기가 끝났을 때의 화면 상태 (MapViewModel.upload).
 * 그 사이에 시트를 닫았거나 다른 장소를 열었으면(photoFor가 달라짐) 시트는 건드리지 않음
 */
internal fun MapUiState.afterUpload(completionId: Long, result: Result<PhotoUpload>): MapUiState {
    if (photoFor != completionId) return this
    val error = result.exceptionOrNull()
    return copy(
        uploadingPhoto = false,
        photo = result.getOrNull()?.response,
        photoError = rejectMessage(error),
        // 올렸거나, 다시 해도 안 되는 거절(마감이 지남, 이미 올림)이면 버튼을 치움
        photoFor = if (result.isSuccess || photoClosed(error)) null else completionId,
        // 이미 올라가 있었으면 올린 것으로 봄 (목표 줄 체크). 받은 보너스는 몰라서 임무 칸과 도장은 없음
        photoAlready = photoAlreadyUploaded(error),
        // 서버에 전한 임무 결과. "임무 완료" 도장과 올린 뒤 문구가 씀 (임무 없이 올렸으면 null)
        mission = mission.copy(reported = result.getOrNull()?.reported),
    )
}

/**
 * 다시 받은 누적 점수를 방금 한 인증의 결과(checkIn.totalPoint)에 넣음 (MapViewModel.upload).
 * 그 인증(completionId)의 시트가 떠 있을 때만. 오늘 인증해 둔 장소를 다시 연 시트에는 방금 한 인증이 없어서 그대로 둠.
 * 이 값을 보여 주던 의뢰서의 글("지금까지 모은 점수는 N점이에요")은 12-10에 뺌
 */
internal fun MapUiState.withTotalPoint(completionId: Long, totalPoint: Long): MapUiState {
    val done = checkIn?.takeIf { it.completionId == completionId } ?: return this
    return copy(checkIn = done.copy(totalPoint = totalPoint))
}

/** 판정을 마치고 결과 창이 떠 있는 동안 들고 있는 사진. completionId = 올릴 도착 인증, jpeg = 올릴 줄인 JPEG */
private class JudgedPhoto(val completionId: Long, val jpeg: ByteArray)

/**
 * 올릴 사진.
 *   jpeg     = 서버에 올릴 줄인 JPEG
 *   bitmap   = 줄인 비트맵. 임무 판정(ui/mission/MissionLabeler)이 그대로 씀 → 원본 해상도로 또 읽지 않음. 만들지 않았으면 null
 *   rotation = bitmap을 바로 세우려면 돌려야 하는 각도(0, 90, 180, 270). 이미 바로 서 있으면 0
 */
private class UploadPhoto(val jpeg: ByteArray, val bitmap: Bitmap?, val rotation: Int = 0)

/** 카메라로 찍은 사진을 올리기 좋게 줄임: 긴 변 1920px 이하의 JPEG. 원본은 수 MB라서 그대로 올리면 느림 */
private fun File.toUploadJpeg(): ByteArray = toUploadPhoto(forJudge = false).jpeg

/**
 * 카메라로 찍은 사진을 올리기 좋게 줄이고(toUploadJpeg), 줄이면서 만든 비트맵도 같이 돌려줌.
 *   forJudge = 임무 판정에 쓸 비트맵이 필요한지. Android 8에서만 뜻이 있음 (그 위로는 줄일 때 비트맵이 늘 생김)
 */
private fun File.toUploadPhoto(forJudge: Boolean): UploadPhoto {
    // ponytail: Android 8(API 26, 27)에는 ImageDecoder가 없어서 원본을 그대로 보냄. 10MB를 넘으면 서버가 거절함(FILE413)
    if (Build.VERSION.SDK_INT < 28) {
        val bytes = readBytes()
        if (!forJudge) return UploadPhoto(bytes, bitmap = null)
        // 판정에 쓸 비트맵만 따로 줄여서 읽음 (BitmapFactory는 EXIF 회전을 반영하지 않아서 각도를 따로 읽어 모델에 알려 줌).
        // 못 읽으면 비트맵 없이 돌려주고, 그러면 "판정 못 함"이 됨
        val bitmap = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val options = BitmapFactory.Options().apply { inSampleSize = sampleSizeFor(maxOf(bounds.outWidth, bounds.outHeight)) }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        }.getOrNull()
        val rotation = runCatching {
            when (ExifInterface(absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        }.getOrDefault(0)
        return UploadPhoto(bytes, bitmap, rotation)
    }
    // ImageDecoder는 사진에 적힌 회전 정보(EXIF)를 반영해서 읽어 주므로, 세로로 찍은 사진이 눕지 않음
    val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(this)) { decoder, info, _ ->
        decoder.setTargetSampleSize(sampleSizeFor(maxOf(info.size.width, info.size.height)))
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE // 기본값(하드웨어 비트맵)은 compress가 안 됨
    }
    return UploadPhoto(ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray(), bitmap)
}

/**
 *   placeToOpen    : 홈·랭킹에서 고른 장소. 들어오자마자 그 장소를 엶
 *   openHow        : 그 장소를 여는 방식. DETAIL = 상세 시트, GUIDE = 길잡이 카드(진행 중인 퀘스트일 때. 아니면 상세 시트),
 *                    COMPLETE = 홈의 [도착 완료]를 눌러 넘어온 것. 상세 시트를 열면서 도착 인증까지 함
 *   onCreateUserQuest: 장소 시트의 [이 장소로 같이 퀘스트 만들기] → 그 장소로 같이 퀘스트 만들기 화면 (ui/userquest/)
 *   onOpenReviews  : 장소 시트의 한줄평 띠 → 그 장소의 한줄평 화면 (ui/review/)
 */
@SuppressLint("MissingPermission") // 위치 요청은 권한이 있을 때만 함 (if (coarse))
@OptIn(ExperimentalMaterial3Api::class) // ModalBottomSheet
@Composable
fun MapScreen(
    placeToOpen: Long? = null,
    openHow: PlaceOpen = PlaceOpen.DETAIL,
    onPlaceOpened: () -> Unit = {},
    onCreateUserQuest: (placeId: Long) -> Unit = {},
    onOpenReviews: (placeId: Long, placeName: String) -> Unit = { _, _ -> },
    vm: MapViewModel = viewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope() // 장소 시트에서 같이 퀘스트 만들기로 넘어갈 때 씀 (아래)
    val context = LocalContext.current
    val activity = LocalActivity.current
    val density = LocalDensity.current.density
    var map by remember { mutableStateOf<KakaoMap?>(null) }
    var mapError by remember { mutableStateOf<String?>(null) }

    // 위치 권한: coarse = 대략적인 위치 이상, fine = 정확한 위치. 정확한 위치를 허용하면 둘 다 true
    var coarse by remember { mutableStateOf(context.granted(Manifest.permission.ACCESS_COARSE_LOCATION)) }
    var fine by remember { mutableStateOf(context.granted(Manifest.permission.ACCESS_FINE_LOCATION)) }
    var gpsOn by remember { mutableStateOf(true) }
    var myLocation by remember { mutableStateOf(vm.lastLocation) }

    // 진행 중인 퀘스트(수락한 장소)마다 내 위치에서의 거리와 도착 여부
    // ponytail: 도착은 지도·홈 화면이 보이는 동안에만 알 수 있음. 앱을 안 보고 있을 때도 알리려면 지오펜싱 알림 추가
    val accepted by QuestStore.accepted.collectAsStateWithLifecycle()
    val quests = questProgresses(accepted, myLocation)
    ArrivalVibration(quests)
    // 길잡이 중인 퀘스트 (ui/guide/). 그 장소가 진행 중에서 빠지면(포기, 도착 인증 성공, 다른 기기에서 완료) 길잡이도 닫음
    val guide = quests.firstOrNull { it.quest.placeId == ui.guiding }
    var giveUp by remember { mutableStateOf<AcceptedQuest?>(null) } // 꾹 눌러서 포기 확인 창을 띄운 퀘스트 (ui/guide/QuestGiveUp.kt)
    val guideLayout = remember { GuideLayout() } // 길잡이 지도를 맞출 때 쓰는 화면 크기
    LaunchedEffect(ui.guiding, accepted) {
        if (shouldCloseGuide(ui.guiding, accepted.map { it.placeId })) vm.closeGuide()
    }

    val locationClient = remember { LocationServices.getFusedLocationProviderClient(context) }
    val prefs = remember { context.getSharedPreferences("map", Context.MODE_PRIVATE) }

    // 인증 사진: 카메라 앱을 열어서 찍고, 저장되면 바로 올림. 카메라 앱에 맡기므로 카메라 권한은 필요 없음
    // 판정하는 장소 임무가 걸려 있으면 올리기 전에 휴대폰에서 사진을 보고 결과 창을 띄움 (vm.photoTaken, 아래 MissionResultDialog)
    val photoFile = remember { File(context.cacheDir, "photos/checkin.jpg").apply { parentFile?.mkdirs() } }
    // 카메라 앱을 열어 둔 동안 true. 결과 창의 [다시 찍기]는 창이 남아 있어서, 연달아 눌러도 카메라를 한 번만 열게 함
    var cameraOpen by remember { mutableStateOf(false) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        cameraOpen = false
        val completionId = ui.photoFor
        if (saved && completionId != null) vm.photoTaken(completionId, photoFile)
    }
    // 방금 인증한 곳을 카드로 공유 (ui/share/ShareCard.kt). null이 아니면 공유 창이 떠 있음
    var shareCard by remember { mutableStateOf<ShareCardData?>(null) }
    fun takePhoto() {
        if (cameraOpen) return
        cameraOpen = true
        vm.warmUpMission() // 사진을 찍는 동안 임무 판정 모델을 미리 불러 둠
        // 카메라 앱이 없는 기기에서는 launch가 예외를 던짐
        runCatching { cameraLauncher.launch(FileProvider.getUriForFile(context, "${context.packageName}.files", photoFile)) }
            .onFailure {
                cameraOpen = false
                vm.photoFailed("카메라를 열 수 없어요.")
            }
    }

    // 시스템 권한 창을 더 띄울 수 없으면(두 번 거부한 뒤 등) [허용] 대신 [설정 열기]를 보여줌.
    // 띄울 수 있는지 미리 알 방법이 없어서, 요청이 거부로 끝났는데
    // shouldShowRequestPermissionRationale이 false면 그런 상태로 봄
    var needSettings by remember { mutableStateOf(prefs.getBoolean("locationNeedSettings", false)) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        needSettings = result[Manifest.permission.ACCESS_FINE_LOCATION] != true &&
                activity?.shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION) != true
        prefs.edit().putBoolean("locationNeedSettings", needSettings).apply()
    }
    fun requestPermission() {
        if (needSettings) {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
            )
        } else {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            )
        }
    }

    // 처음 지도에 들어오면 왜 필요한지 먼저 설명하고 권한을 요청 (설명은 한 번만 보여줌)
    var showExplain by rememberSaveable { mutableStateOf(!coarse && !prefs.getBoolean("locationExplained", false)) }
    fun closeExplain() {
        showExplain = false
        prefs.edit().putBoolean("locationExplained", true).apply()
    }

    // 화면이 보일 때마다(권한 창·설정에서 돌아올 때 포함) 권한과 GPS 상태를 다시 확인하고,
    // 권한이 있으면 화면이 보이는 동안 5초마다 내 위치를 받음
    LifecycleResumeEffect(Unit) {
        coarse = context.granted(Manifest.permission.ACCESS_COARSE_LOCATION)
        fine = context.granted(Manifest.permission.ACCESS_FINE_LOCATION)
        gpsOn = LocationManagerCompat.isLocationEnabled(context.getSystemService(LocationManager::class.java))
        val client = locationClient
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                myLocation = result.lastLocation
                vm.lastLocation = result.lastLocation
            }
        }
        if (coarse) {
            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5000).build()
            client.requestLocationUpdates(request, callback, Looper.getMainLooper())
        }
        onPauseOrDispose { client.removeLocationUpdates(callback) }
    }

    // 지도에 들어올 때마다 오늘 사진 임무까지 해낸 장소를 다시 받음 (회색 핀의 보라 점, data/MissionDoneStore.kt).
    // 탭을 옮겼다 돌아오거나 다른 화면에서 돌아올 때도 다시 받아서, 로그아웃 뒤 다른 계정으로 들어와도 그 계정의 것으로 바뀜
    LaunchedEffect(Unit) { vm.loadMissionDone() }
    val missionDonePlaces by MissionDoneStore.places.collectAsStateWithLifecycle()
    // 오늘 것만 씀 (자정이 지나면 빈 목록). 장소 id 묶음이라, 다시 받아도 내용이 같으면 아래에서 마커를 다시 그리지 않음
    val missionDone = missionDonePlaces.on(seoulToday())
    val missionDotColor = MaterialTheme.colorScheme.primary.toArgb() // 사진 임무 완료 점의 색 (테마 보라)

    // 지도가 준비됐을 때, 그리고 장소 목록·고른 카테고리·진행 중인 퀘스트·길잡이·사진 임무를 해낸 장소가 바뀔 때마다 마커를 다시 그림.
    // 길잡이 중에는 그 퀘스트의 핀만 그림 (다른 핀에 묻혀 어디인지 찾기 어렵지 않게. 길잡이를 닫으면 다시 다 보임)
    LaunchedEffect(map, ui.places, ui.category, accepted, ui.guiding, ui.focus, ui.selected, missionDone) {
        // 상세를 연 장소의 핀은 검색 결과에 없거나 카테고리로 걸러져도 그림 (파티의 [지도에서 보기]처럼 먼 곳을 바로 열었을 때)
        val filtered = ui.places.filter { ui.category == null || it.category == ui.category }
        // 길잡이 중이면 그 퀘스트 핀만, 목록에서 장소를 열었으면 그 장소 핀만
        val only = ui.guiding ?: ui.focus
        val shown = onlyGuided(withSelected(filtered, ui.selected), only) { it.placeId }
        map?.let { showMarkers(it, shown, onlyGuided(accepted, only) { it.placeId }, missionDone, missionDotColor, density) }
    }
    // 내 위치가 바뀔 때마다 파란 점을 옮김
    LaunchedEffect(map, myLocation) {
        val location = myLocation ?: return@LaunchedEffect
        map?.let { showMyLocation(it, location.toLatLng(), density) }
    }
    // 랭킹에서 장소를 골라 넘어왔으면 그 장소를 보여줘야 하므로, 이번에는 내 위치로 지도를 옮기지 않음
    val cameFromRanking = remember { placeToOpen != null }

    // 내 위치를 처음 알게 되면 그곳으로 지도를 옮기고 주변 장소를 불러옴. 종로구 밖에 있어도 내 위치를 보여줌.
    // 앱을 켜고 한 번만 함. 그 뒤에 지도 탭으로 돌아오면 보던 자리를 그대로 보여줌 (vm.lastCamera)
    LaunchedEffect(map, myLocation == null) {
        val readyMap = map ?: return@LaunchedEffect
        val location = myLocation ?: return@LaunchedEffect
        if (cameFromRanking || vm.cameraPlaced) return@LaunchedEffect
        vm.cameraPlaced = true
        readyMap.moveCamera(CameraUpdateFactory.newCenterPosition(location.toLatLng()))
        vm.loadPlaces(location.latitude, location.longitude)
    }

    // 홈·랭킹에서 장소를 골라 넘어왔으면 그 장소를 엶: 상세 시트, 길잡이 카드, 또는 상세 시트 + 도착 인증.
    // 길잡이로 받았어도 그 장소가 지금 진행 중이 아니면 상세 시트로 엶 (QuestStore는 수락하자마자 바뀌므로 최신 값을 바로 읽음)
    LaunchedEffect(placeToOpen) {
        placeToOpen?.let { placeId ->
            when (resolvePlaceOpen(openHow, placeId, QuestStore.accepted.value.map { it.placeId })) {
                PlaceOpen.GUIDE -> vm.openGuide(placeId)
                PlaceOpen.COMPLETE -> vm.openPlace(placeId) { locationClient.freshLocation() }
                PlaceOpen.DETAIL -> vm.openPlace(placeId)
            }
            onPlaceOpened()
        }
    }

    // ---- 의뢰서가 뜰 때 그 장소의 핀을 의뢰서 위쪽 틈으로 올려 보이기 (규칙은 ScrollPinLift.kt) ----
    // 의뢰서는 화면 세로 가운데에 떠서 한가운데로 옮긴 장소의 핀이나 가운데쯤에서 누른 핀을 가림 → 의뢰서가 나타나기 시작할 때 지도를 한 번 옮김.
    // scrollAppeared = 지금 떠 있는 의뢰서가 나타나기 시작하며 알려 준 윗막대의 자리 (아래 QuestScrollPanel의 onAppear).
    // 그것으로 지도를 옮길지 정하고 나면 비움 (옮겼든 안 옮겼든: 한 번 열 때 한 번만). 그 의뢰서가 닫히거나 다른 장소의 것으로 바뀔 때도 비움.
    // 화면을 그리는 데는 안 쓰는 값이라 아래 LaunchedEffect 안에서만 읽음 (바뀔 때 지도 화면 전체를 다시 구성하지 않게)
    var scrollAppeared by remember { mutableStateOf<ScrollAppeared?>(null) }
    // 목록에서 연 장소를 방금 화면 한가운데로 옮겨 뒀으면 그 장소의 id. 그 장소의 의뢰서가 나타나기 시작할 때, 핀이 한가운데에 있는 것으로 보고 올릴 자리를 계산함
    // (방금 옮긴 것이 지도에 아직 반영되지 않았을 수 있어서 핀의 화면 자리를 지도에 묻지 않음). 한 번 쓰고 나면, 또 그 의뢰서가 닫히면 비움.
    // 다른 탭에 갔다 와서 지도 화면이 새로 만들어지면 비어 있음 → 그때는 지도에 물음 (지도가 보던 자리에서 다시 뜨므로 핀이 한가운데가 아닐 수 있음)
    var centeredOn by remember { mutableStateOf<Long?>(null) }
    // 위쪽 줄에 떠 있는 [이 지역 재검색] 버튼의 높이(px). 핀을 올려 둘 틈의 위 끝을 구할 때 이 버튼은 빼려고 잼 (centerLifting). 이것도 화면을 그리는 데는 안 씀
    var researchHeight by remember { mutableIntStateOf(0) }

    /**
     * 의뢰서가 뜬 장소(place)의 핀을 의뢰서 위쪽 틈에 보이게 할 지도 한가운데 (liftedCenter). 옮기지 않으면 null.
     *   틈의 위 끝 = 위쪽 줄(카테고리 버튼, 안내)의 내용이 끝나는 자리. [이 지역 재검색] 버튼은 떠 있어도 없는 것으로 봄:
     *                목록에서 열 때는 장소를 다시 불러오면서 곧 사라져서, 응답이 먼저 오느냐에 따라 틈이 달라지면 안 되고,
     *                지도를 둘러보다 핀을 누를 때는 거의 늘 떠 있는 좁은 버튼이라 이것까지 피하면 긴 화면에서도 틈이 모자람
     *                (그래서 화면 가로 가운데쯤의 핀은 올라간 뒤 이 버튼에 조금 가릴 수 있음). 화면 폭을 다 쓰는 안내(위치 권한, 오류)는 피함
     *   틈의 아래 끝 = rodTop (의뢰서 윗막대의 위 끝)
     *   핀 높이    = 지금 그려진 핀: 진행 중이면 "!" 말풍선까지. 오늘 인증 전인 곳은 수락하면 커질 높이까지 잡아 둠 (liftPin)
     *   centered   = 핀이 화면 한가운데에 있는 것으로 보고 계산할지 (목록에서 열어 지도를 그 장소로 옮겼거나 곧 옮길 때)
     */
    fun centerLifting(readyMap: KakaoMap, place: Place, rodTop: Float, centered: Boolean): LatLng? {
        val completed = place.isCompleted || ui.detail?.takeIf { it.placeId == place.placeId }?.isCompleted == true
        val pin = liftPin(inProgress = !completed && accepted.any { it.placeId == place.placeId }, completedToday = completed)
        val research = if (ui.showResearch) researchHeight + MAP_TOP_SPACING.value * density else 0f
        val slotTop = guideLayout.top - MAP_TOP_PADDING.value * density - research
        return liftedCenter(readyMap, LatLng.from(place.lat, place.lng), pin, slotTop, rodTop, density, centered)
    }

    // 그 장소의 위치를 알게 되면 지도를 그곳으로 옮기고 주변 장소를 불러옴.
    // 장소를 화면 한가운데로 옮겨 둠 (의뢰서의 높이를 아직 모름). 조금 뒤 의뢰서가 나타나기 시작하면 아래의 처리가 핀을 의뢰서 위쪽 틈으로 부드럽게 올림.
    // 의뢰서가 먼저 나타나 있었으면(다른 탭에서 넘어와 지도가 늦게 준비됨: scrollAppeared가 와 있음) 한가운데를 거치지 않고 처음부터 그 자리로 한 번에 옮김.
    // 그때도 주변 장소는 그 장소를 기준으로 불러오고, "검색한 자리"만 지도와 같이 옮겨서 [이 지역 재검색]이 뜨지 않게 함 (vm.cameraLifted)
    LaunchedEffect(map, ui.moveTo) {
        val readyMap = map ?: return@LaunchedEffect
        val place = ui.moveTo ?: return@LaunchedEffect
        // 의뢰서가 이미 나타나기 시작했으면 올릴 자리를 구해 봄. 못 구하면(아직 안 나타남, 틈이 모자람, 좌표를 못 구함) null → 예전 그대로 장소를 한가운데로
        val lifted = scrollAppeared?.takeIf { it.placeId == place.placeId }?.let { centerLifting(readyMap, place, it.rodTop, centered = true) }
        readyMap.moveCamera(CameraUpdateFactory.newCenterPosition(lifted ?: LatLng.from(place.lat, place.lng)))
        vm.loadPlaces(place.lat, place.lng)
        if (lifted != null) {
            vm.cameraLifted(lifted.latitude - place.lat, lifted.longitude - place.lng)
            scrollAppeared = null // 한 번 열 때 한 번만: 여기서 옮겼으니 아래의 처리는 이 의뢰서로 다시 옮기지 않음
        } else {
            centeredOn = place.placeId // 한가운데로 옮겨 둠. 의뢰서가 나타나기 시작하면(이미 나타났으면 곧바로) 아래의 처리가 여기서부터 올릴지 정함
        }
        vm.cameraPlaced = true
        vm.moved()
    }
    // 의뢰서가 나타나기 시작하면(scrollAppeared) 지도를 0.3초에 걸쳐 옮겨 그 장소의 핀을 의뢰서 위쪽 틈으로 올림: 막대가 나타나고 종이가 펼쳐지는 동안 같이 움직임.
    //   - 지도에서 핀을 눌러 열었을 때: 지금 핀이 있는 자리에서 세로로만 옮김 (좌우는 그대로)
    //   - 목록에서 열었을 때: 위의 처리가 장소를 한가운데로 옮겨 둔 뒤라(centeredOn), 한가운데에서 틈까지 올림.
    //     아직 못 옮겼으면(ui.moveTo가 남아 있음: 지도가 방금 준비됨) 위의 처리에 맡기고 기다림
    //   - 길잡이 중에 연 의뢰서(길잡이 카드의 [자세히 보기]·[도착 완료], 길잡이 핀을 누름)에는 옮기지 않음: 길잡이가 맞춰 둔 화면을 그대로 둠.
    //     목록에서 연 것(ui.focus)은 길잡이 중이어도 이미 지도를 그 장소로 옮겼으므로 핀도 올림
    //   - 틈이 모자라거나 핀이 이미 틈 안에 보이면 옮기지 않음 (centerLifting이 null)
    // 닫을 때 되돌리지 않고, 의뢰서가 열린 채 높이가 바뀌어도 다시 옮기지 않음 (QuestScrollPanel이 onAppear를 한 번만 부름)
    LaunchedEffect(map) {
        val readyMap = map ?: return@LaunchedEffect
        snapshotFlow { scrollAppeared.takeIf { ui.moveTo == null } }.collect { appeared ->
            if (appeared == null) return@collect
            scrollAppeared = null // 한 번 열 때 한 번만: 옮기든 안 옮기든 이 의뢰서로는 다시 정하지 않음
            val place = ui.selected?.takeIf { it.placeId == appeared.placeId } ?: return@collect
            val centered = centeredOn == place.placeId // 위의 처리가 방금 이 장소를 화면 한가운데로 옮겨 뒀는지
            centeredOn = null
            if (ui.focus != place.placeId && ui.guiding != null) return@collect // 길잡이 중에 연 것 (목록에서 열어 지도를 옮긴 것은 빼고)
            // 지금 지도의 한가운데. 방금 한가운데로 옮겨 둔 장소면 그 장소 (지도에 묻지 않음)
            val from = (if (centered) LatLng.from(place.lat, place.lng) else readyMap.cameraPosition?.position) ?: return@collect
            val to = centerLifting(readyMap, place, appeared.rodTop, centered) ?: return@collect
            // 사용자가 지도를 옮긴 것으로 치지 않게 "검색한 자리"를 같이 옮겨 둔 다음에 옮김 (이동이 끝나면 vm.cameraMoved가 불림)
            vm.cameraLifted(to.latitude - from.latitude, to.longitude - from.longitude)
            readyMap.moveCamera(CameraUpdateFactory.newCenterPosition(to), CameraAnimation.from(PIN_LIFT_MS))
        }
    }
    // 길잡이를 열면 내 위치와 그 장소가 한 화면에 들어오게 지도를 맞추고, 맞춘 자리 주변의 장소를 불러옴
    GuideCameraEffect(map, guide?.quest, ui.guideCamera, myLocation, sheetOpen = ui.selected != null, guideLayout) { center, withLocation ->
        vm.loadPlaces(center.lat, center.lng)
        vm.cameraPlaced = true
        vm.guideFitted(withLocation)
    }

    Box(
        Modifier.fillMaxSize().onSizeChanged {
            guideLayout.width = it.width
            guideLayout.height = it.height
        },
        contentAlignment = Alignment.Center,
    ) {
        if (BuildConfig.KAKAO_NATIVE_APP_KEY.isBlank()) {
            Text(
                "local.properties에 KAKAO_NATIVE_APP_KEY를 넣고 다시 실행해 주세요.",
                Modifier.padding(24.dp),
                textAlign = TextAlign.Center,
            )
            return@Box
        }

        // 화면 배치가 자리를 잡은 뒤에 지도를 만듦. 앱을 켠 첫 프레임에는 상태 바 여백이 아직 0이라서
        // 지도 자리가 위에 붙어 있다가 내려오는데, 그 순간에 지도를 만들면 가끔 옛 자리에 그려져서 아래쪽이 비어 보임
        var settled by remember { mutableStateOf(false) }
        var startAt by remember { mutableStateOf(JONGNO) }
        LaunchedEffect(Unit) {
            repeat(2) { withFrameNanos { } }
            // 앱을 켠 직후면 기기가 기억하는 마지막 위치에서 지도를 시작함. 경복궁으로 떴다가 몇 초 뒤 옮겨지지 않게.
            // 이 위치는 조금 오래됐을 수 있어서, 새 위치를 받으면 그때 다시 맞춤 (위의 첫 위치 처리)
            if (coarse && !vm.cameraPlaced && !cameFromRanking) {
                // 0.5초 안에 못 받으면 기다리지 않고 경복궁에서 시작
                val last = withTimeoutOrNull(500) { locationClient.lastKnownLocation() }
                if (last != null) {
                    startAt = last.toLatLng()
                    vm.loadPlaces(last.latitude, last.longitude)
                }
            }
            settled = true
        }
        if (settled) KakaoMapView(
            Modifier.fillMaxSize(),
            startPosition = vm.lastCamera?.position ?: startAt,
            startZoom = vm.lastCamera?.zoomLevel ?: 15,
            onReady = { readyMap ->
                // 지도를 옮길 때마다 자리를 기억해 둠 (손으로 옮기든 코드로 옮기든 불림)
                // 검색한 자리를 벗어났는지도 여기서 봄 ([이 지역 재검색])
                readyMap.setOnCameraMoveEndListener { _, position, _ ->
                    vm.lastCamera = position
                    vm.cameraMoved(position.position.latitude, position.position.longitude, position.zoomLevel)
                }
                // 장소 마커를 누르면 상세를 띄움. 마커에 붙여 둔 tag(Place)로 어떤 장소인지 앎
                readyMap.setOnLabelClickListener { _, _, label ->
                    (label.tag as? Place)?.let(vm::selectPlace)
                    true
                }
                map = readyMap
            },
            onError = { mapError = it },
        )

        // 위쪽 줄. 잰 높이(guideLayout.top)에는 위아래 여백(MAP_TOP_PADDING)이 들어 있음: 길잡이는 이 높이를 그대로 쓰고(여백만큼 더 띄움),
        // 의뢰서가 뜰 때 핀을 올려 둘 틈은 여백과 [이 지역 재검색] 버튼을 뺀 자리부터 잡음 (centerLifting)
        Column(
            Modifier.align(Alignment.TopCenter).onSizeChanged { guideLayout.top = it.height }.padding(MAP_TOP_PADDING),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(MAP_TOP_SPACING),
        ) {
            // 카테고리 버튼: [전체] [유적지] [카페] ... 고른 카테고리의 마커만 지도에 보여줌
            if (ui.categories.isNotEmpty()) CategoryChips(ui.categories, ui.category, vm::selectCategory)
            // 지도를 옮기거나 확대·축소해서 검색한 범위를 벗어났을 때만 보임. 다시 검색해서 결과가 오면 사라짐
            if (ui.showResearch) ElevatedButton(
                onClick = {
                    // 지금 보고 있는 지도 한가운데를 기준으로, 화면에 보이는 범위 안에서만 다시 검색
                    map?.let { m ->
                        val camera = m.cameraPosition ?: return@let
                        vm.loadPlaces(camera.position.latitude, camera.position.longitude, visibleArea(m), camera.zoomLevel)
                    }
                },
                modifier = Modifier.onSizeChanged { researchHeight = it.height }, // 핀을 올려 둘 틈을 구할 때 이 버튼의 높이를 뺌 (centerLifting)
                enabled = map != null && !ui.loading,
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (ui.loading) "불러오는 중..." else "이 지역 재검색")
            }
            // 지도 오류나 장소 불러오기 실패 알림. 모양은 theme의 공통 알림(FloatingErrorBanner)을 씀
            // 바깥 여백 12dp는 감싸는 Column의 padding(12.dp)이 이미 주므로 여기서는 modifier를 넘기지 않음
            (mapError?.let { "지도를 불러오지 못했어요. ($it)" } ?: ui.error ?: ui.researchNotice)?.let { message ->
                FloatingErrorBanner(message)
            }
            // 결과 없음·불러오기 실패 안내: 발자국이 표지판 발치에서 멈춘 그림 + 문구 + 버튼 (MapNoticeCard).
            // 언제 띄울지는 mapNotice가 정함 (불러오는 중·확대 안내·시트·길잡이가 떠 있으면 안 띄움)
            mapNotice(ui)?.let { notice ->
                MapNoticeCard(
                    notice = notice,
                    categoryName = ui.categories.firstOrNull { it.code == ui.category }?.name,
                    message = ui.placesError,
                    onClearCategory = { vm.selectCategory(null) }, // [카테고리 해제] → [전체]
                    onRetry = vm::retryPlaces, // [다시 시도] → 마지막으로 보낸 검색을 다시 보냄
                )
            }
            locationNotice(coarse, fine, gpsOn)?.let { message ->
                Surface(shape = MaterialTheme.shapes.small, shadowElevation = 2.dp) {
                    Row(Modifier.padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(message, Modifier.weight(1f).padding(vertical = 8.dp))
                        if (!fine) TextButton(onClick = ::requestPermission) { Text(if (needSettings) "설정 열기" else "허용") }
                    }
                }
            }
        }

        // 아래쪽: [추천 퀘스트] · [내 위치] 버튼 줄, 그 아래에 진행 중인 퀘스트 띠(길잡이가 열려 있으면 길잡이 카드).
        // 아래 여백을 넉넉히 줘서 지도 오른쪽 아래의 카카오 로고를 가리지 않게 함
        Column(Modifier.align(Alignment.BottomCenter).onSizeChanged { guideLayout.bottom = it.height }.padding(bottom = 34.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                // 추천 장소 목록을 엶. 내 위치를 기준으로 받고, 내 위치를 모르면 지금 보고 있는 지도 한가운데를 기준으로 받음.
                // 둘 다 모르면(지도가 아직 안 뜸) 누를 수 없음
                ElevatedButton(
                    onClick = {
                        (myLocation?.toLatLng() ?: map?.cameraPosition?.position)?.let { vm.loadRecommended(it.latitude, it.longitude) }
                    },
                    enabled = myLocation != null || map != null,
                    colors = ButtonDefaults.elevatedButtonColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                ) {
                    Icon(PawIcon, contentDescription = null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("추천 퀘스트")
                }
                myLocation?.let { location ->
                    FloatingActionButton(
                        // 내 위치로 옮기면서 그 주변 장소도 다시 불러옴 (옮긴 뒤에 [이 지역 재검색]이 남지 않게)
                        onClick = {
                            map?.moveCamera(CameraUpdateFactory.newCenterPosition(location.toLatLng()))
                            vm.loadPlaces(location.latitude, location.longitude)
                        },
                        shape = CircleShape,
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.primary,
                    ) {
                        Icon(Icons.Default.LocationOn, contentDescription = "내 위치로 이동")
                    }
                }
            }
            // 길잡이가 열려 있으면 길잡이 카드, 아니면 진행 중인 퀘스트 띠(여러 개면 옆으로 넘겨 봄). 시트가 떠 있을 때는 둘 다 숨김
            if (guide != null && ui.selected == null) {
                QuestGuideCard(
                    progress = guide,
                    categoryName = ui.categories.firstOrNull { it.code == guide.quest.category }?.name,
                    here = myLocation,
                    canLocate = coarse,
                    canComplete = fine, // 도착 인증에는 정확한 위치가 필요함
                    // 지도는 길잡이가 맞춰 둔 그대로 두고 시트만 띄움. 시트를 닫으면 길잡이로 돌아옴
                    // (도착 인증에 성공하면 진행 중에서 빠져서 길잡이도 닫히고, 실패하면 길잡이로 돌아옴)
                    onDetail = { vm.openPlace(guide.quest.placeId, moveCamera = false) },
                    onComplete = { vm.openPlace(guide.quest.placeId, moveCamera = false) { locationClient.freshLocation() } },
                    onClose = vm::closeGuide,
                    onGiveUp = { giveUp = guide.quest },
                )
            } else if (quests.isNotEmpty() && ui.selected == null) {
                QuestPager(
                    quests = quests,
                    canComplete = fine, // 도착 인증에는 정확한 위치가 필요함
                    onOpen = vm::openGuide, // 띠를 누르면 길잡이. 장소 정보는 길잡이의 [자세히 보기]로 봄
                    onComplete = { placeId -> vm.openPlace(placeId) { locationClient.freshLocation() } },
                    onGiveUp = { giveUp = it },
                )
            }
        }
    }

    // 진행 중 띠·길잡이 카드를 꾹 눌러 띄운 포기 확인 창. 포기하면 진행 중에서 빠지고, 길잡이 중이었으면 길잡이도 닫힘
    giveUp?.let { quest ->
        GiveUpDialog(
            name = quest.name,
            onConfirm = {
                QuestStore.remove(quest.placeId)
                giveUp = null
            },
            onDismiss = { giveUp = null },
        )
    }

    ui.selected?.let { place ->
        // 내 위치에서 장소까지 거리(m). 모르면 null. [도착 완료] 막는 이유와 의뢰서 목표 첫 줄(남은 거리)에 같이 씀
        val distance = myLocation?.distanceTo(LatLng.from(place.lat, place.lng))
        // 두루마리는 새 창(ModalBottomSheet) 대신 지도 화면 안에 띄움 → 아래 탭바를 가리지 않고 탭바도 누를 수 있음 (QuestScroll.kt의 QuestScrollPanel)
        // 상세를 받은 뒤(오늘 인증해 둔 곳은 그 인증의 기록까지: scrollReady. 최대 1.5초) 화면 가운데에 맞붙은 두 막대가 나타나고,
        // 다 나타나면(appeared) 종이가 가운데에서 위아래로 펼쳐짐. 아래로 쓸기·덮개 누르기·뒤로 가기로 닫힘
        // 나타나기 시작할 때 지도도 한 번 움직여서 이 장소의 핀이 의뢰서 위쪽 틈으로 올라옴 (onAppear → 위의 scrollAppeared 처리. 틈이 넉넉할 때만)
        // 다른 장소를 열면(placeId가 바뀌면) 처음부터 다시 나타나고 펼쳐지게 key로 묶음
        key(place.placeId) {
            // 이 의뢰서가 닫히거나 다른 장소의 것으로 바뀌면, 받아 둔 윗막대 자리와 "한가운데로 옮겨 둠" 표시도 버림
            // (지도가 준비되지 않았거나 의뢰서가 나타나기 전에 닫혀서 못 쓴 채 남았더라도 다음 의뢰서에 쓰이지 않게)
            DisposableEffect(Unit) {
                onDispose {
                    scrollAppeared = null
                    centeredOn = null
                }
            }
            QuestScrollPanel(
                ready = ui.scrollReady(),
                onAppear = { rodTop -> scrollAppeared = ScrollAppeared(place.placeId, rodTop) },
                onDismiss = vm::closePlace,
            ) { appeared, closing, dragY ->
                QuestScrollSheet( // 두루마리 퀘스트 의뢰서 (QuestScroll.kt)
                    appeared = appeared,
                    closing = closing, // 닫힐 때 두 막대가 가운데로 모이며 종이를 감음
                    dragY = dragY, // 아래로 끄는 동안 위 막대가 손가락을 따라 내려오고 아래 막대가 같은 만큼 올라와 종이를 감음
                    name = place.name,
                    ui = ui,
                    blocker = ui.detail?.let { checkInBlocker(it, coarse, fine, distance) },
                    accepted = accepted.any { it.placeId == place.placeId },
                    distance = distance,
                    // 행사 장소면 종료일(availableUntil)도 같이 저장함. 종료일이 지나면 진행 중에서 빠짐 (QuestStore.dropExpired)
                    onAccept = {
                        ui.detail?.let {
                            QuestStore.accept(
                                AcceptedQuest(it.placeId, it.name, it.lat, it.lng, it.radius, it.expectedPoint, it.category, availableUntil = it.availableUntil),
                            )
                        }
                    },
                    onGiveUp = { QuestStore.remove(place.placeId) },
                    onCheckIn = { vm.checkIn(place.placeId) { locationClient.freshLocation() } },
                    onTakePhoto = ::takePhoto,
                    onShareCard = {
                        val detail = ui.detail
                        val done = ui.checkIn
                        val bonus = ui.photo // 이 시트에서 사진을 올렸으면 방금 찍은 파일(photoFile)을 카드에 넣음
                        if (detail != null && done != null) scope.launch {
                            val photo = if (bonus != null) withContext(Dispatchers.IO) { loadCardPhoto(photoFile) } else null
                            shareCard = ShareCardData(
                                detail.name, detail.category, detail.categoryName, shareCardDate(LocalDate.now()),
                                // 받은 점수 = 도착 인증 + 사진 보너스 + 임무 보너스
                                point = done.earnedPoint + (bonus?.bonusPoint ?: 0) + (bonus?.missionBonusPoint ?: 0), photo = photo,
                            )
                        }
                    },
                    onCreateUserQuest = {
                        scope.launch {
                            vm.closePlace()
                            // 시트가 빠진 화면이 한 번 그려진 뒤에 넘어감. 바로 넘어가면 탭이 바뀌는 동안 시트가 남아 비침
                            withFrameNanos { }
                            onCreateUserQuest(place.placeId)
                        }
                    },
                    // 한줄평 띠 → 그 장소의 한줄평 화면. 의뢰서는 닫지 않고 넘어가서 돌아오면 그대로 있고, 띠만 다시 받음 (아래 ON_RESUME)
                    onOpenReviews = { onOpenReviews(place.placeId, place.name) },
                    onWriteReview = vm.reviewActions::startWrite, // 인증 뒤 [한줄평 남기기] → 아래 QuestReviewEditor
                    // 연작 퀘스트 띠의 "다음: ○○ ›": 다음 목적지를 진행 중인 퀘스트로 수락하고(이미 수락한 곳이면 그대로 둠) 그 길잡이를 엶.
                    // 수락이 먼저여야 함: 길잡이는 진행 중인 퀘스트에만 떠 있고, 진행 중이 아니면 바로 닫힘 (shouldCloseGuide).
                    // openGuide가 이 의뢰서를 스스로 닫음
                    onCourseNext = {
                        ui.course.progress?.nextPlace?.let { next ->
                            acceptCourseNext(next)
                            vm.openGuide(next.placeId)
                        }
                    },
                )
            }
        }
    }

    // 방금 인증에 성공했으면 장소 시트 위에 축하 창(폭죽). 그 안에서 방금 한 방문의 한줄평 키워드를 바로 고름 (QuestReviewQuickPick.kt)
    ui.checkIn?.takeIf { ui.celebrate }?.let { done ->
        val editor = ui.review.editor
        val tagList = ui.review.tagList
        // [건너뛰기]·[좋아요], 카드 밖 누름, 뒤로 가기: 축하 창을 닫고 고르던 키워드도 버림 (나중에 의뢰서의 [한줄평 남기기]로 쓸 수 있음).
        // 보내는 중에는 닫지 않음: 남겨지면 축하 창이 알아서 닫히고(QuestReviewController.submit), 실패하면 이유가 축하 창에 보임
        val skip = {
            if (editor?.sending != true) {
                vm.celebrated()
                vm.reviewActions.closeEditor()
            }
        }
        Celebration(
            title = "퀘스트 달성!",
            // 임무 보너스를 받을 수 있으면(판정하는 임무 + 임무를 아는 서버) 같이 알려줌.
            // 칭호를 받을 수도 있는 인증이면 맨 아래에 한 줄 자리를 처음부터 잡아 두고, 새로 받았으면 "새 칭호: 카페 탐험가 Lv.1" (ui/title/)
            lines = celebrationLines(done, missionReward(ui.mission, done, ui.photo, completedToday = true, now = seoulNow()).openPoint()) +
                newTitleLines(ui.newTitles),
            onDismiss = skip,
            // 키워드 목록을 못 받았으면(한줄평을 모르는 옛 서버 등) 예전처럼 [좋아요]만 있는 축하 창
            extra = if (editor == null || tagList == null) null else {
                {
                    QuickReviewPick(
                        placeName = ui.selected?.name.orEmpty(),
                        editor = editor,
                        tags = quickPickTags(tagList, ui.review.page?.tagCounts.orEmpty()), // 이 장소에서 많이 고른 키워드를 앞에
                        maxTags = tagList.maxTags,
                        onToggle = vm.reviewActions::toggleTag,
                        onMore = vm::celebrated, // 축하 창만 닫음 → 같은 초안으로 아래의 쓰기 시트가 뜸
                        onSkip = skip,
                        onSubmit = vm.reviewActions::submit,
                    )
                }
            },
        )
    }

    // 장소 임무: 찍은 사진의 판정 결과 창 (ui/mission/). 올릴지 다시 찍을지 여기서 정함. 뒤로 가기는 창만 닫음.
    // [다시 찍기]는 창과 판정해 둔 사진을 그대로 두고 카메라만 엶 → 새로 찍으면 vm.photoTaken이 창을 닫고 새 사진을 판정함,
    // 찍지 않고 돌아오면 이 창으로 돌아와서 앞 사진을 그대로 올릴 수 있음
    ui.mission.result?.let { result ->
        val now = seoulNow()
        val reward = missionReward(ui.mission, ui.checkIn, ui.photo, completedToday = ui.detail?.isCompleted == true, now = now)
        // 그냥 올려도 받는 사진 보너스: 의뢰서의 사진 줄·[사진 올리기]와 같은 값 (QuestScroll.kt의 openPhotoBonus). 모르면 말하지 않음(0)
        val photoBonus = ui.detail?.let { openPhotoBonus(it, ui.checkIn, ui.todayEarned, ui.mission.deadline, now) } ?: 0
        MissionResultDialog(missionDialogText(result, reward, photoBonus)) { action ->
            when (action) {
                MissionDialogAction.UPLOAD -> vm.uploadJudged()
                MissionDialogAction.RETAKE -> takePhoto()
                MissionDialogAction.LATER -> vm.dismissMissionResult()
            }
        }
    }

    shareCard?.let { ShareCardDialog(it, onDismiss = { shareCard = null }) }

    // 한줄평 쓰기 시트: 의뢰서의 [한줄평 남기기]나 축하 창의 [키워드 더 보기 · 한 줄 쓰기]로 엶. 화면을 옮기지 않고 의뢰서 위에 띄움 (QuestReviewStrip.kt).
    // 축하 창이 떠 있는 동안에는 같은 초안을 축하 창이 보여 주므로 띄우지 않음
    if (!ui.celebrate) QuestReviewEditor(ui.review, vm.reviewActions)
    // 한줄평 띠로 한줄평 화면에 갔다가 돌아오면 띠를 다시 받음 (그 화면에서 한줄평을 쓰거나 지웠을 수 있음)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.reviewActions.mapResumed() }

    if (ui.showRecommended) {
        ModalBottomSheet(onDismissRequest = vm::closeRecommended) {
            val categoryNames = ui.categories.associate { it.code to it.name }
            RecommendedSheet(ui.recommended, ui.recommendedError, categoryNames, myLocation, accepted.map { it.placeId }) { placeId ->
                vm.closeRecommended()
                vm.openPlace(placeId) // 랭킹에서 장소를 골랐을 때처럼 지도를 그 장소로 옮기고 상세를 엶
            }
        }
    }

    if (showExplain) {
        AlertDialog(
            onDismissRequest = ::closeExplain,
            title = { Text("위치 권한이 필요해요") },
            text = { Text("내 주변 장소를 보여주고 도착을 인증할 때 위치를 써요. 허용하지 않아도 종로구를 둘러볼 수 있어요.") },
            confirmButton = {
                TextButton(onClick = {
                    closeExplain()
                    requestPermission()
                }) { Text("계속") }
            },
            dismissButton = { TextButton(onClick = ::closeExplain) { Text("나중에") } },
        )
    }
}

/**
 * [추천 퀘스트]를 누르면 뜨는 추천 장소 목록. 지도와 홈 화면(HomeScreen.kt)이 같이 씀.
 * sections = 추천 구역 (불러오는 중이거나 실패했으면 null). 서버가 준 순서대로 구역 제목 아래에 장소 줄을 보여줌.
 * 한 장소가 여러 구역에 나오면 구역마다 그대로 보여줌 (서버가 그렇게 설계함). categoryNames = 카테고리 코드 → 이름.
 * 장소를 누르면 onPlaceClick에 그 장소의 id를 넘김
 */
@Composable
internal fun RecommendedSheet(
    sections: List<RecommendationSection>?,
    error: String?,
    categoryNames: Map<String, String>,
    myLocation: Location?,
    acceptedIds: List<Long>,
    onPlaceClick: (placeId: Long) -> Unit,
) {
    // 구역이 많으면 화면보다 길어져서 스크롤함
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        Text(
            "추천 퀘스트",
            Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
            style = MaterialTheme.typography.headlineMedium,
        )
        when {
            error != null -> Text(error, Modifier.padding(horizontal = 24.dp), color = MaterialTheme.colorScheme.error)
            sections == null -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
            sections.all { it.places.isEmpty() } -> Text("추천할 장소가 아직 없어요.", Modifier.padding(horizontal = 24.dp))
            else -> sections.filter { it.places.isNotEmpty() }.forEach { section ->
                // 구역 제목(예: "20대 남성 인기", "카페", "뽈뽈 추천")을 작은 머리글로
                Text(
                    section.title,
                    Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 2.dp),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                section.places.forEach { place -> RecommendedRow(place, categoryNames, myLocation, acceptedIds, onPlaceClick) }
            }
        }
    }
}

/** 추천 목록 시트의 장소 한 줄. 설명 대신 꼬리표(배지 + 카테고리 이름)를 붙임 */
@Composable
private fun RecommendedRow(
    place: RecommendedPlace,
    categoryNames: Map<String, String>,
    myLocation: Location?,
    acceptedIds: List<Long>,
    onPlaceClick: (placeId: Long) -> Unit,
) = QuestRow(
    name = place.name,
    sub = "", // 설명 대신 꼬리표를 보여줌
    tags = questTags(place.badges, place.isHot, categoryNames[place.category]),
    trailing = when {
        place.isCompleted -> "인증 완료"
        place.placeId in acceptedIds -> "진행 중"
        else -> "${place.expectedPoint}점"
    },
    // 내 위치를 알 때만 거리를 보여줌
    trailingSub = myLocation?.let { distanceText(it.distanceTo(LatLng.from(place.lat, place.lng))) },
    onClick = { onPlaceClick(place.placeId) },
    category = place.category, // 왼쪽 아이콘 색
)

/** 진행 중인 퀘스트 하나의 지금 상태. distance = 내 위치에서의 거리(m, 모르면 null), arrived = 인증 반경 안인지 */
internal data class QuestProgress(val quest: AcceptedQuest, val distance: Float?, val arrived: Boolean)

/**
 * 진행 중인 퀘스트마다 거리와 도착 여부를 붙임. 최근에 수락한 것이 맨 앞.
 * 내 위치를 모르면(distanceTo = null) 거리 없이 "도착 전"으로 봄
 */
internal fun questProgresses(quests: List<AcceptedQuest>, distanceTo: ((AcceptedQuest) -> Float)?): List<QuestProgress> =
    quests.reversed().map { quest ->
        val distance = distanceTo?.invoke(quest)
        QuestProgress(quest, distance, arrived = distance != null && distance <= quest.radius)
    }

/** 위와 같음. 내 위치(here)로 거리를 잼. 지도와 홈 화면이 같이 씀 */
internal fun questProgresses(quests: List<AcceptedQuest>, here: Location?): List<QuestProgress> =
    questProgresses(quests, distanceTo = here?.let { { quest: AcceptedQuest -> it.distanceTo(LatLng.from(quest.lat, quest.lng)) } })

/** 반경 밖으로 이만큼(m) 더 나가야 "떠났다"고 봄. GPS가 반경 경계에서 흔들릴 때 진동이 되풀이되지 않게 */
private const val LEAVE_MARGIN_M = 50

/** 도착했다고 이미 진동으로 알린 퀘스트(placeId). 지도와 홈을 오가도 다시 울리지 않게 화면 밖에 둠 */
private val notifiedArrivals = mutableSetOf<Long>()

/**
 * 진행 중인 퀘스트의 인증 반경 안에 새로 들어왔는지. notified = 이미 알린 곳(여기서 고쳐 씀).
 * 반경에서 LEAVE_MARGIN_M 넘게 벗어났다가 다시 들어오면 또 알림. 내 위치를 모를 때는 아무것도 안 함
 */
internal fun hasNewArrival(notified: MutableSet<Long>, quests: List<QuestProgress>): Boolean {
    if (quests.any { it.distance == null }) return false
    // 완료·포기했거나 충분히 벗어난 곳은 잊음
    notified.retainAll(quests.filter { it.distance!! <= it.quest.radius + LEAVE_MARGIN_M }.map { it.quest.placeId }.toSet())
    return notified.addAll(quests.filter { it.arrived }.map { it.quest.placeId })
}

/**
 * 진행 중인 퀘스트 장소에 도착하면(인증 반경 안에 들어오면) 짧게 두 번 진동함. 지도와 홈 화면이 같이 씀.
 * ponytail: 이 화면들이 보이는 동안에만 위치를 받아서, 화면을 끄거나 다른 앱을 보는 중에는 울리지 않음.
 * 그때도 알리려면 지오펜싱 + 알림(백그라운드 위치 권한)으로 옮기기
 */
@Composable
internal fun ArrivalVibration(quests: List<QuestProgress>) {
    val context = LocalContext.current
    LaunchedEffect(quests) {
        if (!hasNewArrival(notifiedArrivals, quests)) return@LaunchedEffect
        // 0.2초 울림, 0.12초 쉼, 0.2초 울림. -1 = 되풀이하지 않음
        context.getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 200, 120, 200), -1))
    }
}

/** 진행 중인 퀘스트의 상태 한 줄. 지도의 진행 중 띠와 홈 화면이 같이 씀 */
internal fun questStatus(progress: QuestProgress): String = when {
    progress.arrived -> "도착했어요!"
    progress.distance != null -> "여기서 ${distanceText(progress.distance)}"
    else -> "도착하면 완료할 수 있어요"
}

/** 진행 중 띠의 둘째 줄. 여러 개면 몇 번째인지도 보여줌. 예: "진행 중 · 여기서 350m · 1/3", "도착했어요!" */
internal fun questPagerSub(progress: QuestProgress, page: Int, count: Int): String = listOfNotNull(
    if (progress.arrived) null else "진행 중",
    questStatus(progress),
    if (count > 1) "${page + 1}/$count" else null,
).joinToString(" · ")

/**
 * 지도 아래의 진행 중인 퀘스트 띠. 여러 개를 수락했으면 옆으로 밀어서 넘겨 봄 (다음 띠가 오른쪽에 살짝 보임).
 * 도착한 곳은 보라색으로 바뀌고 [도착 완료]가 생김.
 *   canComplete = 정확한 위치 권한이 있는지. 없으면 [도착 완료]를 안 보여줌 (띠를 눌러 길잡이 카드에서 이유를 봄)
 *   onOpen      = 띠를 누름 → 그 퀘스트의 길잡이 카드를 엶 (ui/guide/)
 *   onComplete  = [도착 완료]를 누름 → 그 장소를 열면서 도착 인증까지 함
 *   onGiveUp    = 띠를 꾹 누름 → 포기 확인 창 (ui/guide/QuestGiveUp.kt). 옆으로 밀기는 다음 띠로 넘기는 데 써서 포기는 꾹 누르기만
 */
@Composable
private fun QuestPager(
    quests: List<QuestProgress>,
    canComplete: Boolean,
    onOpen: (placeId: Long) -> Unit,
    onComplete: (placeId: Long) -> Unit,
    onGiveUp: (AcceptedQuest) -> Unit,
) {
    val pager = rememberPagerState { quests.size }
    // 도착한 곳이 생기면 그 띠로 넘겨 줌
    val arrivedAt = quests.indexOfFirst { it.arrived }
    LaunchedEffect(arrivedAt) { if (arrivedAt >= 0) pager.animateScrollToPage(arrivedAt) }

    HorizontalPager(
        state = pager,
        // 위아래 여백은 그림자가 잘리지 않게. 띠 사이 간격이 양옆 여백보다 좁아서 다음 띠가 살짝 보임
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        pageSpacing = 6.dp,
        key = { quests.getOrNull(it)?.quest?.placeId ?: it },
    ) { page ->
        val progress = quests.getOrNull(page) ?: return@HorizontalPager // 넘기는 도중에 퀘스트가 줄어든 순간
        val arrived = progress.arrived
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = if (arrived) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
            shadowElevation = 4.dp,
        ) {
            Row(
                // 누르기와 꾹 누르기를 Surface 안쪽에 둬서 눌림 효과가 둥근 모서리 밖으로 나가지 않게
                Modifier
                    .combinedClickable(onClick = { onOpen(progress.quest.placeId) }, onLongClick = { onGiveUp(progress.quest) })
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PawAvatar(if (arrived) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primaryContainer, 40.dp)
                Column(Modifier.weight(1f)) {
                    Text(progress.quest.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(questPagerSub(progress, page, quests.size), style = MaterialTheme.typography.bodySmall)
                }
                if (arrived && canComplete) ArriveButton(onClick = { onComplete(progress.quest.placeId) }, onPrimary = true)
            }
        }
    }
}

/** 작은 [도착 완료] 버튼. 지도의 진행 중 띠와 홈 화면이 같이 씀. onPrimary = 보라색 바탕 위에 놓임(흰 버튼으로 그림) */
@Composable
internal fun ArriveButton(onClick: () -> Unit, onPrimary: Boolean = false) {
    Button(
        onClick = onClick,
        colors = if (!onPrimary) ButtonDefaults.buttonColors() else ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.primary,
        ),
        contentPadding = PaddingValues(horizontal = 14.dp),
    ) {
        Icon(Icons.Default.Check, contentDescription = null, Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text("도착 완료")
    }
}

/**
 * 퀘스트 줄의 작은 꼬리표. 장소 시트의 분류 칩과 같은 색이고, Surface가 글자색을 바탕색에 맞춰 줌.
 * 이 파일의 Color는 마커를 그리는 android.graphics.Color라서 Compose 색은 전체 이름으로 적음
 */
@Composable
private fun QuestTag(text: String, color: androidx.compose.ui.graphics.Color) = Surface(color = color, shape = CircleShape) {
    Text(text, Modifier.padding(horizontal = 8.dp, vertical = 2.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1)
}

/**
 * 퀘스트 완료 축하 창의 내용. 사진 보너스가 남아 있으면 같이 알려줌.
 *   missionPoint = 임무를 해낸 사진을 올리면 받을 임무 보너스 (ui/mission/). 받을 수 없으면 0이고 그 줄이 없음. 재방문도 받을 수 있음
 */
internal fun celebrationLines(done: CompletionResponse, missionPoint: Int = 0): List<String> = listOfNotNull(
    "${if (done.isFirstVisit) "첫 방문" else "재방문"} ${done.earnedPoint}점을 받았어요!",
    if (done.photoBonusPoint > 0) "사진을 올리면 ${done.photoBonusPoint}점을 더 받아요." else null,
    when {
        missionPoint <= 0 -> null
        done.photoBonusPoint > 0 -> "임무까지 해내면 ${missionPoint}점을 더 받아요."
        else -> "임무 사진을 올리면 ${missionPoint}점을 더 받아요."
    },
)

/**
 * [사진 올리기] 버튼 글자. 방금 완료한 퀘스트에 보너스가 남아 있으면 점수를 같이 보여줌.
 *   judging      = 찍은 사진을 휴대폰에서 보는 중 (장소 임무 판정, ui/mission/)
 *   missionPoint = 임무를 해낸 사진을 올리면 받을 임무 보너스. 받을 수 없으면 0.
 *                  사진 보너스와 같이 받을 수 있으면 둘을 더해 "최대"로 보여줌 (임무는 해내야 받으니까)
 *   photoPoint   = 그냥 올려도 받는 사진 보너스. 안 넘기면 방금 한 인증이 준 값(done.photoBonusPoint)이고, 의뢰서는 사진 줄의 점수와 같은 값을 넘김
 *                  (QuestScroll.kt의 openPhotoBonus: 오늘 인증해 둔 곳을 다시 열었어도 그 인증이 첫 방문이고 1시간 전이면 50점. 모르면 0이라 점수를 말하지 않음)
 */
internal fun photoButtonText(
    done: CompletionResponse?,
    uploading: Boolean,
    judging: Boolean = false,
    missionPoint: Int = 0,
    photoPoint: Int = done?.photoBonusPoint ?: 0,
): String = when {
    judging -> "뽈뽈이 사진을 보는 중…"
    uploading -> "사진 올리는 중..."
    photoPoint > 0 && missionPoint > 0 -> "사진 올리고 최대 +${photoPoint + missionPoint}점 받기"
    photoPoint > 0 -> "사진 올리고 +${photoPoint}점 받기"
    missionPoint > 0 -> "임무 사진 올리고 +${missionPoint}점 받기"
    else -> "사진 올리기"
}

/** 꼬리표 색 종류. 뽈뽈 추천 = tertiary(노랑), 인기 = secondary, 카테고리 = primary (장소 시트의 분류 칩과 같은 색) */
internal enum class TagKind { CURATED, POPULAR, CATEGORY }

/** 퀘스트 줄·장소 시트에 붙이는 꼬리표 하나 */
internal data class RowTag(val text: String, val kind: TagKind)

/** 뽈뽈 추천 꼬리표 글자. 배지를 안 주는 옛 서버 응답(isHot만 있음)일 때 씀 */
internal const val HOT_LABEL = "뽈뽈 추천" // QuestScroll.kt도 씀

/** 추천 근거 배지를 꼬리표로. 관심 카테고리 배지는 카테고리 이름이라 카테고리 색, 모르는 종류는 인기 색 */
internal fun badgeTag(badge: Badge): RowTag = RowTag(
    badge.label,
    when (badge.type) {
        "CURATED" -> TagKind.CURATED
        "INTEREST" -> TagKind.CATEGORY
        else -> TagKind.POPULAR
    },
)

/**
 * 추천 목록 한 줄의 꼬리표: 배지 전부(서버가 준 순서) 뒤에 카테고리 이름.
 * 배지 label이 카테고리 이름과 같으면(관심 카테고리 배지) 카테고리 꼬리표는 겹치니 뺌. 카테고리 이름을 모르면(null)도 뺌.
 * 배지를 안 주는 옛 서버면 전처럼 isHot으로 "뽈뽈 추천"을 맨 앞에 붙임
 */
internal fun questTags(badges: List<Badge>, isHot: Boolean, categoryName: String?): List<RowTag> {
    val tags = badges.map(::badgeTag)
    val hot = if (isHot && tags.none { it.kind == TagKind.CURATED }) listOf(RowTag(HOT_LABEL, TagKind.CURATED)) else emptyList()
    val category = categoryName?.takeIf { name -> tags.none { it.text == name } }?.let { RowTag(it, TagKind.CATEGORY) }
    return hot + tags + listOfNotNull(category)
}

/**
 * 장소 시트에 분류 칩 옆에 붙일 배지. 분류 칩(카테고리 이름)과 "뽈뽈 추천" 칩은 이미 있어서 겹치는 배지는 뺌.
 * 근거가 없으면 빈 목록
 */
internal fun detailBadgeTags(detail: PlaceDetail): List<RowTag> = detail.badges
    .filterNot { it.label == detail.categoryName || (detail.isHot && it.type == "CURATED") }
    .map(::badgeTag)

/** 꼬리표 색. Surface가 글자색을 바탕색에 맞춰 줌 */
@Composable
internal fun TagKind.color(): ComposeColor = when (this) { // QuestScroll.kt도 씀
    TagKind.CURATED -> MaterialTheme.colorScheme.tertiaryContainer
    TagKind.POPULAR -> MaterialTheme.colorScheme.secondaryContainer
    TagKind.CATEGORY -> MaterialTheme.colorScheme.primaryContainer
}

/** 퀘스트 줄 왼쪽 장소 아이콘 크기. 포인트 내역 아이콘(VISIT_ICON_BOX)과 같은 48dp */
internal val PLACE_ICON_SIZE = 48.dp
/**
 * 퀘스트 한 줄: 동그라미 | 이름 + 꼬리표 + 설명 | 오른쪽 값(+ 작은 글자)이나 버튼. 추천 목록과 홈 화면(HomeScreen.kt)이 같이 씀.
 * 꼬리표(tags)는 추천 장소에만 붙임(예: "20대 남성 인기", "뽈뽈 추천", "카페"). 많으면 다음 줄로 넘어감.
 * 설명(sub)이 비어 있으면 그 줄은 안 그림
 */
@OptIn(ExperimentalLayoutApi::class) // FlowRow
@Composable
internal fun QuestRow(
    name: String,
    sub: String,
    trailing: String,
    onClick: () -> Unit,
    tags: List<RowTag> = emptyList(),
    trailingSub: String? = null,
    done: Boolean = false, // 오늘 인증한 곳이면 발바닥 대신 체크
    horizontalPadding: Dp = 24.dp,
    category: String = "", // 장소 카테고리 코드. 왼쪽 아이콘(PlaceIcon) 색을 정함
    action: (@Composable () -> Unit)? = null, // 있으면 오른쪽 값 대신 이것을 그림 (홈의 [도착 완료])
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = horizontalPadding, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (done) {
            // 인증한 곳: 장소 아이콘(PlaceIcon)과 같은 48dp 둥근 네모 안에 체크
            Box(
                Modifier.size(PLACE_ICON_SIZE).clip(MaterialTheme.shapes.medium).background(BbolPastels[3]),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        } else {
            // 카테고리 색 둥근 네모 + 발바닥 (theme/Paw.kt). 포인트 내역·활동 일지와 같은 모양
            PlaceIcon(category, PLACE_ICON_SIZE)
        }
        Column(Modifier.weight(1f)) {
            Text(
                name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (tags.isNotEmpty()) {
                FlowRow(
                    Modifier.padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    tags.forEach { QuestTag(it.text, it.kind.color()) }
                }
            }
            if (sub.isNotEmpty()) Text(
                // 한글은 글자 사이 아무 데서나 줄이 바뀌어서 "않았어/요"처럼 끊김.
                // 붙어 있는 글자 사이마다 줄바꿈 금지 문자(U+2060)를 넣어 띄어쓰기에서만 줄이 바뀌게 함
                sub.replace(Regex("(?<=\\S)(?=\\S)"), "\u2060"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (action != null) action() else Column(horizontalAlignment = Alignment.End) {
            Text(trailing, style = MaterialTheme.typography.titleMedium)
            trailingSub?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** 거리(m)를 화면에 보여줄 글자로. 1km부터는 km로 바꿈. 예: "350m", "1.2km" */
internal fun distanceText(meters: Float): String =
    if (meters < 1000) "${meters.toInt()}m" else "${"%.1f".format(meters / 1000)}km"

/** 사진 보너스 점수. 인증 전에는 서버가 주지 않아서 명세에 적힌 값을 그대로 씀 (홈 화면도 같이 씀) */
internal const val PHOTO_BONUS_POINT = 50

/** 바텀시트의 점수 문구. 예: "첫 방문 300점 + 사진 보너스 50점", "재방문 150점" */
internal fun pointText(detail: PlaceDetail): String = when {
    detail.isCompleted -> "오늘 인증 완료"
    detail.visitedBefore -> "재방문 ${detail.expectedPoint}점"
    else -> "첫 방문 ${detail.expectedPoint}점" + if (detail.photoBonusAvailable) " + 사진 보너스 ${PHOTO_BONUS_POINT}점" else ""
}

/**
 * [사진 올리기] 아래의 안내 한 문장. done = 이 시트에서 방금 한 인증. 전에 인증해 둔 장소를 연 것이면 null.
 *   missionPoint = 임무를 해낸 사진을 올리면 받을 임무 보너스 (ui/mission/). 받을 수 없으면(판정 없는 임무, 1시간이 지남, 옛 서버) 0
 * 점수는 목표 줄과 버튼 글자에 이미 나오므로 여기에는 기한만 남김 (12-10: 글이 많다는 의견으로 줄임).
 *   다시 연 장소            첫 방문 인증이었으면 1시간이 지난 뒤에는 서버가 사진을 받지 않음 → 그 기한을 알림.
 *                         첫 방문이었는지는 일지의 점수로 가릴 수 있을 때도 있지만(QuestScroll.kt의 reopenedFirstVisit) 모를 때와 같은 글을 씀
 *   방금 인증, 받을 점수 있음  사진 보너스(첫 방문)와 임무 보너스 모두 인증하고 1시간 안에 올려야 받음
 *   그 밖                   재방문이고 받을 임무 보너스도 없음: 기한 없이 올릴 수 있음
 */
internal fun photoHint(done: CompletionResponse?, missionPoint: Int = 0): String = when {
    done == null -> "첫 방문 사진은 인증 뒤 1시간 안에만 올릴 수 있어요."
    done.photoBonusPoint > 0 || missionPoint > 0 -> "1시간 안에 올려야 점수를 받아요."
    else -> "사진을 올리면 활동 일지에 남아요."
}

/**
 * [도착 완료]를 누를 수 없는 이유. 누를 수 있으면 null.
 * distance = 내 위치에서 장소까지의 거리(m). 내 위치를 아직 모르면 null
 * 오늘 이미 인증한 곳의 이유는 의뢰서에 보이지 않음: 그런 곳에는 [도착 완료]를 아예 그리지 않음 (QuestScroll.kt의 questAction).
 * 버튼을 다시 그리게 되더라도 눌리지 않게 이유는 그대로 돌려줌
 */
internal fun checkInBlocker(detail: PlaceDetail, coarse: Boolean, fine: Boolean, distance: Float?): String? = when {
    detail.isCompleted -> "오늘은 이미 인증했어요. 내일 다시 인증할 수 있어요."
    !coarse -> "위치 권한을 허용하면 도착을 인증할 수 있어요."
    !fine -> "정확한 위치를 허용해야 도착을 인증할 수 있어요."
    distance == null -> "내 위치를 찾고 있어요."
    // 남은 거리는 의뢰서의 목표 줄("도착하기 · 남은 거리 420m")에 이미 보이므로 여기서는 빼고, 얼마나 가까이 와야 하는지만 알려줌
    distance > detail.radius -> "${detail.radius}m 안으로 오면 완료할 수 있어요."
    else -> null
}

/**
 * 도착 인증·사진 업로드가 실패했을 때 보여줄 문구.
 * 서버 문구는 앱과 말투가 달라서("~습니다"), 서버가 거절한 이유는 앱 말투로 바꿈. 그 밖의 실패는 받은 문구 그대로
 */
internal fun rejectMessage(e: Throwable?): String? = when ((e as? ApiException)?.code) {
    "COMPLETION4001" -> "장소의 인증 반경 밖에 있어요. 조금 더 가까이 가서 다시 시도해 주세요."
    "COMPLETION4002" -> "위치가 정확하게 잡히지 않았어요. 실외로 나가서 다시 시도해 주세요."
    "COMPLETION4003" -> "모의 위치로는 도착을 인증할 수 없어요."
    "COMPLETION409" -> "오늘은 이미 인증했어요. 내일 다시 인증할 수 있어요."
    "COMPLETION4031" -> "온보딩을 마쳐야 도착을 인증할 수 있어요."
    "COMPLETION4004" -> "인증한 지 1시간이 지나서 사진을 올릴 수 없어요."
    "COMPLETION4091" -> "이 인증에는 이미 사진을 올렸어요."
    "PLACE404" -> PLACE_GONE_MESSAGE // 도착 인증을 보냈더니 없는 장소 (서버 문구 "존재하지 않는 장소" 대신)
    else -> e?.message
}

/** 진행 중인 퀘스트의 장소가 서버에서 없어져서 진행 중에서 뺐을 때의 안내 (MapViewModel.detailFailure) */
internal const val QUEST_GONE_MESSAGE = "기간이 끝났거나 없어진 장소라 진행 중에서 뺐어요."

/** 도착 인증을 보낸 장소가 서버에서 없어졌는데 진행 중인 퀘스트는 아니라서 뺄 것이 없을 때의 안내 (rejectMessage). QUEST_GONE_MESSAGE와 같은 말투 */
internal const val PLACE_GONE_MESSAGE = "기간이 끝났거나 없어진 장소예요."

/**
 * 장소 상세(GET /places/{placeId})를 못 불러왔을 때, 그 장소를 진행 중인 퀘스트에서 빼야 하는지.
 * 서버가 "없는 장소"(PLACE404: 행사 기간이 끝났거나 내려간 장소)라고 답했고, 그 장소가 진행 중일 때만 true.
 * 인터넷이 끊겼거나(NETWORK) 서버 오류(COMMON500 등)면 장소가 없어진 게 아니라서 false → 진행 중인 퀘스트를 잃지 않음
 *   acceptedIds = 진행 중인 퀘스트의 장소 id들 (QuestStore)
 */
internal fun questPlaceGone(e: Throwable?, placeId: Long, acceptedIds: Collection<Long>): Boolean =
    (e as? ApiException)?.code == "PLACE404" && placeId in acceptedIds

/**
 * 도착 인증에 성공한 장소의 핀을 회색(오늘 인증 완료)으로 바꿈.
 * 검색 결과(places)뿐 아니라 상세를 연 장소(selected)도 바꿈: 목록·길잡이·파티 [지도에서 보기]로 연 먼 장소는 검색 결과에 없어서
 * selected가 그대로 핀이 됨 (withSelected, ui/guide/QuestGuide.kt)
 */
internal fun MapUiState.markedCompleted(placeId: Long): MapUiState = copy(
    places = places.map { if (it.placeId == placeId) it.copy(isCompleted = true) else it },
    selected = selected?.let { if (it.placeId == placeId) it.copy(isCompleted = true) else it },
)

/**
 * 도착 인증에 성공했을 때 지도 화면에 바로 반영할 것: 그 장소의 회색 핀(markedCompleted)과,
 * 떠 있는 의뢰서의 연작 퀘스트 띠 진행률(그 장소가 코스 장소면 가 본 곳으로. ui/course/의 CourseProgress.afterVisit)
 */
internal fun MapUiState.afterCheckIn(placeId: Long): MapUiState = markedCompleted(placeId).let { it.copy(course = it.course.afterVisit(placeId)) }

/** 다시 시도해도 사진을 올릴 수 없는 거절인지 (마감이 지났거나 이미 올림) */
internal fun photoClosed(e: Throwable?): Boolean = when ((e as? ApiException)?.code) {
    "COMPLETION4004", "COMPLETION4091" -> true
    else -> false
}

/**
 * 이 인증에 사진이 이미 올라가 있어서 거절된 것인지 (COMPLETION4091).
 * 앞서 올린 것이 서버에는 닿았는데 응답만 못 받고 다시 올렸을 때 옴 → 실패가 아니라 "올린 것"으로 봄 (MapUiState.photoAlready)
 */
internal fun photoAlreadyUploaded(e: Throwable?): Boolean = (e as? ApiException)?.code == "COMPLETION4091"

/** 지도 위에 띄울 위치 안내 문구. 안내할 게 없으면 null */
internal fun locationNotice(coarse: Boolean, fine: Boolean, gpsOn: Boolean): String? = when {
    !coarse -> "위치 권한이 없어서 종로구를 둘러보고 있어요."
    !fine -> "대략적인 위치만 허용돼 있어요. 도착 인증을 하려면 정확한 위치가 필요해요."
    !gpsOn -> "기기의 위치(GPS)가 꺼져 있어요. 켜면 내 위치를 볼 수 있어요."
    else -> null
}

internal fun Context.granted(permission: String) =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

private fun Location.toLatLng(): LatLng = LatLng.from(latitude, longitude)

/** 내 위치를 이 시간 안에 못 받으면 "찾지 못했어요"로 봄 */
private const val LOCATION_TIMEOUT_MS = 10_000L

/**
 * 홈 화면이 받는 내 위치와 위치 권한·기기 위치 상태.
 *   coarse/fine = 대략적인 위치 이상 / 정확한 위치 허용, gpsOn = 기기 위치(GPS)가 켜져 있음
 *   location = 마지막으로 받은 내 위치. 새 위치를 받기 전에는 기기가 기억하는 마지막 위치(fresh = false). 모르면 null
 *   timedOut = 권한이 있는데 LOCATION_TIMEOUT_MS 안에 위치를 하나도 못 받음
 */
internal data class MyLocationState(
    val coarse: Boolean = false,
    val fine: Boolean = false,
    val gpsOn: Boolean = true,
    val location: Location? = null,
    val fresh: Boolean = false,
    val timedOut: Boolean = false,
) {
    /** 진행 중인 퀘스트의 도착 판정에 쓰는 위치. 대략적인 위치나 기기가 기억하던 옛 위치로는 도착을 판정하지 않음 */
    val precise: Location? get() = location?.takeIf { fine && fresh }
}

/**
 * 화면이 보이는 동안 주기적으로(기본 5초마다) 받는 내 위치 (여기서는 권한을 요청하지 않음). 대략적인 위치만 허용돼도 받음.
 * 화면이 다시 보일 때마다(resume)와 retryKey가 바뀔 때 권한·기기 위치를 다시 확인하고 처음부터 다시 받음.
 * 홈 화면이 내 주변 추천과 진행 중인 퀘스트 도착 판정(precise)에 씀. 지도 화면은 권한 안내까지 해야 해서 따로 받음 (MapScreen)
 *   priority   = 위치 정확도 (Priority.PRIORITY_...). 기본은 GPS까지 쓰는 고정밀: 도착 판정에 필요함
 *   intervalMs = 위치를 받는 주기(ms). 기본 5초
 * 마이페이지의 주변 도감은 2km 범위만 알면 돼서 배터리를 덜 쓰는 값(균형 정확도, 30초)으로 부름 (ui/mypage/MyPageScreen.kt)
 */
@SuppressLint("MissingPermission") // 권한이 있을 때만 요청함
@Composable
internal fun rememberMyLocation(
    retryKey: Int = 0,
    priority: Int = Priority.PRIORITY_HIGH_ACCURACY,
    intervalMs: Long = 5000,
): MyLocationState {
    val context = LocalContext.current
    var state by remember { mutableStateOf(MyLocationState()) }
    LifecycleResumeEffect(retryKey, priority, intervalMs) {
        val coarse = context.granted(Manifest.permission.ACCESS_COARSE_LOCATION)
        state = state.copy(
            coarse = coarse,
            fine = context.granted(Manifest.permission.ACCESS_FINE_LOCATION),
            gpsOn = LocationManagerCompat.isLocationEnabled(context.getSystemService(LocationManager::class.java)),
            timedOut = false,
        )
        val client = LocationServices.getFusedLocationProviderClient(context)
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let { state = state.copy(location = it, fresh = true, timedOut = false) }
            }
        }
        val handler = Handler(Looper.getMainLooper())
        if (coarse) {
            // 새 위치를 받기 전에 기기가 기억하는 마지막 위치부터 씀 (GPS가 꺼져 있거나 실내여도 추천을 바로 보여주게)
            client.lastLocation.addOnSuccessListener { last ->
                if (last != null && state.location == null) state = state.copy(location = last, timedOut = false)
            }
            val request = LocationRequest.Builder(priority, intervalMs).build()
            client.requestLocationUpdates(request, callback, Looper.getMainLooper())
            handler.postDelayed({ if (state.location == null) state = state.copy(timedOut = true) }, LOCATION_TIMEOUT_MS)
        }
        onPauseOrDispose {
            client.removeLocationUpdates(callback)
            handler.removeCallbacksAndMessages(null)
        }
    }
    return state
}

/** 기기가 기억하고 있는 마지막 위치. 새로 재지 않아서 바로 돌아옴. 없으면 null */
@SuppressLint("MissingPermission") // 위치 권한이 있을 때만 부름
private suspend fun FusedLocationProviderClient.lastKnownLocation(): Location? = suspendCancellableCoroutine { continuation ->
    lastLocation.addOnCompleteListener { task -> continuation.resume(task.takeIf { it.isSuccessful }?.result) }
}

/** 지금 위치를 새로 받음. 10초 안에 못 받으면 null */
@SuppressLint("MissingPermission") // [도착 완료]는 정확한 위치 권한이 있을 때만 누를 수 있음
private suspend fun FusedLocationProviderClient.freshLocation(): Location? = suspendCancellableCoroutine { continuation ->
    val request = CurrentLocationRequest.Builder()
        .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
        .setMaxUpdateAgeMillis(0) // 0 = 몇 초 전에 받아 둔 위치를 다시 쓰지 않음 (기본값은 다시 씀)
        .setDurationMillis(10_000)
        .build()
    getCurrentLocation(request, null)
        .addOnCompleteListener { task -> continuation.resume(task.takeIf { it.isSuccessful }?.result) }
}

private fun Location.distanceTo(point: LatLng): Float =
    FloatArray(1).also { Location.distanceBetween(latitude, longitude, point.latitude, point.longitude, it) }[0]

/** 내 위치에 파란 점을 표시. 이미 있으면 옮기기만 함 */
/**
 * 지금 지도 화면에 보이는 범위(네 모서리의 위경도). 지도 크기를 아직 모르거나 좌표를 못 구하면 null이고,
 * 그때 [이 지역 재검색]은 고정 반경(SEARCH_RADIUS_M)으로 찾음
 */
private fun visibleArea(map: KakaoMap): VisibleArea? {
    val vp = map.viewport ?: return null
    if (vp.width() <= 0 || vp.height() <= 0) return null
    val corners = listOf(vp.left to vp.top, vp.right to vp.top, vp.left to vp.bottom, vp.right to vp.bottom)
        .map { (x, y) -> map.fromScreenPoint(x, y)?.let { GeoPoint(it.latitude, it.longitude) } ?: return null }
    return VisibleArea.of(corners)
}

/**
 * 의뢰서가 뜬 장소의 핀을 의뢰서 위쪽 틈에 보이게 할 지도 한가운데 (규칙은 ScrollPinLift.kt의 pinLift). 확대 정도와 지도 방향은 그대로 두고 옮길 자리만 구함.
 * 옮기지 않으면 null: 틈이 모자람, 핀이 이미 틈 안에 온전히 보임, 지도 크기나 좌표를 못 구함 (부르는 쪽은 조용히 건너뜀).
 *   spot     = 장소의 좌표 (핀의 뾰족한 끝이 가리키는 곳)
 *   pin      = 그 핀의 높이(dp, liftPin)
 *   slotTop  = 틈의 위 끝(px): 지도 위쪽 줄(카테고리 버튼, 안내)의 내용이 끝나는 자리
 *   rodTop   = 틈의 아래 끝(px): 다 펼쳐진 의뢰서 윗막대의 위 끝 (QuestScrollPanel의 onAppear)
 *   centered = 핀이 화면 한가운데에 있는 것으로 보고 계산함: 목록에서 열어 지도를 그 장소 한가운데로 옮겼거나 곧 옮길 때.
 *              방금 옮긴 것이 지도에 아직 반영되지 않았을 수 있어서 핀의 화면 자리를 지도에 묻지 않음.
 *              false면 지금 핀의 화면 자리를 지도에 물음 (지도에서 핀을 눌러 열었을 때. 좌우 자리는 그대로 두고 세로로만 옮김)
 * 화면 자리는 지도 뷰 기준 px. 지도 뷰는 지도 화면을 꽉 채우므로(KakaoMapView의 fillMaxSize) slotTop·rodTop과 같은 좌표이고, 지도의 한가운데는 뷰의 한가운데
 */
private fun liftedCenter(map: KakaoMap, spot: LatLng, pin: LiftPin, slotTop: Float, rodTop: Float, density: Float, centered: Boolean): LatLng? {
    val vp = map.viewport ?: return null
    if (vp.width() <= 0 || vp.height() <= 0) return null
    val cx = vp.centerX()
    val cy = vp.centerY()
    val (pinX, pinY) = if (centered) cx to cy else map.toScreenPoint(spot)?.let { it.x to it.y } ?: return null
    val dy = pinLift(slotTop, rodTop, pin.now * density, pin.room * density, pinY.toFloat(), PIN_SLOT_MARGIN_DP * density) ?: return null
    // 핀 끝을 (pinX, pinY + dy)에 두면 화면 한가운데는 핀에서 화면으로 (cx − pinX, cy − (pinY + dy))만큼 떨어진 곳.
    // 그 화면 거리가 위경도로 얼마인지를 지금 화면에서 잼: 한가운데와, 한가운데에서 그만큼 떨어진 점의 위경도 차이.
    // 확대 정도와 방향이 같으면 지도가 어디를 보고 있든 이 차이는 같으므로, 차이만 장소 좌표에 더함 (지금 지도가 보고 있는 자리 자체는 쓰지 않음)
    // 지도를 기울여(tilt) 놨으면 화면 위아래의 축척이 달라서 조금 어긋날 수 있음
    val center = map.fromScreenPoint(cx, cy) ?: return null
    // 잴 점이 화면 밖이면 null: 핀이 화면 밖에 있을 때 (눌러서 연 핀은 화면 안에 있어서 늘 화면 안의 점이 됨)
    val away = map.fromScreenPoint(2 * cx - pinX, 2 * cy - (pinY + dy).roundToInt()) ?: return null
    // 두 점을 재는 사이에 지도가 움직였으면(방금 옮긴 것이 그 사이에 반영됨) 두 점이 서로 다른 화면에서 잰 것이라 차이가 엉뚱해짐 → 옮기지 않음
    if (map.fromScreenPoint(cx, cy) != center) return null
    return LatLng.from(spot.latitude + away.latitude - center.latitude, spot.longitude + away.longitude - center.longitude)
}

private fun showMyLocation(map: KakaoMap, position: LatLng, density: Float) {
    val manager = map.labelManager ?: return
    // 장소 마커와 다른 레이어에 둬야 재검색할 때 같이 지워지지 않음.
    // zOrder가 클수록 위에 그려짐. 레이어 기본값이 10001이라서 장소 마커보다 위에 오도록 하나 크게 줌
    val layer = manager.getLayer("me")
        ?: manager.addLayer(LabelLayerOptions.from("me").setZOrder(10002))
        ?: return
    layer.getLabel("me")?.moveTo(position)
        ?: layer.addLabel(
            LabelOptions.from("me", position)
                .setStyles(markerStyle(map, "me", density, anchorY = 0.5f) { dotBitmap(0xFF1A73E8.toInt(), density) })
                .setClickable(false), // 장소 위에 서 있어도 아래의 장소 마커가 눌리게
        )
}

/**
 * 지도 위 마커를 지금 장소 목록으로 바꿈. 핀 색 = 카테고리 색(Color.kt의 categoryColor). 모양 규칙은 MapPin.kt의 pinLook.
 *   - 진행 중인 퀘스트: 속까지 칠한 큰 핀 + 핀 위 "!" 말풍선. 검색 범위나 고른 카테고리 밖이어도 항상 그림
 *   - 오늘 인증 완료: 회색 핀에 체크. 사진 임무까지 해낸 곳(missionDone)은 오른쪽 위에 보라 점(missionDotColor)
 *   - 뽈뽈 추천: 핀 오른쪽 위에 노란 점
 * 핀과 이름을 다른 레이어에 그림: 핀은 항상 다 보여주고, 이름은 서로 겹치면 한쪽을 숨김.
 * (한 레이어에서 겹침을 막으면 가까이 붙은 장소는 핀까지 사라짐)
 */
private fun showMarkers(
    map: KakaoMap,
    places: List<Place>,
    accepted: List<AcceptedQuest>,
    missionDone: Set<Long>,
    missionDotColor: Int,
    density: Float,
) {
    val manager = map.labelManager ?: return
    // 레이어는 한 번만 만듦. Lower = 우리 마커와 겹치는 카카오 기본 장소 이름을 숨김
    val dots = manager.getLayer("places")
        ?: manager.addLayer(LabelLayerOptions.from("places").setCompetitionType(CompetitionType.Lower))
        ?: return
    // SameLower = 위에 더해, 이름끼리 겹치면 rank가 낮은 쪽을 숨김. IconFirst = 숨길 때 글자만 따로 판단함.
    // zOrder는 동그라미 레이어(기본값 10001)보다 낮게 따로 줘야 함. 같은 값이면 겹침을 막지 못했음.
    // 이렇게 하면 이름이 다른 장소의 동그라미를 가릴 때도 이름 쪽이 숨겨짐
    val names = manager.getLayer("placeNames")
        ?: manager.addLayer(
            LabelLayerOptions.from("placeNames")
                .setCompetitionType(CompetitionType.SameLower)
                .setCompetitionUnit(CompetitionUnit.IconFirst)
                .setOrderingType(OrderingType.Rank)
                .setZOrder(10000),
        )
        ?: return
    dots.removeAll()
    names.removeAll()
    val acceptedIds = accepted.map { it.placeId }
    val far = accepted.filter { quest -> places.none { it.placeId == quest.placeId } }
        .map { Place(it.placeId, it.name, it.lat, it.lng, isHot = false, isCompleted = false, category = it.category) }
    (places + far).forEach { place ->
        val position = LatLng.from(place.lat, place.lng)
        val look = pinLook(
            place,
            accepted = place.placeId in acceptedIds,
            missionDone = place.placeId in missionDone,
            categoryColor = categoryColor(place.category).toArgb(),
        )
        // 같은 모양의 핀은 한 번만 만들어 다시 씀 (id가 같으면 markerStyle이 만들어 둔 것을 돌려줌).
        // 그림이 달라지는 상태(진행 중, 오늘 완료, 추천, 사진 임무 완료)는 모두 id에 들어 있음 (PinLook.styleId)
        val dot = markerStyle(map, look.styleId, density) { pinBitmap(look, density, missionDotColor) }
        // tag = 눌렀을 때 어떤 장소인지 알려고 붙여 둠. 동그라미를 눌러도 이름을 눌러도 열림
        dots.addLabel(LabelOptions.from(position).setStyles(dot).setTag(place))
        names.addLabel(
            LabelOptions.from(position)
                // 투명한 핀 아래에 이름만 보임
                .setStyles(markerStyle(map, "name", density) { blankPinBitmap(density) })
                .setTexts(LabelTextBuilder().setTexts(place.name))
                // 이름끼리 겹치면 rank가 큰 쪽을 남김: 진행 중인 퀘스트 > 추천 장소 > 그 밖의 장소 > 오늘 인증한 장소
                .setRank(look.nameRank)
                .setTag(place),
        )
    }
}

/**
 * 마커 그림 + 장소 이름 스타일. 같은 id로는 한 번만 만들고 다시 씀 (bitmap은 처음 만들 때만 불림).
 * anchorY = 그림의 어디가 그 위치를 가리키는지. 핀은 뾰족한 아래 끝(1), 내 위치 점은 한가운데(0.5)
 */
private fun markerStyle(map: KakaoMap, id: String, density: Float, anchorY: Float = 1f, bitmap: () -> Bitmap): LabelStyles? {
    val manager = map.labelManager ?: return null
    return manager.getLabelStyles(id) ?: manager.addLabelStyles(
        LabelStyles.from(
            id,
            LabelStyle.from(bitmap())
                .setAnchorPoint(0.5f, anchorY)
                .setApplyDpScale(false) // 크기를 그림을 만들 때 직접 화면 밀도에 맞췄음
                .setTextStyles((12 * density).toInt(), 0xFF2A2550.toInt(), (2 * density).toInt(), Color.WHITE),
        ),
    )
}

/** 체크 표시(24x24 기준 path). 오늘 인증을 마친 장소의 핀에 그림 */
private const val CheckPath = "M9,16.17L4.83,12l-1.42,1.41L9,19 21,7l-1.41,-1.41z"

/** 이름 라벨용으로 자리만 차지하는 투명한 그림. 보통 핀(말풍선 없음, 1배)과 같은 크기 */
private fun blankPinBitmap(density: Float): Bitmap {
    val size = pinSize(density, alert = false)
    return Bitmap.createBitmap(size.width.toInt(), size.height.toInt(), Bitmap.Config.ARGB_8888)
}

/** 뽈뽈 추천 장소의 핀에 붙이는 점의 노랑 */
private const val HOT_DOT_COLOR = 0xFFFFC94D.toInt()

/**
 * 물방울 모양 핀. 모양은 look이 정함 (MapPin.kt의 PinLook).
 *   오늘 인증 완료(completed) = 발바닥 대신 체크. 사진 임무까지 해냈으면(missionDone) 오른쪽 위에 보라 점(missionDotColor)
 *   진행 중(inProgress)       = 흰 동그라미 없이 속까지 칠하고 그림을 흰색으로, 1.3배, 핀 위에 "!" 말풍선
 *   뽈뽈 추천(hot)            = 오른쪽 위에 노란 점
 * 말풍선이 붙으면 그림이 위로만 길어지고(PinSize.headTop) 핀의 뾰족한 끝은 그대로 그림 맨 아래 가운데
 * → markerStyle의 anchor(0.5, 1)를 바꾸지 않아도 끝이 장소 좌표를 가리킴
 */
private fun pinBitmap(look: PinLook, baseDensity: Float, missionDotColor: Int): Bitmap {
    val density = baseDensity * look.scale // 진행 중인 핀은 1.3배로 크게
    val size = pinSize(density, alert = look.inProgress)
    val r = size.r // 머리(동그란 부분) 반지름
    val top = size.headTop // 머리의 맨 위. 말풍선이 있으면 그만큼 아래에서 시작함
    val bitmap = Bitmap.createBitmap(size.width.toInt(), size.height.toInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = look.color
    canvas.drawCircle(r, top + r, r, paint)
    // 꼬리: 머리 양옆에서 아래 끝으로 모이는 세모
    canvas.drawPath(
        Path().apply {
            moveTo(r * 0.24f, top + r * 1.65f)
            lineTo(r, size.height)
            lineTo(r * 1.76f, top + r * 1.65f)
            close()
        },
        paint,
    )
    if (!look.inProgress) {
        paint.color = Color.WHITE
        canvas.drawCircle(r, top + r, r * 0.66f, paint)
    }
    // 발바닥이나 체크(24x24 기준 path)를 14dp 크기로 줄여 머리 한가운데에 그림
    paint.color = if (look.inProgress) Color.WHITE else look.color
    val scale = 14 * density / 24
    val icon = PathParser.createPathFromPathData(if (look.completed) CheckPath else PawPath)
    // 발바닥은 path가 조금 아래로 치우쳐 있어서 살짝 올림
    icon.transform(
        Matrix().apply {
            setScale(scale, scale)
            postTranslate(r - 12 * scale, top + r - (if (look.completed) 12.5f else 11.3f) * scale)
        },
    )
    canvas.drawPath(icon, paint)

    /** 머리 오른쪽 위의 작은 점 (흰 테두리 + 색). 추천은 오늘 완료한 곳에 안 붙고 임무 점은 완료한 곳에만 붙어서 둘이 겹치지 않음 */
    fun cornerDot(color: Int) {
        paint.color = Color.WHITE
        canvas.drawCircle(r * 1.6f, top + r * 0.4f, r * 0.36f, paint)
        paint.color = color
        canvas.drawCircle(r * 1.6f, top + r * 0.4f, r * 0.25f, paint)
    }
    if (look.hot) cornerDot(HOT_DOT_COLOR)
    if (look.missionDone) cornerDot(missionDotColor)
    if (look.inProgress) drawAlertBubble(canvas, paint, look.color, size)
    return bitmap
}

/**
 * 진행 중인 핀 위의 "!" 말풍선: 흰 바탕 + 핀 색 테두리의 동그란 말풍선(아래에 작은 꼬리)과 그 안의 핀 색 굵은 "!".
 * 추천의 노란 점(머리 오른쪽 위, 색만 칠한 작은 점)과 헷갈리지 않게 머리 위 가운데에, 흰 말풍선 모양으로 그림.
 * 자리: 그림 맨 위에서 시작해 꼬리 끝이 머리 맨 위(size.headTop)에 닿음. 크기는 MapPin.kt의 ALERT_RADIUS, ALERT_TAIL
 */
private fun drawAlertBubble(canvas: Canvas, paint: Paint, color: Int, size: PinSize) {
    val r = size.r
    val stroke = r * 0.1f // 테두리 굵기
    val cy = r * ALERT_RADIUS // 말풍선 동그라미의 가운데 높이
    // 테두리 선의 한가운데를 지나는 반지름. 선의 바깥 끝이 그림 맨 위·양옆에 딱 붙어 잘리지 않게 조금(0.02r) 안으로 들임
    val rc = r * (ALERT_RADIUS - 0.02f) - stroke / 2
    // 동그라미 + 아래로 모이는 세모 꼬리를 한 모양으로 합침 (합치지 않으면 테두리를 그릴 때 겹친 안쪽 선까지 그려짐)
    val bubble = Path().apply { addCircle(r, cy, rc, Path.Direction.CW) }
    val tail = Path().apply {
        moveTo(r * 0.84f, cy + rc * 0.8f)
        lineTo(r, size.headTop)
        lineTo(r * 1.16f, cy + rc * 0.8f)
        close()
    }
    // 합치지 못하면(거의 없음) 꼬리를 그대로 덧붙임: 안쪽 선이 조금 보여도 말풍선 모양은 남음
    if (!bubble.op(tail, Path.Op.UNION)) bubble.addPath(tail)
    paint.color = Color.WHITE
    canvas.drawPath(bubble, paint)
    paint.color = color
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = stroke
    paint.strokeJoin = Paint.Join.ROUND
    canvas.drawPath(bubble, paint)
    paint.style = Paint.Style.FILL
    // "!": 둥근 막대 + 아래 점. 글꼴에 기대지 않고 직접 그려서 어느 기기에서나 같은 굵기로 가운데에 옴
    canvas.drawRoundRect(r * 0.925f, cy - r * 0.27f, r * 1.075f, cy + r * 0.07f, r * 0.075f, r * 0.075f, paint)
    canvas.drawCircle(r, cy + r * 0.225f, r * 0.085f, paint)
}

private fun dotBitmap(color: Int, density: Float): Bitmap {
    val size = (22 * density).toInt()
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val center = size / 2f
    paint.color = Color.WHITE
    canvas.drawCircle(center, center, center, paint)
    paint.color = color
    canvas.drawCircle(center, center, center - 3 * density, paint)
    return bitmap
}

/** 카카오맵은 Compose용이 없어서, 기존 View인 MapView를 AndroidView로 감싸서 씀 */
@Composable
private fun KakaoMapView(
    modifier: Modifier,
    startPosition: LatLng, // 처음 보여줄 자리
    startZoom: Int,
    onReady: (KakaoMap) -> Unit,
    onError: (String) -> Unit,
) {
    val context = LocalContext.current
    val mapView = remember { MapView(context) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    // 화면이 보이는 동안만 지도를 돌리고, 화면을 떠나면 정리함 (카카오맵 SDK가 직접 불러 달라고 요구하는 부분)
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.resume()
                Lifecycle.Event.ON_PAUSE -> mapView.pause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            mapView.finish()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = {
            mapView.apply {
                start(
                    object : MapLifeCycleCallback() {
                        override fun onMapDestroy() {}

                        // 앱 키나 키 해시가 디벨로퍼스에 등록된 값과 다르면 여기로 옴 (401)
                        override fun onMapError(e: Exception) = onError(e.message ?: "알 수 없는 오류")
                    },
                    object : KakaoMapReadyCallback() {
                        override fun onMapReady(map: KakaoMap) = onReady(map)

                        override fun getPosition(): LatLng = startPosition

                        override fun getZoomLevel(): Int = startZoom
                    },
                )
            }
        },
    )
}
