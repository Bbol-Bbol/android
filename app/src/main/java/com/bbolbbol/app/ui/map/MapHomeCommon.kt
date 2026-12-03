package com.bbolbbol.app.ui.map

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.bbolbbol.app.data.AcceptedQuest
import com.bbolbbol.app.data.Badge
import com.bbolbbol.app.data.PlaceDetail
import com.bbolbbol.app.data.RecommendationSection
import com.bbolbbol.app.data.RecommendedPlace
import com.bbolbbol.app.ui.theme.BbolPastels
import com.bbolbbol.app.ui.theme.PlaceIcon
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.kakao.vectormap.LatLng
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

// =====================================================================================
// 홈(HomeScreen.kt)과 지도(MapScreen.kt)가 같이 쓰는 부품
//
// 원래 MapScreen.kt에 있던 것을 꺼내 옴. 패키지가 그대로 ui.map이라 홈·테스트의 import는 바뀌지 않음.
// 여기를 고치면 홈과 지도가 같이 바뀜.
//
//   추천 목록 시트   RecommendedSheet (+ RecommendedRow)      홈 "추천 퀘스트 > 전체 보기", 지도 [추천 퀘스트]
//   진행·도착       QuestProgress, questProgresses, questStatus, ArrivalVibration
//   [도착 완료]     ArriveButton                              홈 진행 중인 퀘스트 줄, 지도 아래 진행 띠
//   꼬리표          TagKind, RowTag, badgeTag, questTags, detailBadgeTags, TagKind.color()
//   퀘스트 한 줄    QuestRow (+ QuestTag, PLACE_ICON_SIZE)    홈 카드 3개, 지도 추천 목록
//   문구·상수       distanceText, PHOTO_BONUS_POINT
//   내 위치         rememberMyLocation, MyLocationState, granted, toLatLng, distanceTo, lastKnownLocation, freshLocation (뒤의 둘은 지도가 씀)
// =====================================================================================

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
                    style = MaterialTheme.typography.titleMedium, // 섹션 제목 16sp로 통일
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

@Composable
private fun QuestTag(text: String, color: ComposeColor) = Surface(color = color, shape = CircleShape) {
    Text(text, Modifier.padding(horizontal = 8.dp, vertical = 2.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1)
}
/** 꼬리표 색 종류. 뽈뽈 추천 = tertiary(연분홍), 인기 = secondary, 카테고리 = primary (장소 시트의 분류 칩과 같은 색) */
internal enum class TagKind { CURATED, POPULAR, CATEGORY }

/** 퀘스트 줄·장소 시트에 붙이는 꼬리표 하나 */
internal data class RowTag(val text: String, val kind: TagKind)

/** 뽈뽈 추천 꼬리표 글자. 배지를 안 주는 옛 서버 응답(isHot만 있음)일 때 씀 */
internal const val HOT_LABEL = "뽈뽈 추천"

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
internal fun TagKind.color(): ComposeColor = when (this) {
    TagKind.CURATED -> MaterialTheme.colorScheme.tertiaryContainer
    TagKind.POPULAR -> MaterialTheme.colorScheme.secondaryContainer
    TagKind.CATEGORY -> MaterialTheme.colorScheme.primaryContainer
}

/** 퀘스트 줄 왼쪽 장소 아이콘 크기. 포인트 내역 아이콘(VISIT_ICON_BOX)과 같은 48dp */
internal val PLACE_ICON_SIZE = 48.dp
/**
 * 퀘스트 한 줄: 장소 아이콘(둥근 네모) | 이름 + 꼬리표 + 설명 | 오른쪽 값(+ 작은 글자)이나 버튼. 추천 목록과 홈 화면(HomeScreen.kt)이 같이 씀.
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
                fontWeight = FontWeight.Medium, // 목록마다 반복되는 이름이라 Medium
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

/** 권한을 받았는지. 홈·지도가 같이 씀 */
internal fun Context.granted(permission: String) =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

internal fun Location.toLatLng(): LatLng = LatLng.from(latitude, longitude)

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
 * 화면이 보이는 동안 5초마다 받는 내 위치 (여기서는 권한을 요청하지 않음). 대략적인 위치만 허용돼도 받음.
 * 화면이 다시 보일 때마다(resume)와 retryKey가 바뀔 때 권한·기기 위치를 다시 확인하고 처음부터 다시 받음.
 * 홈 화면이 내 주변 추천과 진행 중인 퀘스트 도착 판정(precise)에 씀. 지도 화면은 권한 안내까지 해야 해서 따로 받음 (MapScreen)
 */
@SuppressLint("MissingPermission") // 권한이 있을 때만 요청함
@Composable
internal fun rememberMyLocation(retryKey: Int = 0): MyLocationState {
    val context = LocalContext.current
    var state by remember { mutableStateOf(MyLocationState()) }
    LifecycleResumeEffect(retryKey) {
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
            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5000).build()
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
internal suspend fun FusedLocationProviderClient.lastKnownLocation(): Location? = suspendCancellableCoroutine { continuation ->
    lastLocation.addOnCompleteListener { task -> continuation.resume(task.takeIf { it.isSuccessful }?.result) }
}

/** 지금 위치를 새로 받음. 10초 안에 못 받으면 null */
@SuppressLint("MissingPermission") // [도착 완료]는 정확한 위치 권한이 있을 때만 누를 수 있음
internal suspend fun FusedLocationProviderClient.freshLocation(): Location? = suspendCancellableCoroutine { continuation ->
    val request = CurrentLocationRequest.Builder()
        .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
        .setMaxUpdateAgeMillis(0) // 0 = 몇 초 전에 받아 둔 위치를 다시 쓰지 않음 (기본값은 다시 씀)
        .setDurationMillis(10_000)
        .build()
    getCurrentLocation(request, null)
        .addOnCompleteListener { task -> continuation.resume(task.takeIf { it.isSuccessful }?.result) }
}

internal fun Location.distanceTo(point: LatLng): Float =
    FloatArray(1).also { Location.distanceBetween(latitude, longitude, point.latitude, point.longitude, it) }[0]
