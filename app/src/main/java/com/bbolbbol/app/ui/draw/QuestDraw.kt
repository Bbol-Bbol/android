package com.bbolbbol.app.ui.draw

import com.bbolbbol.app.data.Place
import com.bbolbbol.app.data.RecommendationSection
import com.bbolbbol.app.data.RecommendedPlace
import com.bbolbbol.app.ui.home.flattenSections
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

// =====================================================================================
// 퀘스트 뽑기의 규칙 (화면 없이 단위 테스트하는 부분). 화면은 QuestDrawSheet.kt, 흔들기 센서는 ShakeDetector.kt
//   1) 후보: 내 위치 2km 안의 장소 중 고른 카테고리 하나, 또는 추천 퀘스트. 오늘 인증한 곳과 진행 중인 곳은 뺌
//   2) 무게: 안 가 본 곳은 2, 가 본 곳은 1 (첫 방문은 점수가 전액이라 새로운 곳을 먼저 보여줌)
//   3) 반복 방지(셔플 백): 같은 범위에서 나온 곳은 후보를 한 바퀴 돌 때까지 다시 안 나옴.
//      이번 바퀴에 아직 안 나온 후보 중에서 무게대로 하나를 뽑고 뺌(비복원).
//      그래서 무게는 나오는 횟수가 아니라 먼저 나올 확률을 바꿈 (안 가 본 곳이 바퀴 앞쪽에 몰림)
//   4) 흔들기 판정: 중력을 뺀 가속도가 문턱값을 넘는 순간이 0.5초 안에 두 번이면 한 번 흔든 것
// 결과는 [멈춤]을 누르거나 저절로 멈추기 시작하는 순간 정함. 멈추는 타이밍으로 원하는 곳을 고를 수 없음
// =====================================================================================

/** 뽑는 반경(m). 서버의 추천 반경과 같은 값 */
internal const val DRAW_RADIUS_M = 2000

/** GET /places로 한 번에 받는 장소 수 (서버 최대). 이만큼 꽉 차서 오면 뒤쪽이 잘렸을 수 있음 */
internal const val PLACE_FETCH_SIZE = 200

/** 추천 구역마다 받는 장소 수 (서버 최대). 홈 추천 시트(구역마다 기본 3곳)보다 후보가 많음 */
internal const val RECOMMEND_FETCH_SIZE = 10

/** 안 가 본 곳의 무게. 가 본 곳은 VISITED_PLACE_WEIGHT */
internal const val NEW_PLACE_WEIGHT = 2
internal const val VISITED_PLACE_WEIGHT = 1

/** 걸음 속도 어림(m/분). 결과 카드의 "걸어서 약 N분"에 씀 */
internal const val WALK_METERS_PER_MIN = 67.0

// ---------------- 연출 시간 ----------------

/** 도는 동안 이름이 바뀌는 간격 */
internal const val SPIN_FRAME_MS = 70L

/** [뽑기] 버튼으로 시작했을 때 [멈춤]을 안 누르면 저절로 멈추는 시간 */
internal const val BUTTON_AUTO_STOP_MS = 3_000L

/** 흔들어서 시작했을 때 저절로 멈추는 시간 (흔드는 동안은 손이 바빠 버튼을 누르기 어려움) */
internal const val SHAKE_AUTO_STOP_MS = 2_000L

/** 멈추기 시작한 뒤 이름이 바뀌는 간격. 점점 느려지다가 결과에서 멈춤 (합 0.6초) */
internal val SLOWDOWN_FRAMES_MS = listOf(90L, 120L, 160L, 230L)

/** 멈출 때 짧은 진동 길이 */
internal const val STOP_VIBRATION_MS = 40L

// ---------------- 흔들기 판정 (휴대폰에서 맞춰 볼 값) ----------------

/** 중력을 뺀 가속도 크기의 문턱값(g). 꽤 세게 흔들어야 넘음. 너무 세게 흔들어야 하면 낮춤 */
internal const val SHAKE_THRESHOLD_G = 2.5f

/** 문턱값을 넘는 순간이 이 시간 안에 두 번이면 한 번 흔든 것 */
internal const val SHAKE_WINDOW_MS = 500L

/** 흔들기로 판정한 뒤 이 시간 동안은 또 흔들어도 무시 */
internal const val SHAKE_COOLDOWN_MS = 1_500L

/** 중력을 어림하는 저역 필터의 비율. 클수록 중력이 천천히 따라옴 */
internal const val GRAVITY_FILTER_ALPHA = 0.8f

/** 측정 범위가 좁은 센서는 문턱값을 범위의 이 비율로 낮춤 (shakeThresholdFor) */
internal const val SHAKE_RANGE_RATIO = 0.9f

/** 지구 중력(m/s²). 센서 값(m/s²)을 g로 바꿀 때 씀 */
internal const val EARTH_GRAVITY = 9.80665f

/**
 * 뽑기 후보 하나. 장소 목록(GET /places)과 추천(GET /places/recommendations)을 같은 모양으로 맞춤.
 * distance = 받을 때 보낸 위치에서의 거리(m, 서버가 잼). 모르면 null
 */
internal data class DrawCandidate(
    val placeId: Long,
    val name: String,
    val category: String,
    val lat: Double,
    val lng: Double,
    val distance: Long?,
    val radius: Int,
    val expectedPoint: Int,
    val visitedBefore: Boolean,
    val isCompleted: Boolean,
    // 기간 한정 행사 장소의 종료일 "2026-12-25". 일반 장소는 null. 뽑은 곳을 수락할 때 진행 중인 퀘스트에 같이 저장함 (QuestStore)
    val availableUntil: String? = null,
)

internal fun Place.toCandidate() =
    DrawCandidate(placeId, name, category, lat, lng, distance, radius, expectedPoint, visitedBefore, isCompleted, availableUntil)

internal fun RecommendedPlace.toCandidate() =
    DrawCandidate(placeId, name, category, lat, lng, distance, radius, expectedPoint, visitedBefore, isCompleted, availableUntil)

/** 뽑는 범위: 추천 퀘스트, 또는 카테고리 하나 (한 번에 하나만 고름) */
internal sealed interface DrawSource {
    data object Recommended : DrawSource
    data class Category(val code: String) : DrawSource
}

/**
 * 추천 후보: 구역을 펼치고 겹친 장소를 뺀 뒤(홈과 같은 flattenSections) 2km 넘는 곳을 뺌.
 * 서버는 2km 안에서 못 채운 구역을 3km 안의 장소로 채워서 줌. 거리를 안 주는 옛 서버면 그대로 둠
 */
internal fun recommendedCandidates(sections: List<RecommendationSection>): List<DrawCandidate> =
    flattenSections(sections).filter { (it.distance ?: 0) <= DRAW_RADIUS_M }.map { it.toCandidate() }

/** 범위 안의 장소 중 뽑을 수 있는 곳: 오늘 인증한 곳과 진행 중인 곳(acceptedIds, 기기에 저장한 수락)은 뺌 */
internal fun drawable(candidates: List<DrawCandidate>, acceptedIds: Set<Long>): List<DrawCandidate> =
    candidates.filterNot { it.isCompleted || it.placeId in acceptedIds }

/** 받은 장소 수가 요청한 size만큼 꽉 찼으면 뒤쪽이 잘렸을 수 있음 */
internal fun isTruncated(fetched: Int, size: Int = PLACE_FETCH_SIZE): Boolean = fetched >= size

/**
 * 고른 범위의 후보. 오늘 인증한 곳·진행 중인 곳도 들어 있음 (빈 결과의 이유를 가르려고). 아직 못 받았으면 null.
 *   추천    : recommended
 *   카테고리: 그 카테고리만 다시 받은 것(byCategory)이 있으면 그것, 아니면 2km 안 장소(places) 중 그 카테고리.
 *             places가 잘렸는데 아직 다시 받지 않았으면 null (받는 중)
 */
internal fun candidatesIn(
    source: DrawSource,
    places: List<Place>?,
    byCategory: Map<String, List<Place>>,
    recommended: List<DrawCandidate>?,
): List<DrawCandidate>? = when (source) {
    DrawSource.Recommended -> recommended
    is DrawSource.Category -> (byCategory[source.code] ?: places?.takeUnless { isTruncated(it.size) }?.filter { it.category == source.code })
        ?.map { it.toCandidate() }
}

/** 칩에 보일 뽑을 수 있는 곳 수. more = 받은 장소가 잘렸을 수 있어서 "N+"로 보임 */
internal data class ChipCount(val count: Int, val more: Boolean = false) {
    /** 뽑을 곳이 없는 칩은 흐리게. 잘렸을 수 있으면 뒤쪽에 있을 수 있어서 흐리지 않음 */
    val dimmed: Boolean get() = count == 0 && !more
    val text: String get() = if (more) "$count+" else "$count"
}

/**
 * 카테고리 칩마다 뽑을 수 있는 곳 수 (오늘 인증한 곳·진행 중인 곳 뺌).
 * places = 2km 안 장소 전체, byCategory = 잘려서 그 카테고리만 다시 받은 장소 (있으면 그쪽이 정확함)
 */
internal fun categoryCounts(
    codes: List<String>,
    places: List<Place>,
    byCategory: Map<String, List<Place>>,
    acceptedIds: Set<Long>,
): Map<String, ChipCount> = codes.associateWith { code ->
    val again = byCategory[code]
    val list = again ?: places.filter { it.category == code }
    ChipCount(drawable(list.map { it.toCandidate() }, acceptedIds).size, more = isTruncated((again ?: places).size))
}

/** 뽑을 곳이 없는 이유 */
internal enum class EmptyReason {
    NONE_NEARBY, // 2km 안에 그 카테고리 장소가 없음
    ALL_DONE, // 있지만 오늘 다 인증했거나 진행 중
    NO_RECOMMEND, // 지금 위치에서 추천할 곳이 없음
}

/** inRange = 고른 범위의 후보 (candidatesIn). 뽑을 곳이 있으면 null */
internal fun emptyReason(source: DrawSource, inRange: List<DrawCandidate>, acceptedIds: Set<Long>): EmptyReason? = when {
    drawable(inRange, acceptedIds).isNotEmpty() -> null
    source == DrawSource.Recommended -> EmptyReason.NO_RECOMMEND
    inRange.isEmpty() -> EmptyReason.NONE_NEARBY
    else -> EmptyReason.ALL_DONE
}

/**
 * 뽑을 곳이 없을 때의 안내. categoryName = 고른 카테고리 이름.
 * onlyCompleted = 남은 곳이 모두 오늘 인증한 곳(진행 중인 곳이 없음). 진행 중인 곳이 섞여 있으면 그렇게 알려줌
 */
internal fun emptyMessage(reason: EmptyReason, categoryName: String, onlyCompleted: Boolean = true): String = when (reason) {
    EmptyReason.NONE_NEARBY -> "2km 안에 $categoryName 퀘스트가 없어요"
    EmptyReason.ALL_DONE ->
        if (onlyCompleted) "근처 $categoryName${topicParticle(categoryName)} 오늘 다 다녀왔어요"
        else "근처 $categoryName 퀘스트는 모두 진행 중이거나 오늘 다녀왔어요"
    EmptyReason.NO_RECOMMEND -> "지금 위치에서 추천할 퀘스트가 없어요"
}

/** 받침이 있으면 "은", 없으면 "는" (박물관은, 카페는). 한글로 끝나지 않으면 "은(는)" */
internal fun topicParticle(word: String): String {
    val last = word.lastOrNull()
    if (last == null || last !in '가'..'힣') return "은(는)"
    return if ((last - '가') % 28 != 0) "은" else "는"
}

/** 뽑기 무게. 안 가 본 곳이 더 무거움 */
internal fun drawWeight(candidate: DrawCandidate): Int = if (candidate.visitedBefore) VISITED_PLACE_WEIGHT else NEW_PLACE_WEIGHT

/** 무게대로 하나를 고름. items는 비어 있으면 안 됨 */
internal fun weightedPick(items: List<DrawCandidate>, random: Random): DrawCandidate {
    require(items.isNotEmpty())
    var r = random.nextInt(items.sumOf(::drawWeight))
    for (item in items) {
        r -= drawWeight(item)
        if (r < 0) return item
    }
    return items.last()
}

/** 셔플 백 하나(범위마다 따로). drawn = 이번 바퀴에 이미 나온 곳, last = 바로 직전 결과 */
internal data class DrawBag(val drawn: Set<Long> = emptySet(), val last: Long? = null)

/**
 * 셔플 백에서 하나를 뽑음. 이번 바퀴에 아직 안 나온 후보 중에서 무게대로 하나를 뽑고 뺌(비복원).
 * 모두 나왔으면 새 바퀴를 시작하되 바로 직전 결과는 첫 번째로 안 나오게 함 (후보가 1곳뿐이면 그곳).
 * 후보가 없으면 null. 같이 돌려주는 DrawBag을 다음 뽑기에 넘김
 */
internal fun drawFrom(candidates: List<DrawCandidate>, bag: DrawBag, random: Random): Pair<DrawCandidate, DrawBag>? {
    if (candidates.isEmpty()) return null
    val left = candidates.filter { it.placeId !in bag.drawn }
    val (pool, drawn) = if (left.isNotEmpty()) {
        left to bag.drawn
    } else {
        candidates.filter { it.placeId != bag.last }.ifEmpty { candidates } to emptySet()
    }
    val pick = weightedPick(pool, random)
    return pick to DrawBag(drawn + pick.placeId, pick.placeId)
}

/** 걸어서 걸리는 시간(분). 분당 WALK_METERS_PER_MIN m로 어림해 반올림, 최소 1분 */
internal fun walkMinutes(meters: Double): Int = (meters / WALK_METERS_PER_MIN).roundToInt().coerceAtLeast(1)

/** 연출을 어떻게 시작했는지. 저절로 멈추는 시간이 다름 */
internal enum class SpinStart { BUTTON, SHAKE }

internal fun autoStopMs(start: SpinStart): Long = when (start) {
    SpinStart.BUTTON -> BUTTON_AUTO_STOP_MS
    SpinStart.SHAKE -> SHAKE_AUTO_STOP_MS
}

/**
 * 멈추는 동안 보여줄 이름 frames개. 마지막이 결과(result)이고, 그 앞은 결과가 아닌 이름을 섞어 둠
 * (바로 앞과 같은 이름이 연달아 나오지 않게). 이름이 결과 하나뿐이면 모두 결과
 */
internal fun slowdownNames(names: List<String>, result: String, frames: Int, random: Random): List<String> {
    val others = names.filter { it != result }.distinct()
    if (others.isEmpty()) return List(frames) { result }
    val shown = mutableListOf<String>()
    repeat(frames - 1) {
        val choices = others.filter { it != shown.lastOrNull() }.ifEmpty { others }
        shown += choices[random.nextInt(choices.size)]
    }
    return shown + result
}

/**
 * 센서의 측정 범위(m/s², Sensor.maximumRange)로 쓸 문턱값(g). 범위가 좁은 센서(±2g 등)는
 * SHAKE_THRESHOLD_G까지 못 올라가서 범위의 SHAKE_RANGE_RATIO로 낮춤. 범위를 모르면(0 이하) 그대로
 */
internal fun shakeThresholdFor(maximumRange: Float): Float =
    if (maximumRange <= 0f) SHAKE_THRESHOLD_G else minOf(SHAKE_THRESHOLD_G, maximumRange / EARTH_GRAVITY * SHAKE_RANGE_RATIO)

/**
 * 흔들기 판정. 가속도 센서(TYPE_ACCELEROMETER, 중력 포함, m/s²) 값을 하나씩 넣으면 흔들었는지 알려줌.
 *   - 중력 빼기: 저역 필터로 어림한 중력(천천히 변하는 부분)을 직접 뺌. TYPE_LINEAR_ACCELERATION이 없는 폰도 같게 동작.
 *     첫 값은 그대로 중력으로 봄 (들고 있던 기울기에서 시작)
 *   - 중력을 뺀 크기가 문턱값(thresholdG)을 넘는 순간(아래 → 위)이 SHAKE_WINDOW_MS 안에 두 번이면 한 번 흔든 것
 *   - 연출 중(busy)이거나 직전 판정 뒤 SHAKE_COOLDOWN_MS 안이면 무시 (그때 넘은 순간은 세지 않음)
 */
internal class ShakeJudge(private val thresholdG: Float = SHAKE_THRESHOLD_G) {
    private var gravity: FloatArray? = null
    private var above = false // 직전 값이 문턱값을 넘어 있었는지. 넘어 있는 동안은 한 번으로 셈
    private var firstPeakAt: Long? = null // 이번 흔들기에서 처음 넘은 시각
    private var shakenAt: Long? = null // 마지막으로 흔들었다고 판정한 시각

    /** 마지막 값에서 중력을 뺀 가속도 크기(g) */
    var lastLinearG = 0f
        private set

    /** timeMs = 센서 값의 시각(ms, 계속 늘어나는 값이면 됨). 흔들었다고 판정하면 true */
    fun onSample(x: Float, y: Float, z: Float, timeMs: Long, busy: Boolean): Boolean {
        val g = gravity ?: floatArrayOf(x, y, z).also { gravity = it }
        // 지금까지 어림한 중력을 빼고, 그다음 이 값으로 중력을 조금 갱신
        val lx = x - g[0]
        val ly = y - g[1]
        val lz = z - g[2]
        g[0] = GRAVITY_FILTER_ALPHA * g[0] + (1 - GRAVITY_FILTER_ALPHA) * x
        g[1] = GRAVITY_FILTER_ALPHA * g[1] + (1 - GRAVITY_FILTER_ALPHA) * y
        g[2] = GRAVITY_FILTER_ALPHA * g[2] + (1 - GRAVITY_FILTER_ALPHA) * z
        lastLinearG = sqrt(lx * lx + ly * ly + lz * lz) / EARTH_GRAVITY

        val nowAbove = lastLinearG > thresholdG
        val rising = nowAbove && !above
        above = nowAbove
        if (!rising) return false

        val cooling = shakenAt?.let { timeMs - it < SHAKE_COOLDOWN_MS } == true
        if (busy || cooling) {
            firstPeakAt = null
            return false
        }
        val first = firstPeakAt
        if (first != null && timeMs - first <= SHAKE_WINDOW_MS) {
            firstPeakAt = null
            shakenAt = timeMs
            return true
        }
        firstPeakAt = timeMs
        return false
    }
}
