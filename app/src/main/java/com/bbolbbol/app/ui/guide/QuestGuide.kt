package com.bbolbbol.app.ui.guide

import android.location.Location
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalDensity
import com.bbolbbol.app.data.AcceptedQuest
import com.bbolbbol.app.data.Place
import com.bbolbbol.app.ui.home.GeoPoint
import com.bbolbbol.app.ui.home.distanceMeters
import com.bbolbbol.app.ui.map.IN_PROGRESS_PIN_HEIGHT_DP
import com.kakao.vectormap.KakaoMap
import com.kakao.vectormap.LatLng
import com.kakao.vectormap.camera.CameraUpdateFactory
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos

// =====================================================================================
// 퀘스트 길잡이의 규칙 (화면은 QuestGuideCard.kt, 지도 탭 연결은 MapScreen.kt)
//   - 여는 방식: 지도 탭이 넘겨받은 장소를 상세 시트로 열지, 길잡이로 열지, 도착 인증까지 할지 (PlaceOpen)
//   - 닫는 규칙: 길잡이 장소가 진행 중인 퀘스트(QuestStore)에서 빠지면 닫음. 포기, 도착 인증 성공,
//     다른 기기에서 이미 완료한 것을 알게 된 경우가 모두 이 한 가지로 처리됨
//   - 지도 맞추기: 길잡이를 열면 내 위치와 장소가 한 화면에 들어오게 한 번 맞춤 (그 뒤로는 사용자가 옮긴 자리를 그대로 둠).
//     위쪽 카테고리 줄과 아래쪽 길잡이 카드에 가리지 않는 자리에 두 점이 오게, 화면에 꽉 채울 범위를 직접 계산함
// 내 위치에서 장소까지 직선은 긋지 않음 (실제 길과 달라 경로로 오해할 수 있음. 방향은 카드의 화살표가 알려 줌)
// =====================================================================================

/** 지도 탭이 넘겨받은 장소를 여는 방식 (AppNavHost의 openOnMap) */
enum class PlaceOpen {
    DETAIL, // 상세 시트 (랭킹, 추천 목록, 파티 상세의 장소, 퀘스트 뽑기의 [자세히 보기])
    GUIDE, // 길잡이 카드 (홈의 진행 중인 퀘스트 줄, 퀘스트 뽑기의 [퀘스트 수락])
    COMPLETE, // 상세 시트를 열면서 도착 인증까지 (홈의 [도착 완료])
}

/**
 * 지도 탭이 실제로 열 방식. 길잡이(GUIDE)로 받았는데 그 장소가 진행 중이 아니면(그사이 포기했거나 완료함) 상세 시트로 엶.
 * 그 밖에는 받은 그대로. acceptedIds = 진행 중인 퀘스트의 장소 id
 */
internal fun resolvePlaceOpen(how: PlaceOpen, placeId: Long, acceptedIds: Collection<Long>): PlaceOpen =
    if (how == PlaceOpen.GUIDE && placeId !in acceptedIds) PlaceOpen.DETAIL else how

/** 길잡이를 닫아야 하는지: 길잡이 장소(guiding)가 진행 중인 퀘스트에서 빠졌을 때. 길잡이가 없으면(null) false */
internal fun shouldCloseGuide(guiding: Long?, acceptedIds: Collection<Long>): Boolean = guiding != null && guiding !in acceptedIds

/**
 * 장소 상세를 열 때 길잡이를 남길지: 길잡이 장소 자신을 열 때([자세히 보기], [도착 완료], 그 핀)만 남기고,
 * 다른 장소(홈 추천, 랭킹, 파티의 [지도에서 보기], 지도의 추천 목록)를 열면 닫음(null).
 * 남겨 두면 그 장소 핀이 길잡이 핀 거르기에 가려 안 보이고, 상세를 닫을 때 수락하지 않은 곳에서 길잡이가 다시 뜸
 */
internal fun guideAfterOpening(guiding: Long?, placeId: Long): Long? = guiding?.takeIf { it == placeId }

/**
 * 지도에 그릴 장소에 지금 상세를 연 장소(selected)를 더함. 검색 결과에 아직 없거나(먼 곳, 불러오는 중) 카테고리로 걸러져도 그 핀은 보이게.
 * 이미 있으면 그대로
 */
internal fun withSelected(places: List<Place>, selected: Place?): List<Place> =
    if (selected == null || places.any { it.placeId == selected.placeId }) places else places + selected

/** guiding(장소 id)이 있으면 그 장소만 남김. 지도에 길잡이 퀘스트나 목록에서 연 장소의 핀만 그릴 때 씀. null이면 그대로 */
internal fun <T> onlyGuided(items: List<T>, guiding: Long?, placeId: (T) -> Long): List<T> =
    if (guiding == null) items else items.filter { placeId(it) == guiding }

/** 길잡이를 연 뒤 지도를 맞췄는지 (MapUiState.guideCamera) */
enum class GuideCamera {
    PENDING, // 길잡이를 방금 열어서 아직 안 맞춤
    PLACE_ONLY, // 내 위치를 몰라서 장소로만 옮김. 내 위치를 알게 되면 한 번 더 맞춤
    DONE, // 맞춤. 그 뒤로는 지도를 옮기지 않음
}

/** 지금 길잡이 지도를 맞출지. locationKnown = 내 위치를 앎 */
internal fun shouldFitGuide(state: GuideCamera, locationKnown: Boolean): Boolean = when (state) {
    GuideCamera.PENDING -> true
    GuideCamera.PLACE_ONLY -> locationKnown
    GuideCamera.DONE -> false
}

/** 지도를 맞춘 뒤의 상태. withLocation = 내 위치까지 넣어서 맞췄는지 */
internal fun guideCameraAfterFit(withLocation: Boolean): GuideCamera = if (withLocation) GuideCamera.DONE else GuideCamera.PLACE_ONLY

// ---------------- 지도 맞추기 ----------------

/** 길잡이 지도를 이보다 더 확대하지 않음: 화면 1dp가 적어도 이만큼(m). 도착 직전에 두 점이 붙어도 주변이 보이게 */
internal const val GUIDE_MIN_METERS_PER_DP = 1.0

/** 내 위치를 몰라 장소로만 옮길 때의 확대 정도 (화면 1dp가 이만큼(m). 360dp 폭 화면에 약 700m) */
internal const val GUIDE_PLACE_ONLY_METERS_PER_DP = 2.0

/** 핀 그림 위로 더 띄우는 틈(dp). 핀의 맨 위("!" 말풍선)가 카테고리 버튼 줄에 딱 붙지 않게 */
private const val GUIDE_PIN_GAP_DP = 7f

/**
 * 두 점 둘레에 더 두는 여백(dp). 위 = 진행 중 핀의 높이 + 틈, 아래 = 핀 아래의 장소 이름, 양옆 = 핀 폭과 이름.
 * 핀은 뾰족한 끝이 좌표에 오고 그림은 그 위로 올라가므로, 위 여백은 진행 중 핀 그림의 높이에서 계산함
 * (1.3배 핀 + "!" 말풍선 ≈ 74dp, ui/map/MapPin.kt. 말풍선이 생기기 전에는 핀만 ≈ 49dp라 56dp였음)
 */
internal val GUIDE_MARGIN_TOP_DP: Float = IN_PROGRESS_PIN_HEIGHT_DP + GUIDE_PIN_GAP_DP
private const val GUIDE_MARGIN_BOTTOM_DP = 24
private const val GUIDE_MARGIN_SIDE_DP = 48

/** 가려지는 부분이 아무리 커도, 두 점을 둘 자리가 가로·세로 모두 화면의 이만큼은 남게 여백을 줄임 */
private const val GUIDE_MIN_SAFE_RATIO = 0.25

/** 내 위치가 장소에서 이보다(m) 멀면 지도에 같이 넣지 않고 장소로만 옮김 (해외·에뮬레이터 기본 위치 등. 네모가 위경도 범위를 넘지 않게) */
internal const val GUIDE_MAX_FIT_METERS = 50_000.0

/** 지도에 장소와 같이 넣을 내 위치. 모르거나 너무 멀면(GUIDE_MAX_FIT_METERS 초과) null */
internal fun guideFitPoint(here: GeoPoint?, target: GeoPoint): GeoPoint? =
    here?.takeIf { distanceMeters(it, target) <= GUIDE_MAX_FIT_METERS }

/** 위도 1도의 길이(m). 경도 1도는 여기에 cos(위도)를 곱함 */
private const val METERS_PER_LAT_DEGREE = 111_320.0

/** 지도 화면에서 다른 것에 가려지거나 비워 둘 가장자리(px) */
internal data class ScreenInsets(val left: Int, val top: Int, val right: Int, val bottom: Int)

/** 위경도 네모. 지도 화면에 꽉 채울 범위 */
internal data class GeoBox(val south: Double, val west: Double, val north: Double, val east: Double) {
    val center: GeoPoint get() = GeoPoint((south + north) / 2, (west + east) / 2)
}

/**
 * 두 점(a, b)이 지도 화면(width x height px)의 가려지지 않는 자리(insets 안쪽) 한가운데에 들어오도록,
 * 화면에 꽉 채울 위경도 네모를 구함. 네모의 가로세로 비율은 화면과 같아서, 이 네모를 화면에 맞추면 확대 정도와 가운데가 한 가지로 정해짐.
 *   - 두 점이 가까우면 minMetersPerPx(화면 1px가 나타내는 최소 거리)보다 더 확대하지 않음. 같은 점이어도 됨 (장소 하나만 보여줄 때)
 *   - insets가 화면의 대부분을 가리면, 남는 자리가 화면의 GUIDE_MIN_SAFE_RATIO는 되게 같은 비율로 줄임
 * 북쪽이 위인 지도 기준. 이 거리(몇 km)에서는 위도·경도가 화면에 고르게 펼쳐진다고 보고 계산함.
 * 화면 크기를 모르면(0 이하) null
 */
internal fun guideCameraBox(a: GeoPoint, b: GeoPoint, width: Int, height: Int, insets: ScreenInsets, minMetersPerPx: Double): GeoBox? {
    if (width <= 0 || height <= 0) return null
    val (left, right) = fitInsets(insets.left, insets.right, width)
    val (top, bottom) = fitInsets(insets.top, insets.bottom, height)
    val safeWidth = width - left - right
    val safeHeight = height - top - bottom
    val midLat = (a.lat + b.lat) / 2
    val midLng = (a.lng + b.lng) / 2
    val metersPerLat = METERS_PER_LAT_DEGREE
    val metersPerLng = METERS_PER_LAT_DEGREE * cos(Math.toRadians(midLat))
    // 화면 1px가 나타낼 거리(m): 가로와 세로 중 더 넓게 봐야 하는 쪽에 맞춤
    val metersPerPx = maxOf(
        abs(a.lng - b.lng) * metersPerLng / safeWidth,
        abs(a.lat - b.lat) * metersPerLat / safeHeight,
        minMetersPerPx,
        1e-6, // 0이면 네모가 점이 됨
    )
    // 두 점의 가운데가 올 화면 자리 (가려지지 않는 자리의 한가운데)
    val centerX = left + safeWidth / 2
    val centerY = top + safeHeight / 2
    return GeoBox(
        south = midLat - (height - centerY) * metersPerPx / metersPerLat,
        west = midLng - centerX * metersPerPx / metersPerLng,
        north = midLat + centerY * metersPerPx / metersPerLat,
        east = midLng + (width - centerX) * metersPerPx / metersPerLng,
    )
}

/** 양쪽 여백(start, end)의 합이 너무 크면 같은 비율로 줄임. 음수는 0으로 봄 */
private fun fitInsets(start: Int, end: Int, size: Int): Pair<Double, Double> {
    val s = start.coerceAtLeast(0).toDouble()
    val e = end.coerceAtLeast(0).toDouble()
    val max = size * (1 - GUIDE_MIN_SAFE_RATIO)
    return if (s + e <= max) s to e else (s * max / (s + e)) to (e * max / (s + e))
}

/**
 * 지도 화면의 크기(px). MapScreen이 onSizeChanged로 채워 두고, 길잡이 지도를 맞출 때 읽음.
 *   width, height = 지도 전체, top = 위쪽 줄(카테고리 버튼, 안내)의 높이, bottom = 아래쪽(버튼 줄 + 길잡이 카드 + 아래 여백)의 높이
 * 화면을 다시 그리는 데는 안 쓰므로 State가 아님
 */
internal class GuideLayout {
    var width = 0
    var height = 0
    var top = 0
    var bottom = 0
}

/**
 * 길잡이가 두 점을 두지 않는 화면 가장자리(px): 가려지는 부분(layout의 top, bottom)에 핀과 이름이 들어갈 여백을 더함.
 * 위쪽은 진행 중 핀 그림("!" 말풍선까지)이 통째로 카테고리 버튼 줄 아래에 오게 올림해서 잡음
 */
internal fun guideInsets(layout: GuideLayout, density: Float): ScreenInsets = ScreenInsets(
    left = (GUIDE_MARGIN_SIDE_DP * density).toInt(),
    top = layout.top + ceil(GUIDE_MARGIN_TOP_DP * density).toInt(),
    right = (GUIDE_MARGIN_SIDE_DP * density).toInt(),
    bottom = layout.bottom + (GUIDE_MARGIN_BOTTOM_DP * density).toInt(),
)

/**
 * 길잡이 지도를 맞춤: 내 위치(here)와 장소(target)가 위쪽 줄과 아래쪽 길잡이 카드 사이에 들어오게 함.
 * 내 위치를 모르거나 너무 멀면(guideFitPoint) 장소만 그 자리에 오게 함.
 * 돌려주는 값 = 맞춘 뒤의 화면 한가운데(그 주변 장소를 다시 불러오라고)와, 더 맞출 일이 없는지
 * (내 위치까지 넣어 맞췄거나, 내 위치가 너무 멀어 일부러 뺐으면 true. 내 위치를 모르거나 화면 크기를 몰라 장소로만 옮겼으면 false)
 */
internal fun fitGuideCamera(map: KakaoMap, target: GeoPoint, here: GeoPoint?, layout: GuideLayout, density: Float): Pair<GeoPoint, Boolean> {
    val settled = here != null
    val near = guideFitPoint(here, target)
    val insets = guideInsets(layout, density)
    val minMetersPerPx = (if (near != null) GUIDE_MIN_METERS_PER_DP else GUIDE_PLACE_ONLY_METERS_PER_DP) / density
    val box = guideCameraBox(near ?: target, target, layout.width, layout.height, insets, minMetersPerPx)
    if (box == null) {
        // 화면 크기를 아직 모름 → 장소를 화면 한가운데로만 옮김
        map.moveCamera(CameraUpdateFactory.newCenterPosition(LatLng.from(target.lat, target.lng)))
        return target to false
    }
    // 네모는 북쪽이 위인 화면 기준으로 구했으므로, 지도를 돌리거나 기울여 놨으면 먼저 바로 세움
    map.moveCamera(CameraUpdateFactory.rotateTo(0.0))
    map.moveCamera(CameraUpdateFactory.tiltTo(0.0))
    // 네모의 두 모서리가 화면에 꽉 차게 (여백 0: 여백은 네모를 구할 때 이미 넣음).
    // fitMapPoints의 인자 3개판(points, padding, maxZoomLevel)의 확대 상한은 안 씀: 상한도 네모에 들어 있음 (minMetersPerPx)
    map.moveCamera(
        CameraUpdateFactory.fitMapPoints(arrayOf(LatLng.from(box.south, box.west), LatLng.from(box.north, box.east)), 0),
    )
    return box.center to settled
}

/**
 * 길잡이가 열려 있는 동안 지도를 맞추는 일. MapScreen이 부름.
 *   - 길잡이를 열면(state = PENDING) 한 번 맞춤. 내 위치를 모르면 장소로만 옮기고, 위치를 처음 알게 될 때 한 번 더 맞춤
 *   - 상세 시트가 떠 있는 동안(sheetOpen)에는 길잡이 카드가 숨어서 높이를 모르므로 시트를 닫을 때까지 미룸
 *   guide    = 길잡이 중인 퀘스트 (없으면 null)
 *   onFitted = 맞춘 뒤 부름. center = 맞춘 뒤의 화면 한가운데, withLocation = 더 맞출 일이 없는지 (fitGuideCamera)
 */
@Composable
internal fun GuideCameraEffect(
    map: KakaoMap?,
    guide: AcceptedQuest?,
    state: GuideCamera,
    here: Location?,
    sheetOpen: Boolean,
    layout: GuideLayout,
    onFitted: (center: GeoPoint, withLocation: Boolean) -> Unit,
) {
    val density = LocalDensity.current.density
    val currentHere by rememberUpdatedState(here)
    val currentOnFitted by rememberUpdatedState(onFitted)
    LaunchedEffect(map, guide?.placeId, state, here == null, sheetOpen) {
        if (map == null || guide == null || sheetOpen) return@LaunchedEffect
        if (!shouldFitGuide(state, locationKnown = here != null)) return@LaunchedEffect
        withFrameNanos { } // 길잡이 카드가 자리를 잡은 뒤에 높이를 읽음
        val location = currentHere
        val (center, settled) = fitGuideCamera(
            map,
            target = GeoPoint(guide.lat, guide.lng),
            here = location?.let { GeoPoint(it.latitude, it.longitude) },
            layout = layout,
            density = density,
        )
        currentOnFitted(center, settled)
    }
}
