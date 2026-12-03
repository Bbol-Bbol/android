package com.bbolbbol.app.ui.draw

import android.content.Context
import android.location.Location
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bbolbbol.app.R
import com.bbolbbol.app.data.AcceptedQuest
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.Place
import com.bbolbbol.app.data.QuestStore
import com.bbolbbol.app.data.apiCall
import com.bbolbbol.app.ui.home.FindingLocation
import com.bbolbbol.app.ui.home.GeoPoint
import com.bbolbbol.app.ui.home.LocationGuide
import com.bbolbbol.app.ui.home.RecommendCard
import com.bbolbbol.app.ui.home.distanceMeters
import com.bbolbbol.app.ui.map.distanceText
import com.bbolbbol.app.ui.mypage.CARD_H_PADDING
import com.bbolbbol.app.ui.mypage.fetchCategoryNames
import com.bbolbbol.app.ui.theme.PawAvatar
import com.bbolbbol.app.ui.theme.PawIcon
import com.bbolbbol.app.ui.theme.categoryColor
import kotlin.random.Random
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// =====================================================================================
// 퀘스트 뽑기 바텀시트 (홈 맨 위 [퀘스트 뽑기]). 내 위치 2km 안에서 추천 퀘스트나 카테고리 하나를 골라 그중 한 곳을 뽑음.
//   1) 고르기: [추천 퀘스트] 칩 + 카테고리 칩(뽑을 수 있는 곳 수, 0곳은 흐림) → [뽑기] 또는 휴대폰 흔들기
//   2) 연출: 후보 이름이 슬롯처럼 돌다가 느려지며 멈춤 + 짧은 진동.
//      [뽑기]로 시작하면 [멈춤]을 누르거나 5초 뒤, 흔들어서 시작하면 2초 뒤 저절로 멈춤. 후보가 1곳이면 바로 결과
//   3) 결과: [퀘스트 수락](기기에 저장 → 지도에서 그 장소를 "진행 중"으로 엶), [자세히 보기], [다시 뽑기], [다른 카테고리].
//      그 장소 쪽을 가리키는 나침반 화살표와 거리 (QuestCompass.kt)
// 뽑는 규칙(후보, 무게, 셔플 백, 흔들기 판정)은 QuestDraw.kt. 시트를 닫으면 뽑은 기록을 비움
// =====================================================================================

/** 시트의 단계 */
internal enum class DrawStage {
    PICK, // 범위 고르기
    SPIN, // 이름이 도는 중
    STOPPING, // 결과를 정했고 느려지며 멈추는 중
    RESULT, // 결과 카드
}

internal data class DrawUiState(
    val loading: Boolean = false, // 2km 안 장소·추천을 받는 중
    val error: String? = null,
    val categoryNames: Map<String, String> = emptyMap(), // 카테고리 코드 → 이름 (서버 순서). 칩 순서로 씀
    val places: List<Place>? = null, // 2km 안 장소 (GET /places, 최대 200곳). 못 받았으면 null
    val byCategory: Map<String, List<Place>> = emptyMap(), // places가 잘려서 카테고리만 다시 받은 장소
    val categoryLoading: Boolean = false, // 카테고리만 다시 받는 중
    val recommended: List<DrawCandidate>? = null, // 추천 후보 (2km로 자름). 못 받았으면 null
    val source: DrawSource = DrawSource.Recommended, // 고른 범위. 처음엔 추천 퀘스트
    val stage: DrawStage = DrawStage.PICK,
    val spinBy: SpinStart = SpinStart.BUTTON,
    val spinNames: List<String> = emptyList(), // 도는 동안 보여줄 후보 이름
    val result: DrawCandidate? = null, // 뽑힌 곳 (STOPPING, RESULT)
    val drawCount: Int = 0, // 지금까지 뽑은 횟수. 같은 단계에서 다시 뽑았을 때도 진동하려고 씀
) {
    val spinning: Boolean get() = stage == DrawStage.SPIN || stage == DrawStage.STOPPING
}

class QuestDrawViewModel : ViewModel() {
    private val _ui = MutableStateFlow(DrawUiState())
    internal val ui = _ui.asStateFlow()

    private var from: GeoPoint? = null // 후보를 받은 기준 위치. 시트를 열 때 한 번 정함
    private var loadJob: Job? = null
    private var categoryJob: Job? = null
    private var bags: Map<DrawSource, DrawBag> = emptyMap() // 범위마다 셔플 백
    private val random = Random.Default

    // 진행 중인 퀘스트는 기기에만 저장돼 있음 (팀 앱은 서버 수락 API를 아직 안 씀)
    private val acceptedIds: Set<Long> get() = QuestStore.accepted.value.map { it.placeId }.toSet()

    /** 시트가 열리고 내 위치를 알면 부름. 이미 열려 있으면 다시 받지 않음 (5초마다 오는 위치로 매번 받지 않게) */
    internal fun open(at: GeoPoint, categoryNames: Map<String, String>) {
        if (from != null) return
        from = at
        _ui.update { it.copy(categoryNames = categoryNames) }
        load()
    }

    /** 2km 안 장소(최대 200곳)와 추천(구역마다 10곳)을 한 번에 받음. 카테고리 이름이 없으면 같이 받음 */
    fun retry() = load()

    private fun load() {
        val at = from ?: return
        loadJob?.cancel()
        _ui.update { it.copy(loading = true, error = null) }
        loadJob = viewModelScope.launch {
            val placesCall = async { apiCall { Network.api.places(at.lat, at.lng, DRAW_RADIUS_M, size = PLACE_FETCH_SIZE) } }
            val recommendCall = async { apiCall { Network.api.recommendedPlaces(at.lat, at.lng, size = RECOMMEND_FETCH_SIZE) } }
            val namesCall = if (_ui.value.categoryNames.isEmpty()) async { fetchCategoryNames() } else null
            val places = placesCall.await()
            val recommended = recommendCall.await()
            val names = namesCall?.await()
            _ui.update { s ->
                s.copy(
                    loading = false,
                    error = listOfNotNull(places.exceptionOrNull(), recommended.exceptionOrNull(), names?.exceptionOrNull())
                        .firstOrNull()?.message,
                    // 실패한 것은 전에 받은 값을 그대로 둠
                    places = places.getOrNull()?.places ?: s.places,
                    byCategory = if (places.isSuccess) emptyMap() else s.byCategory,
                    recommended = recommended.getOrNull()?.let { recommendedCandidates(it.sections) } ?: s.recommended,
                    categoryNames = names?.getOrNull() ?: s.categoryNames,
                )
            }
            loadCategoryIfNeeded()
        }
    }

    /** 범위(추천 퀘스트 또는 카테고리 하나)를 고름. 연출 중에는 무시 */
    internal fun select(source: DrawSource) {
        if (_ui.value.spinning) return
        categoryJob?.cancel()
        _ui.update { it.copy(source = source, stage = DrawStage.PICK, result = null, categoryLoading = false) }
        loadCategoryIfNeeded()
    }

    /** 2km 안 장소가 200곳으로 꽉 차서 잘렸을 수 있으면, 고른 카테고리만 category=로 다시 받음 */
    private fun loadCategoryIfNeeded() {
        val s = _ui.value
        val code = (s.source as? DrawSource.Category)?.code ?: return
        val places = s.places ?: return
        val at = from ?: return
        if (!isTruncated(places.size) || code in s.byCategory) return
        categoryJob?.cancel()
        _ui.update { it.copy(categoryLoading = true) }
        categoryJob = viewModelScope.launch {
            val result = apiCall { Network.api.places(at.lat, at.lng, DRAW_RADIUS_M, size = PLACE_FETCH_SIZE, category = code) }
            _ui.update { st ->
                st.copy(
                    categoryLoading = false,
                    byCategory = result.getOrNull()?.let { st.byCategory + (code to it.places) } ?: st.byCategory,
                    error = result.exceptionOrNull()?.message ?: st.error,
                )
            }
        }
    }

    /** 고른 범위에서 지금 뽑을 수 있는 곳. 아직 못 받았으면 빈 목록 */
    private fun drawableNow(s: DrawUiState): List<DrawCandidate> =
        candidatesIn(s.source, s.places, s.byCategory, s.recommended)?.let { drawable(it, acceptedIds) }.orEmpty()

    /**
     * [뽑기]·[다시 뽑기]·흔들기. 연출 중이면 무시. 뽑을 곳이 없으면 고르기 단계로 돌아가 이유를 보여줌.
     * 후보가 1곳이면 돌지 않고 바로 결과. 그 밖에는 이름을 돌리기 시작함 (멈추는 건 화면이 시간을 재서 stop을 부름)
     */
    internal fun start(by: SpinStart) {
        val s = _ui.value
        if (s.spinning) return
        val candidates = drawableNow(s)
        when {
            candidates.isEmpty() -> _ui.update { it.copy(stage = DrawStage.PICK, result = null) }
            candidates.size == 1 -> pick(candidates, DrawStage.RESULT)
            else -> _ui.update {
                it.copy(stage = DrawStage.SPIN, spinBy = by, spinNames = candidates.map { c -> c.name }.shuffled(random), result = null)
            }
        }
    }

    /** [멈춤]을 누르거나 저절로 멈출 때. 결과는 이 순간 셔플 백에서 정하고, 화면은 그 장소에 맞춰 느려지며 멈춤 */
    fun stop() {
        val s = _ui.value
        if (s.stage != DrawStage.SPIN) return
        val candidates = drawableNow(s)
        if (candidates.isEmpty()) _ui.update { it.copy(stage = DrawStage.PICK) } else pick(candidates, DrawStage.STOPPING)
    }

    private fun pick(candidates: List<DrawCandidate>, next: DrawStage) {
        val source = _ui.value.source
        val (picked, bag) = drawFrom(candidates, bags[source] ?: DrawBag(), random) ?: return
        bags = bags + (source to bag)
        _ui.update { it.copy(stage = next, result = picked, drawCount = it.drawCount + 1) }
    }

    /** 느려지는 연출이 끝나면 화면이 부름 */
    fun reveal() = _ui.update { if (it.stage == DrawStage.STOPPING) it.copy(stage = DrawStage.RESULT) else it }

    /** [다른 카테고리] */
    fun backToPick() = _ui.update { if (it.spinning) it else it.copy(stage = DrawStage.PICK, result = null) }

    /** 시트를 닫으면 부름. 뽑은 기록(셔플 백)과 받은 장소를 모두 비움 */
    fun close() {
        loadJob?.cancel()
        categoryJob?.cancel()
        from = null
        bags = emptyMap()
        _ui.value = DrawUiState()
    }
}

/**
 * 퀘스트 뽑기 시트의 내용. HomeScreen이 ModalBottomSheet 안에 띄움.
 *   card, location : 홈이 받는 내 위치 상태(recommendCard)와 위치. 위치를 모르면 홈 추천 카드와 같은 안내를 보여줌
 *   categoryNames  : 홈이 받아 둔 카테고리 이름. 비어 있으면 시트가 받음
 *   onAllowOnMap   : [지도에서 허용] → 시트를 닫고 지도 탭 (위치 권한은 지도 탭이 요청함)
 *   onRetryLocation: [다시 확인]·[다시 시도] → 위치를 처음부터 다시 받음
 *   onOpenPlace    : [퀘스트 수락](기기에 저장한 뒤)·[자세히 보기] → 시트를 닫고 지도에서 그 장소를 엶
 */
@Composable
internal fun QuestDrawSheet(
    card: RecommendCard,
    location: Location?,
    categoryNames: Map<String, String>,
    onAllowOnMap: () -> Unit,
    onRetryLocation: () -> Unit,
    onOpenPlace: (placeId: Long) -> Unit,
    vm: QuestDrawViewModel = viewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val accepted by QuestStore.accepted.collectAsStateWithLifecycle()
    val acceptedIds = remember(accepted) { accepted.map { it.placeId }.toSet() }
    val context = LocalContext.current
    val canShake = remember { hasAccelerometer(context) }

    // 후보를 받을 내 위치. 모르면 null이고 홈 추천 카드와 같은 안내를 보여줌
    val at = location?.takeIf { card == RecommendCard.READY }?.let { GeoPoint(it.latitude, it.longitude) }
    val ready = at != null
    // 위치를 처음 알게 되면 그 위치로 후보를 받음 (그 뒤로 위치가 바뀌어도 시트를 닫기 전까지는 그대로)
    LaunchedEffect(ready) { at?.let { vm.open(it, categoryNames) } }
    // 시트를 닫으면 뽑은 기록을 비움 (ViewModel은 홈 화면이 살아 있는 동안 남아 있어서)
    DisposableEffect(vm) { onDispose { vm.close() } }

    // 시트가 열려 있고 화면이 보이는 동안만 흔들기를 받음. 연출 중에 흔든 것은 무시
    if (ready) ShakeDetector(busy = ui.spinning) { vm.start(SpinStart.SHAKE) }

    // 슬롯에 보이는 이름. 도는 동안은 SPIN_FRAME_MS마다 바뀌고, 멈출 때는 점점 느려지다가 결과에서 멈춤
    var shown by remember { mutableStateOf("") }
    LaunchedEffect(ui.stage, ui.drawCount) {
        when (ui.stage) {
            DrawStage.SPIN -> {
                val names = ui.spinNames.ifEmpty { return@LaunchedEffect }
                val limit = autoStopMs(ui.spinBy)
                var elapsed = 0L
                var i = 0
                while (elapsed < limit) {
                    shown = names[i++ % names.size]
                    delay(SPIN_FRAME_MS)
                    elapsed += SPIN_FRAME_MS
                }
                vm.stop() // 안 누르면 저절로 멈춤
            }
            DrawStage.STOPPING -> {
                val result = ui.result ?: return@LaunchedEffect
                slowdownNames(ui.spinNames, result.name, SLOWDOWN_FRAMES_MS.size, Random.Default)
                    .zip(SLOWDOWN_FRAMES_MS)
                    .forEach { (name, ms) ->
                        shown = name
                        delay(ms)
                    }
                vm.reveal()
            }
            DrawStage.RESULT -> vibrateShort(context) // 멈출 때 짧은 진동 (후보가 1곳이라 바로 결과가 나와도)
            DrawStage.PICK -> Unit
        }
    }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.padding(horizontal = SHEET_PADDING), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_dice), contentDescription = null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Text("퀘스트 뽑기", style = MaterialTheme.typography.headlineMedium)
        }
        when {
            // 내 위치를 모르면 홈 추천 카드와 같은 안내
            !ready -> {
                SheetText("내 위치 2km 안의 퀘스트 중 하나를 골라 드려요.")
                // 안내는 카드 여백(CARD_H_PADDING) 기준이라 시트 여백에 맞게 조금 더 들임
                Box(Modifier.padding(horizontal = SHEET_PADDING - CARD_H_PADDING)) {
                    when (card) {
                        RecommendCard.NEED_PERMISSION -> LocationGuide("위치를 허용하면 내 주변 퀘스트를 뽑아 드려요", "지도에서 허용", onAllowOnMap)
                        RecommendCard.GPS_OFF -> LocationGuide("휴대폰 위치(GPS)를 켜면 내 주변 퀘스트를 뽑아 드려요", "다시 확인", onRetryLocation)
                        RecommendCard.NOT_FOUND -> LocationGuide("내 위치를 찾지 못했어요", "다시 시도", onRetryLocation)
                        // READY인데 위치가 아직 없는 아주 짧은 순간도 여기
                        RecommendCard.FINDING, RecommendCard.READY -> FindingLocation()
                    }
                }
            }
            ui.stage == DrawStage.PICK -> PickContent(ui, acceptedIds, canShake, vm)
            ui.spinning -> SpinContent(ui, shown, onStop = vm::stop)
            else -> ui.result?.let { result ->
                ResultContent(
                    ui = ui,
                    result = result,
                    here = location,
                    canShake = canShake,
                    onAccept = {
                        // 지도 상세의 [퀘스트 수락]과 같이 기기에 저장함. 지도에서 그 장소가 "진행 중"으로 열림
                        QuestStore.accept(
                            AcceptedQuest(result.placeId, result.name, result.lat, result.lng, result.radius, result.expectedPoint, result.category),
                        )
                        onOpenPlace(result.placeId)
                    },
                    onDetail = { onOpenPlace(result.placeId) },
                    onAgain = { vm.start(SpinStart.BUTTON) },
                    onBack = vm::backToPick,
                )
            }
        }
    }
}

/** 시트 안 좌우 여백 (다른 바텀시트와 같음) */
private val SHEET_PADDING = 24.dp

@Composable
private fun SheetText(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) =
    Text(text, Modifier.padding(horizontal = SHEET_PADDING), style = MaterialTheme.typography.bodyMedium, color = color)

/** 범위 이름. 추천 퀘스트, 또는 카테고리 이름 (모르면 코드) */
private fun sourceName(source: DrawSource, categoryNames: Map<String, String>): String = when (source) {
    DrawSource.Recommended -> "추천 퀘스트"
    is DrawSource.Category -> categoryNames[source.code] ?: source.code
}

/** 1) 고르기: 칩 줄 + 고른 범위의 상태 + [뽑기] */
@OptIn(ExperimentalLayoutApi::class) // FlowRow
@Composable
private fun PickContent(ui: DrawUiState, acceptedIds: Set<Long>, canShake: Boolean, vm: QuestDrawViewModel) {
    SheetText("내 위치 2km 안의 퀘스트 중 하나를 골라 드려요. 어디서 뽑을까요?")
    if (ui.loading && ui.places == null && ui.recommended == null) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = SHEET_PADDING, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Text("근처 퀘스트를 모으는 중이에요", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }

    // 칩: [추천 퀘스트] + 카테고리 (서버 순서). 카테고리 이름을 못 받았으면 받은 장소의 카테고리 코드로
    val codes = ui.categoryNames.keys.toList().ifEmpty { ui.places.orEmpty().map { it.category }.filter { it.isNotEmpty() }.distinct() }
    val counts = remember(codes, ui.places, ui.byCategory, acceptedIds) {
        ui.places?.let { categoryCounts(codes, it, ui.byCategory, acceptedIds) }.orEmpty()
    }
    val recommendCount = remember(ui.recommended, acceptedIds) { ui.recommended?.let { ChipCount(drawable(it, acceptedIds).size) } }
    FlowRow(
        Modifier.padding(horizontal = SHEET_PADDING),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DrawChip(
            label = "추천 퀘스트",
            count = recommendCount,
            selected = ui.source == DrawSource.Recommended,
            color = MaterialTheme.colorScheme.tertiary,
            onClick = { vm.select(DrawSource.Recommended) },
        )
        codes.forEach { code ->
            DrawChip(
                label = ui.categoryNames[code] ?: code,
                count = counts[code],
                selected = ui.source == DrawSource.Category(code),
                color = categoryColor(code),
                onClick = { vm.select(DrawSource.Category(code)) },
            )
        }
    }

    ui.error?.let { error ->
        Row(Modifier.fillMaxWidth().padding(start = SHEET_PADDING, end = SHEET_PADDING - 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(error, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = vm::retry, enabled = !ui.loading) { Text("다시 시도") }
        }
    }

    // 고른 범위의 상태: 받는 중 / 뽑을 곳이 없는 이유 / 후보 수
    val name = sourceName(ui.source, ui.categoryNames)
    val inRange = candidatesIn(ui.source, ui.places, ui.byCategory, ui.recommended)
    val candidates = inRange?.let { drawable(it, acceptedIds) }.orEmpty()
    val reason = inRange?.let { emptyReason(ui.source, it, acceptedIds) }
    when {
        inRange == null && (ui.loading || ui.categoryLoading) -> Row(
            Modifier.padding(horizontal = SHEET_PADDING),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Text("$name 퀘스트를 모으는 중이에요", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        inRange == null -> Unit // 받기에 실패함. 위의 [다시 시도]
        reason != null -> {
            val onlyCompleted = inRange.none { it.placeId in acceptedIds && !it.isCompleted }
            SheetText(emptyMessage(reason, name, onlyCompleted), MaterialTheme.colorScheme.onSurface)
            when (reason) {
                EmptyReason.NONE_NEARBY -> OutlinedButton(
                    onClick = { vm.select(DrawSource.Recommended) },
                    modifier = Modifier.padding(horizontal = SHEET_PADDING),
                ) { Text("추천 중에서 뽑기") }
                EmptyReason.NO_RECOMMEND -> SheetText("위의 카테고리를 골라 보세요.")
                EmptyReason.ALL_DONE -> Unit
            }
        }
        else -> SheetText("$name ${candidates.size}곳 중에서 하나를 뽑아요. 안 가 본 곳이 먼저 나올 확률이 높아요.")
    }

    Button(
        onClick = { vm.start(SpinStart.BUTTON) },
        enabled = candidates.isNotEmpty(),
        modifier = Modifier.fillMaxWidth().padding(horizontal = SHEET_PADDING).height(56.dp),
    ) {
        Icon(painterResource(R.drawable.ic_dice), contentDescription = null, Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
        Text("뽑기", style = MaterialTheme.typography.titleLarge)
    }
    if (canShake && candidates.isNotEmpty()) {
        Text(
            "휴대폰을 흔들어도 돼요",
            Modifier.fillMaxWidth().padding(horizontal = SHEET_PADDING),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * 뽑기 범위 칩. 지도의 카테고리 버튼(CategoryChips)과 같은 모양이고, 이름 뒤에 뽑을 수 있는 곳 수를 붙임.
 * 0곳인 칩은 흐리지만 누를 수 있음 (누르면 왜 없는지 알려줌). count가 null이면 아직 못 받은 것
 */
@Composable
private fun DrawChip(label: String, count: ChipCount?, selected: Boolean, color: Color, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        selected = selected,
        onClick = onClick,
        shape = CircleShape,
        // 고른 칩은 그 카테고리 색을 옅게 칠하고 테두리를 두름 (지도와 같음)
        color = if (selected) color.copy(alpha = 0.22f).compositeOver(colors.surface) else colors.surface,
        border = if (selected) BorderStroke(1.5.dp, color) else BorderStroke(1.dp, colors.outlineVariant),
        modifier = Modifier.alpha(if (count?.dimmed == true) 0.38f else 1f),
    ) {
        Row(
            Modifier.height(36.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(Modifier.size(10.dp).background(color, CircleShape))
            Text(label, style = MaterialTheme.typography.labelLarge)
            count?.let { Text(it.text, style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant) }
        }
    }
}

/** 2) 연출: 슬롯처럼 도는 이름 + [멈춤] */
@Composable
private fun SpinContent(ui: DrawUiState, shown: String, onStop: () -> Unit) {
    SheetText("${sourceName(ui.source, ui.categoryNames)}에서 뽑는 중...")
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().padding(horizontal = SHEET_PADDING).height(104.dp),
    ) {
        Box(Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            Text(
                shown.ifEmpty { ui.spinNames.firstOrNull().orEmpty() }, // 처음 한 프레임이 비어 보이지 않게
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
    Button(
        onClick = onStop,
        enabled = ui.stage == DrawStage.SPIN, // 멈추는 중에는 이미 결과가 정해짐
        modifier = Modifier.fillMaxWidth().padding(horizontal = SHEET_PADDING).height(56.dp),
    ) { Text("멈춤", style = MaterialTheme.typography.titleLarge) }
    Text(
        if (ui.spinBy == SpinStart.SHAKE) "잠시 뒤 저절로 멈춰요" else "누르지 않으면 5초 뒤에 저절로 멈춰요",
        Modifier.fillMaxWidth().padding(horizontal = SHEET_PADDING),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

/** 3) 결과 카드와 버튼. here = 지금 내 위치 (5초마다 바뀜). 모르면 받을 때 서버가 잰 거리 */
@Composable
private fun ResultContent(
    ui: DrawUiState,
    result: DrawCandidate,
    here: Location?,
    canShake: Boolean,
    onAccept: () -> Unit,
    onDetail: () -> Unit,
    onAgain: () -> Unit,
    onBack: () -> Unit,
) {
    SheetText("${sourceName(ui.source, ui.categoryNames)}에서 뽑았어요!", MaterialTheme.colorScheme.primary)
    val meters = here?.let { distanceMeters(GeoPoint(it.latitude, it.longitude), GeoPoint(result.lat, result.lng)) }
        ?: result.distance?.toDouble()
    ResultCard(result, ui.categoryNames[result.category], meters, here)

    Column(Modifier.padding(horizontal = SHEET_PADDING), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onAccept, modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Icon(PawIcon, contentDescription = null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("퀘스트 수락", style = MaterialTheme.typography.titleLarge)
        }
        OutlinedButton(onClick = onDetail, modifier = Modifier.fillMaxWidth()) { Text("자세히 보기") }
        Row(Modifier.fillMaxWidth()) {
            TextButton(onClick = onAgain, modifier = Modifier.weight(1f)) {
                Icon(painterResource(R.drawable.ic_dice), contentDescription = null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("다시 뽑기")
            }
            TextButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("다른 카테고리") }
        }
        if (canShake) {
            Text(
                "흔들어도 다시 뽑아요",
                Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * 뽑힌 장소 카드: 카테고리·첫 방문 꼬리표, 이름, 나침반 화살표와 거리·걸어서 걸리는 시간, 받을 점수.
 * here = 지금 내 위치. 나침반 화살표는 센서가 있고 정확할 때만 보임 (QuestCompass.kt)
 */
@OptIn(ExperimentalLayoutApi::class) // FlowRow
@Composable
private fun ResultCard(result: DrawCandidate, categoryName: String?, meters: Double?, here: Location?) {
    // 결과 카드가 보이는 동안만 나침반 센서를 켬
    val compass = rememberCompass(here)
    val arrow = arrowTo(here?.let { GeoPoint(it.latitude, it.longitude) }, GeoPoint(result.lat, result.lng), compass.heading)
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().padding(horizontal = SHEET_PADDING),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                categoryName?.let { name ->
                    val color = categoryColor(result.category)
                    Surface(color = color.copy(alpha = 0.22f).compositeOver(MaterialTheme.colorScheme.surface), shape = CircleShape) {
                        Row(
                            Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(Modifier.size(8.dp).background(color, CircleShape))
                            Text(name, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                if (!result.visitedBefore) Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = CircleShape) {
                    Text("첫 방문", Modifier.padding(horizontal = 12.dp, vertical = 5.dp), style = MaterialTheme.typography.labelLarge)
                }
            }
            Text(result.name, style = MaterialTheme.typography.headlineMedium)
            meters?.let {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    arrow?.let { degrees -> CompassArrow(degrees.toFloat()) }
                    Column(Modifier.weight(1f)) {
                        Text(
                            "여기서 ${distanceText(it.toFloat())} · 걸어서 약 ${walkMinutes(it)}분",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        when {
                            arrow != null -> Text("화살표 쪽으로 가면 돼요", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            // 센서는 있는데 정확도가 낮거나 아직 방향을 모름 → 화살표 없이 거리만
                            compass.hasSensor && here != null -> Text(
                                "방향을 잡는 중이에요",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PawAvatar(MaterialTheme.colorScheme.surface, 40.dp)
                Column {
                    Text("${result.expectedPoint}점", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text(
                        if (result.visitedBefore) "재방문이라 절반을 받아요" else "도착을 인증하면 받아요",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** 멈출 때 짧은 진동 (기존 VIBRATE 권한) */
private fun vibrateShort(context: Context) {
    context.getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createOneShot(STOP_VIBRATION_MS, VibrationEffect.DEFAULT_AMPLITUDE))
}
