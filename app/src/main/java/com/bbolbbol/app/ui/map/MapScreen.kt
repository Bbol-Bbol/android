package com.bbolbbol.app.ui.map

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.location.Location
import android.location.LocationManager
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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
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
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.PhotoUploadResponse
import com.bbolbbol.app.data.Place
import com.bbolbbol.app.data.PlaceDetail
import com.bbolbbol.app.data.QuestStore
import com.bbolbbol.app.data.RecommendationSection
import com.bbolbbol.app.data.RecommendedPlace
import com.bbolbbol.app.data.apiCall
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
import com.bbolbbol.app.ui.theme.BbolPastels
import com.bbolbbol.app.ui.theme.Celebration
import com.bbolbbol.app.ui.theme.FloatingErrorBanner
import com.bbolbbol.app.ui.theme.PawAvatar
import com.bbolbbol.app.ui.theme.PawIcon
import com.bbolbbol.app.ui.theme.PawPath
import com.bbolbbol.app.ui.theme.categoryColor
import com.bbolbbol.app.ui.userquest.UserQuestPlaceButton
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlin.coroutines.resume

// 내 위치를 모를 때(위치 권한이 없거나 아직 못 받음) 지도를 처음 열면 보여줄 위치(경복궁)와 첫 장소 검색 기준.
// 지도는 어딘가를 띄워야 해서 남겨 둠. 추천은 이 위치를 쓰지 않음 (내 위치나 지금 보고 있는 지도 한가운데 기준)
private val JONGNO: LatLng = LatLng.from(37.5796, 126.9770)

// ponytail: 검색 반경 고정(서버 최대 5000). 지도를 많이 축소해서 쓰게 되면 화면에 보이는 범위로 계산하기
private const val SEARCH_RADIUS_M = 2000

/** 마지막으로 검색한 자리에서 지도 가운데를 이만큼(m) 넘게 옮기면 [이 지역 재검색]을 보여줌 */
private const val RESEARCH_MOVE_M = 200.0

/** 지도 가운데(center)가 마지막으로 검색한 자리(searched)에서 충분히 멀어져서 [이 지역 재검색]을 보여줄지 */
internal fun needsResearch(searched: GeoPoint, center: GeoPoint): Boolean = distanceMeters(searched, center) > RESEARCH_MOVE_M

data class MapUiState(
    val places: List<Place> = emptyList(),
    val loading: Boolean = false,
    // [이 지역 재검색]을 보여줌. 지도를 손으로 옮겨서 검색한 자리를 벗어나면 true, 그 자리에서 다시 검색에 성공하면 false
    val showResearch: Boolean = false,
    val error: String? = null,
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
) {
    /** 바텀시트를 닫거나 다른 장소를 열 때 시트에 쓰는 값을 모두 비움. 길잡이(guiding)는 그대로 둬서 시트를 닫으면 길잡이로 돌아옴 */
    fun withoutSheet() = copy(
        selected = null, detail = null, detailError = null,
        checkingIn = false, checkIn = null, celebrate = false, checkInError = null,
        photoFor = null, uploadingPhoto = false, photo = null, photoError = null, focus = null,
    )

    /** 장소 상세를 열 때: 길잡이 장소가 아닌 다른 장소를 열면 길잡이를 닫음 (guideAfterOpening) */
    fun closingGuideUnless(placeId: Long) =
        if (guideAfterOpening(guiding, placeId) == guiding) this else copy(guiding = null, guideCamera = GuideCamera.DONE)
}

class MapViewModel : ViewModel() {
    private val _ui = MutableStateFlow(MapUiState())
    val ui = _ui.asStateFlow()
    private var loadJob: Job? = null
    private var detailJob: Job? = null
    private var recommendJob: Job? = null

    // 다른 탭에 갔다 오면 지도 화면이 새로 만들어지므로, 돌아왔을 때 이어서 보여줄 것을 여기에 남겨 둠
    var lastCamera: CameraPosition? = null // 마지막으로 보던 자리와 확대 정도
    var lastLocation: Location? = null // 마지막으로 받은 내 위치
    var cameraPlaced = false // 지도를 내 위치나 고른 장소로 한 번이라도 옮겼는지. 옮긴 뒤로는 보던 자리를 그대로 둠
    private var searchedAt: GeoPoint? = null // 마지막으로 장소를 검색한 자리. [이 지역 재검색]을 보여줄지 정할 때 씀

    init {
        loadPlaces(JONGNO.latitude, JONGNO.longitude)
        viewModelScope.launch {
            apiCall { Network.api.placeCategories() }.onSuccess { data -> _ui.update { it.copy(categories = data.categories) } }
        }
    }

    /** 지도 위 카테고리 버튼을 누르면 부름. null = 전체 */
    fun selectCategory(code: String?) = _ui.update { it.copy(category = code) }

    /**
     * (lat, lng) 주변 장소를 불러옴. 처음 들어올 때, 내 위치·고른 장소로 지도를 옮길 때, [이 지역 재검색]을 누를 때 부름.
     * 성공하면 [이 지역 재검색]을 숨기고, 실패하면 다시 누를 수 있게 그대로 둠
     */
    fun loadPlaces(lat: Double, lng: Double) {
        loadJob?.cancel() // 먼저 보낸 요청이 늦게 도착해서 새 결과를 덮어쓰지 않게
        searchedAt = GeoPoint(lat, lng)
        _ui.update { it.copy(loading = true, error = null) }
        loadJob = viewModelScope.launch {
            apiCall { Network.api.places(lat, lng, SEARCH_RADIUS_M) }
                .onSuccess { data -> _ui.update { it.copy(places = data.places, showResearch = false) } }
                .onFailure { e -> _ui.update { it.copy(error = e.message) } }
            _ui.update { it.copy(loading = false) }
        }
    }

    /** 지도 이동이 끝날 때마다 부름. 검색한 자리에서 충분히 벗어났으면 [이 지역 재검색]을 보여줌 */
    fun cameraMoved(lat: Double, lng: Double) {
        val searched = searchedAt ?: return
        if (needsResearch(searched, GeoPoint(lat, lng))) _ui.update { it.copy(showResearch = true) }
    }

    /** 마커를 누르면 부름. 바텀시트를 바로 띄우고 상세를 불러옴 */
    fun selectPlace(place: Place) {
        detailJob?.cancel() // 먼저 누른 장소의 응답이 늦게 도착해서 지금 장소를 덮어쓰지 않게
        _ui.update { it.withoutSheet().closingGuideUnless(place.placeId).copy(selected = place) }
        detailJob = viewModelScope.launch {
            apiCall { Network.api.place(place.placeId) }
                .onSuccess { data ->
                    _ui.update { it.copy(detail = data) }
                    findPhotoTarget(data)
                }
                .onFailure { e -> _ui.update { it.copy(detailError = e.message) } }
        }
    }

    /**
     * 오늘 이미 인증한 장소면, 그 인증에 아직 사진이 없는지 활동 일지에서 찾아서 [사진 올리기]를 보여줌.
     * 찾지 못하거나 요청이 실패하면 버튼만 안 보임
     */
    private suspend fun findPhotoTarget(detail: PlaceDetail) {
        if (!detail.isCompleted) return
        QuestStore.remove(detail.placeId) // 다른 기기에서 완료했을 수도 있음. 오늘 인증한 곳은 진행 중에서 뺌
        val today = LocalDate.now(ZoneId.of("Asia/Seoul")).toString() // 서버의 "오늘"은 한국 시간 기준
        apiCall { Network.api.myCompletions(from = today, to = today) }.onSuccess { log ->
            val target = log.completions.firstOrNull { it.placeId == detail.placeId && it.photoUrl == null }
            _ui.update { it.copy(photoFor = target?.completionId) }
        }
    }

    /**
     * 랭킹에서 고른 장소를 엶. 지금 지도에 없는 장소일 수 있어서,
     * 상세를 먼저 불러온 다음 시트를 띄우고 지도를 그 장소로 옮기게 함.
     * moveCamera = false면 지도를 옮기지 않음 (길잡이 카드의 [자세히 보기]·[도착 완료]: 길잡이가 맞춰 둔 화면을 그대로 둠).
     * checkInWith = 진행 중 띠나 홈의 [도착 완료]를 눌러 연 것이면 지금 위치를 받는 함수. 장소를 열자마자 도착 인증까지 함
     */
    fun openPlace(placeId: Long, moveCamera: Boolean = true, checkInWith: (suspend () -> Location?)? = null) {
        detailJob?.cancel()
        // 지도를 그 장소로 옮기며 여는 것(목록에서 고름)이면 그 핀만 보이게. 길잡이 카드에서 연 것은 길잡이 핀 거르기를 그대로 씀
        _ui.update { it.withoutSheet().closingGuideUnless(placeId).copy(focus = if (moveCamera) placeId else null) }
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
                    _ui.update { it.copy(selected = place, detail = detail, moveTo = if (moveCamera) place else it.moveTo) }
                    if (checkInWith != null && !detail.isCompleted) checkIn(placeId, checkInWith)
                    findPhotoTarget(detail)
                }
                .onFailure { e -> _ui.update { it.copy(error = e.message) } }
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
        _ui.update { it.withoutSheet() }
    }

    /**
     * 진행 중인 퀘스트의 길잡이 카드를 띄움 (홈의 진행 중인 퀘스트 줄, 퀘스트 뽑기의 [퀘스트 수락], 지도의 진행 중 띠).
     * 떠 있던 시트는 닫음. 서버 요청은 없고, 지도는 화면이 내 위치와 장소에 맞춤 (GuideCameraEffect)
     */
    fun openGuide(placeId: Long) {
        detailJob?.cancel()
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
        viewModelScope.launch {
            val location = freshLocation()
            val result = if (location == null) {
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
            if (result.isSuccess) {
                AppIcon.onProgress() // 아이콘의 발바닥이 다시 기운을 차림
                QuestStore.remove(placeId) // 진행 중 → 완료
            }
            _ui.update { ui ->
                // 성공했으면 마커를 회색(오늘 인증 완료)으로 바꿈
                val marked = if (result.isFailure) ui else ui.copy(
                    places = ui.places.map { if (it.placeId == placeId) it.copy(isCompleted = true) else it },
                )
                // 그 사이에 시트를 닫았거나 다른 장소를 열었으면 시트는 건드리지 않음
                if (ui.selected?.placeId != placeId) return@update marked
                marked.copy(
                    checkingIn = false,
                    checkIn = result.getOrNull(),
                    celebrate = result.isSuccess,
                    checkInError = rejectMessage(result.exceptionOrNull()),
                    photoFor = result.getOrNull()?.completionId,
                    detail = if (result.isFailure) ui.detail else ui.detail?.let {
                        it.copy(isCompleted = true, visitedBefore = true, completedCount = it.completedCount + 1)
                    },
                )
            }
        }
    }

    /** 축하 창을 닫음 */
    fun celebrated() = _ui.update { it.copy(celebrate = false) }

    /**
     * 찍은 사진을 도착 인증에 올림. 실패해도 인증과 기본 점수는 이미 처리됐으므로 다시 시도할 수 있음.
     * photo = 카메라 앱이 저장한 JPEG 파일
     */
    fun uploadPhoto(completionId: Long, photo: File) {
        _ui.update { it.copy(uploadingPhoto = true, photoError = null) }
        viewModelScope.launch {
            val result = runCatching { withContext(Dispatchers.IO) { photo.toUploadJpeg() } }.fold(
                onSuccess = { jpeg ->
                    val part = MultipartBody.Part.createFormData("photo", "photo.jpg", jpeg.toRequestBody("image/jpeg".toMediaType()))
                    apiCall { Network.api.uploadPhoto(completionId, part) }
                },
                onFailure = { Result.failure(Exception("사진을 읽지 못했어요. 다시 찍어 주세요.")) },
            )
            _ui.update { ui ->
                // 그 사이에 시트를 닫았거나 다른 장소를 열었으면 시트는 건드리지 않음
                if (ui.photoFor != completionId) return@update ui
                val error = result.exceptionOrNull()
                ui.copy(
                    uploadingPhoto = false,
                    photo = result.getOrNull(),
                    photoError = rejectMessage(error),
                    // 올렸거나, 다시 해도 안 되는 거절(마감이 지남, 이미 올림)이면 버튼을 치움
                    photoFor = if (result.isSuccess || photoClosed(error)) null else completionId,
                )
            }
        }
    }

    fun photoFailed(message: String) = _ui.update { it.copy(photoError = message) }
}

/** 사진을 몇 분의 1 크기로 읽을지. 긴 변이 maxSide 이하가 되는 가장 작은 정수 (1 = 그대로) */
internal fun sampleSizeFor(longSide: Int, maxSide: Int = 1920): Int = (longSide + maxSide - 1) / maxSide

/** 카메라로 찍은 사진을 올리기 좋게 줄임: 긴 변 1920px 이하의 JPEG. 원본은 수 MB라서 그대로 올리면 느림 */
private fun File.toUploadJpeg(): ByteArray {
    // ponytail: Android 8(API 26, 27)에는 ImageDecoder가 없어서 원본을 그대로 보냄. 10MB를 넘으면 서버가 거절함(FILE413)
    if (Build.VERSION.SDK_INT < 28) return readBytes()
    // ImageDecoder는 사진에 적힌 회전 정보(EXIF)를 반영해서 읽어 주므로, 세로로 찍은 사진이 눕지 않음
    val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(this)) { decoder, info, _ ->
        decoder.setTargetSampleSize(sampleSizeFor(maxOf(info.size.width, info.size.height)))
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE // 기본값(하드웨어 비트맵)은 compress가 안 됨
    }
    return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
}

/**
 *   placeToOpen    : 홈·랭킹에서 고른 장소. 들어오자마자 그 장소를 엶
 *   openHow        : 그 장소를 여는 방식. DETAIL = 상세 시트, GUIDE = 길잡이 카드(진행 중인 퀘스트일 때. 아니면 상세 시트),
 *                    COMPLETE = 홈의 [도착 완료]를 눌러 넘어온 것. 상세 시트를 열면서 도착 인증까지 함
 *   onCreateUserQuest: 장소 시트의 [이 장소로 같이 퀘스트 만들기] → 그 장소로 같이 퀘스트 만들기 화면 (ui/userquest/)
 */
@SuppressLint("MissingPermission") // 위치 요청은 권한이 있을 때만 함 (if (coarse))
@OptIn(ExperimentalMaterial3Api::class) // ModalBottomSheet
@Composable
fun MapScreen(
    placeToOpen: Long? = null,
    openHow: PlaceOpen = PlaceOpen.DETAIL,
    onPlaceOpened: () -> Unit = {},
    onCreateUserQuest: (placeId: Long) -> Unit = {},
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
    val photoFile = remember { File(context.cacheDir, "photos/checkin.jpg").apply { parentFile?.mkdirs() } }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val completionId = ui.photoFor
        if (saved && completionId != null) vm.uploadPhoto(completionId, photoFile)
    }
    fun takePhoto() {
        // 카메라 앱이 없는 기기에서는 launch가 예외를 던짐
        runCatching { cameraLauncher.launch(FileProvider.getUriForFile(context, "${context.packageName}.files", photoFile)) }
            .onFailure { vm.photoFailed("카메라를 열 수 없어요.") }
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

    // 지도가 준비됐을 때, 그리고 장소 목록·고른 카테고리·진행 중인 퀘스트·길잡이가 바뀔 때마다 마커를 다시 그림.
    // 길잡이 중에는 그 퀘스트의 핀만 그림 (다른 핀에 묻혀 어디인지 찾기 어렵지 않게. 길잡이를 닫으면 다시 다 보임)
    LaunchedEffect(map, ui.places, ui.category, accepted, ui.guiding, ui.focus, ui.selected) {
        // 상세를 연 장소의 핀은 검색 결과에 없거나 카테고리로 걸러져도 그림 (파티의 [지도에서 보기]처럼 먼 곳을 바로 열었을 때)
        val filtered = ui.places.filter { ui.category == null || it.category == ui.category }
        // 길잡이 중이면 그 퀘스트 핀만, 목록에서 장소를 열었으면 그 장소 핀만
        val only = ui.guiding ?: ui.focus
        val shown = onlyGuided(withSelected(filtered, ui.selected), only) { it.placeId }
        map?.let { showMarkers(it, shown, onlyGuided(accepted, only) { it.placeId }, density) }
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
    // 그 장소의 위치를 알게 되면 지도를 그곳으로 옮기고 주변 장소를 불러옴
    LaunchedEffect(map, ui.moveTo) {
        val readyMap = map ?: return@LaunchedEffect
        val place = ui.moveTo ?: return@LaunchedEffect
        readyMap.moveCamera(CameraUpdateFactory.newCenterPosition(LatLng.from(place.lat, place.lng)))
        vm.loadPlaces(place.lat, place.lng)
        vm.cameraPlaced = true
        vm.moved()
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
                    vm.cameraMoved(position.position.latitude, position.position.longitude)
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

        Column(
            Modifier.align(Alignment.TopCenter).onSizeChanged { guideLayout.top = it.height }.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // 카테고리 버튼: [전체] [유적지] [카페] ... 고른 카테고리의 마커만 지도에 보여줌
            if (ui.categories.isNotEmpty()) CategoryChips(ui.categories, ui.category, vm::selectCategory)
            // 지도를 옮겨서 검색한 자리를 벗어났을 때만 보임. 다시 검색해서 결과가 오면 사라짐
            if (ui.showResearch) ElevatedButton(
                onClick = {
                    // 지금 보고 있는 지도 한가운데를 기준으로 다시 검색
                    map?.cameraPosition?.position?.let { vm.loadPlaces(it.latitude, it.longitude) }
                },
                enabled = map != null && !ui.loading,
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (ui.loading) "불러오는 중..." else "이 지역 재검색")
            }
            // 지도 오류나 장소 불러오기 실패 알림. 모양은 theme의 공통 알림(FloatingErrorBanner)을 씀
            // 바깥 여백 12dp는 감싸는 Column의 padding(12.dp)이 이미 주므로 여기서는 modifier를 넘기지 않음
            (mapError?.let { "지도를 불러오지 못했어요. ($it)" } ?: ui.error)?.let { message ->
                FloatingErrorBanner(message)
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
        ModalBottomSheet(onDismissRequest = vm::closePlace) {
            PlaceSheet(
                name = place.name,
                ui = ui,
                blocker = ui.detail?.let {
                    checkInBlocker(it, coarse, fine, myLocation?.distanceTo(LatLng.from(place.lat, place.lng)))
                },
                accepted = accepted.any { it.placeId == place.placeId },
                onAccept = { ui.detail?.let { QuestStore.accept(AcceptedQuest(it.placeId, it.name, it.lat, it.lng, it.radius, it.expectedPoint, it.category)) } },
                onGiveUp = { QuestStore.remove(place.placeId) },
                onCheckIn = { vm.checkIn(place.placeId) { locationClient.freshLocation() } },
                onTakePhoto = ::takePhoto,
                onCreateUserQuest = {
                    scope.launch {
                        vm.closePlace()
                        // 시트가 빠진 화면이 한 번 그려진 뒤에 넘어감. 바로 넘어가면 탭이 바뀌는 동안 시트가 남아 비침
                        withFrameNanos { }
                        onCreateUserQuest(place.placeId)
                    }
                },
            )
        }
    }

    // 방금 인증에 성공했으면 장소 시트 위에 축하 창(폭죽)
    ui.checkIn?.takeIf { ui.celebrate }?.let { done ->
        Celebration(
            title = "퀘스트 달성!",
            lines = celebrationLines(done),
            onDismiss = vm::celebrated,
        )
    }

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
 * 마커를 눌렀을 때 뜨는 장소 상세. 이름은 바로 보여주고, 나머지는 상세(ui.detail)가 도착하면 보여줌.
 * 퀘스트 흐름: [퀘스트 수락] → 진행 중 → 장소에 도착하면 [도착 완료] → [사진 올리기](보너스)
 *   blocker  = [도착 완료]를 누를 수 없는 이유(누를 수 있으면 null)
 *   accepted = 수락해서 진행 중인 퀘스트인지
 */
@OptIn(ExperimentalLayoutApi::class) // FlowRow
@Composable
private fun PlaceSheet(
    name: String,
    ui: MapUiState,
    blocker: String?,
    accepted: Boolean,
    onAccept: () -> Unit,
    onGiveUp: () -> Unit,
    onCheckIn: () -> Unit,
    onTakePhoto: () -> Unit,
    onCreateUserQuest: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val detail = ui.detail
    val error = ui.detailError
    Column(
        Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // 분류 칩. Surface가 글자색을 바탕색에 맞춰 줌 (primaryContainer -> onPrimaryContainer)
        // 추천 근거 배지(예: "20대 남성 인기")도 같은 모양으로 붙임. 많으면 다음 줄로 넘어감
        if (detail != null) FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = CircleShape) {
                Text(detail.categoryName, Modifier.padding(horizontal = 12.dp, vertical = 5.dp), style = MaterialTheme.typography.labelLarge)
            }
            if (detail.isHot) Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = CircleShape) {
                Text(HOT_LABEL, Modifier.padding(horizontal = 12.dp, vertical = 5.dp), style = MaterialTheme.typography.labelLarge)
            }
            detailBadgeTags(detail).forEach { tag ->
                Surface(color = tag.kind.color(), shape = CircleShape) {
                    Text(tag.text, Modifier.padding(horizontal = 12.dp, vertical = 5.dp), style = MaterialTheme.typography.labelLarge)
                }
            }
            if (accepted) Surface(color = MaterialTheme.colorScheme.primary, shape = CircleShape) {
                Text("진행 중", Modifier.padding(horizontal = 12.dp, vertical = 5.dp), style = MaterialTheme.typography.labelLarge)
            }
        }
        Text(name, style = MaterialTheme.typography.headlineMedium)
        when {
            error != null -> Text(error, color = MaterialTheme.colorScheme.error)
            detail == null -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
            else -> {
                Text(detail.roadAddress ?: detail.address, color = MaterialTheme.colorScheme.onSurfaceVariant)
                detail.phone?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                // 점수 카드. "첫 방문 300점 + 사진 보너스 50점"은 두 줄로 나눠서 보여줌
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                ) {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        PawAvatar(MaterialTheme.colorScheme.surface, 40.dp)
                        Column {
                            val points = pointText(detail).split(" + ")
                            Text(points[0], style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            points.getOrNull(1)?.let {
                                Text("+ $it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.tertiary)
                            }
                        }
                    }
                }
                if (detail.completedCount > 0) {
                    Text("지금까지 ${detail.completedCount}번 인증된 곳이에요.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                // 방금 완료했으면 결과를, 아직 수락 전이면 [퀘스트 수락]을, 진행 중이면 [도착 완료]를 보여줌
                val done = ui.checkIn
                if (done != null) {
                    Text(
                        "${if (done.isFirstVisit) "첫 방문" else "재방문"} ${done.earnedPoint}점을 받았어요! " +
                            "지금까지 모은 점수는 ${done.totalPoint}점이에요.",
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else if (!accepted && !detail.isCompleted) {
                    Button(onClick = onAccept, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                        Icon(PawIcon, contentDescription = null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("퀘스트 수락", style = MaterialTheme.typography.titleLarge)
                    }
                    Text("수락하면 홈과 지도에 진행 중인 퀘스트로 표시돼요.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    // 오늘 이미 인증한 곳도 여기로 옴 (버튼은 꺼져 있고 아래에 이유가 보임)
                    Button(
                        onClick = onCheckIn,
                        enabled = blocker == null && !ui.checkingIn,
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (ui.checkingIn) "완료하는 중..." else "도착 완료", style = MaterialTheme.typography.titleLarge)
                    }
                    // 완료에 실패했으면 그 이유를, 아니면 버튼을 누를 수 없는 이유나 도착 안내를 보여줌
                    if (ui.checkInError != null) {
                        Text(ui.checkInError, color = MaterialTheme.colorScheme.error)
                    } else if (blocker != null) {
                        Text(blocker, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Text("장소에 도착했어요! 도착 완료를 눌러 주세요.", color = MaterialTheme.colorScheme.primary)
                    }
                    if (accepted) TextButton(onClick = onGiveUp, modifier = Modifier.fillMaxWidth()) { Text("퀘스트 포기") }
                }
                // 사진: 방금 올렸으면 결과를, 올릴 수 있는 인증이 있으면 [사진 올리기]를 보여줌
                val photo = ui.photo
                if (photo != null) {
                    Text(
                        if (photo.bonusPoint > 0) {
                            "사진 보너스 ${photo.bonusPoint}점을 받아서 모두 ${photo.totalPoint}점이 됐어요."
                        } else {
                            "사진을 올렸어요."
                        },
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else {
                    if (ui.photoFor != null) {
                        Button(onClick = onTakePhoto, enabled = !ui.uploadingPhoto, modifier = Modifier.fillMaxWidth()) {
                            Text(photoButtonText(done, ui.uploadingPhoto))
                        }
                    }
                    // 버튼을 치운 뒤에도(마감이 지남, 이미 올림) 왜 못 올렸는지는 보여줌
                    if (ui.photoError != null) {
                        Text(ui.photoError, color = MaterialTheme.colorScheme.error)
                    } else if (ui.photoFor != null) {
                        Text(photoHint(done), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                UserQuestPlaceButton(onClick = onCreateUserQuest) // 이 장소로 같이 퀘스트 만들기 (ui/userquest/)
                // 별점과 리뷰는 서버가 주지 않아서 카카오맵 장소 페이지로 보냄. 열 수 있는 앱이 없으면 아무 일도 안 함
                TextButton(
                    onClick = { runCatching { uriHandler.openUri(detail.kakaoPlaceUrl) } },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("카카오맵에서 보기") }
            }
        }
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
 * 지도 위 카테고리 버튼 줄: [전체] [유적지] [카페] ... 옆으로 밀어서 봄.
 * 버튼의 색 점은 그 카테고리의 마커 색. selected = 고른 카테고리 코드(null = 전체)
 * 지도 화면 것인데, 활동 일지(ActivityLogScreen.kt)가 가져다 씀 → private 대신 internal.
 * 쓰는 곳:
 *  - MapScreen        : 지도 위에 떠 있는 버튼 (elevated = true, 그림자 있음)
 *  - ActivityLogScreen: 활동 일지 목록 위 (elevated = false, 그림자 없음)
 * 활동 일지에서 칩을 빼게 되면 internal → private로 돌리고, elevated / contentPadding 옵션도 지워도 됨
 * (지도는 두 옵션 모두 기본값을 씀)
 */
@Composable
internal fun CategoryChips(
    categories: List<Category>,
    selected: String?,
    onSelect: (code: String?) -> Unit,
    modifier: Modifier = Modifier,
    elevated: Boolean = true,
    contentPadding: Dp = 0.dp,
) {
    Row(
        modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = contentPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val all = listOf<Pair<String?, String>>(null to "전체") + categories.map { it.code to it.name }
        all.forEach { (code, name) ->
            val on = code == selected
            val color = code?.let(::categoryColor) ?: MaterialTheme.colorScheme.primary
            Surface(
                selected = on,
                onClick = { onSelect(code) },
                shape = CircleShape,
                // 고른 버튼은 그 카테고리 색을 옅게 칠하고 테두리를 두름
                color = if (on) color.copy(alpha = 0.22f).compositeOver(MaterialTheme.colorScheme.surface) else MaterialTheme.colorScheme.surface,
                border = if (on) BorderStroke(1.5.dp, color) else null,
                shadowElevation = if (elevated) 2.dp else 0.dp, // 그림자는 elevated일 때만
            ) {
                Row(
                    Modifier.height(36.dp).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(Modifier.size(10.dp).background(color, CircleShape))
                    Text(name, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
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

/** 퀘스트 완료 축하 창의 내용. 사진 보너스가 남아 있으면 같이 알려줌 */
internal fun celebrationLines(done: CompletionResponse): List<String> = listOfNotNull(
    "${if (done.isFirstVisit) "첫 방문" else "재방문"} ${done.earnedPoint}점을 받았어요!",
    if (done.photoBonusPoint > 0) "사진을 올리면 ${done.photoBonusPoint}점을 더 받아요." else null,
)

/** [사진 올리기] 버튼 글자. 방금 완료한 퀘스트에 보너스가 남아 있으면 점수를 같이 보여줌 */
internal fun photoButtonText(done: CompletionResponse?, uploading: Boolean): String = when {
    uploading -> "사진 올리는 중..."
    done != null && done.photoBonusPoint > 0 -> "사진 올리고 +${done.photoBonusPoint}점 받기"
    else -> "사진 올리기"
}

/** 꼬리표 색 종류. 뽈뽈 추천 = tertiary(노랑), 인기 = secondary, 카테고리 = primary (장소 시트의 분류 칩과 같은 색) */
internal enum class TagKind { CURATED, POPULAR, CATEGORY }

/** 퀘스트 줄·장소 시트에 붙이는 꼬리표 하나 */
internal data class RowTag(val text: String, val kind: TagKind)

/** 뽈뽈 추천 꼬리표 글자. 배지를 안 주는 옛 서버 응답(isHot만 있음)일 때 씀 */
private const val HOT_LABEL = "뽈뽈 추천"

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
private fun TagKind.color(): ComposeColor = when (this) {
    TagKind.CURATED -> MaterialTheme.colorScheme.tertiaryContainer
    TagKind.POPULAR -> MaterialTheme.colorScheme.secondaryContainer
    TagKind.CATEGORY -> MaterialTheme.colorScheme.primaryContainer
}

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
            Box(Modifier.size(40.dp).background(BbolPastels[3], CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        } else {
            PawAvatar(MaterialTheme.colorScheme.tertiaryContainer, 40.dp)
        }
        Column(Modifier.weight(1f)) {
            Text(
                name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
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

/** [사진 올리기] 아래의 안내. done = 이 시트에서 방금 한 인증. 전에 인증해 둔 장소를 연 것이면 null */
internal fun photoHint(done: CompletionResponse?): String = when {
    // 일지에는 첫 방문인지가 없어서, 올릴 수 있는지(첫 방문은 1시간이 지나면 서버가 받지 않음)는 올려 봐야 앎
    done == null -> "오늘 인증에 사진을 올릴 수 있어요. 첫 방문이었다면 인증하고 1시간 안에 올려야 해요."
    done.photoBonusPoint > 0 -> "1시간 안에 사진을 올리면 ${done.photoBonusPoint}점을 더 받아요."
    else -> "사진을 올리면 활동 일지에 남아요."
}

/**
 * [도착 완료]를 누를 수 없는 이유. 누를 수 있으면 null.
 * distance = 내 위치에서 장소까지의 거리(m). 내 위치를 아직 모르면 null
 */
internal fun checkInBlocker(detail: PlaceDetail, coarse: Boolean, fine: Boolean, distance: Float?): String? = when {
    detail.isCompleted -> "오늘은 이미 인증했어요. 내일 다시 인증할 수 있어요."
    !coarse -> "위치 권한을 허용하면 도착을 인증할 수 있어요."
    !fine -> "정확한 위치를 허용해야 도착을 인증할 수 있어요."
    distance == null -> "내 위치를 찾고 있어요."
    distance > detail.radius ->
        "장소에서 ${distance.toInt()}m 떨어져 있어요. ${detail.radius}m 안으로 오면 완료할 수 있어요."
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
    else -> e?.message
}

/** 다시 시도해도 사진을 올릴 수 없는 거절인지 (마감이 지났거나 이미 올림) */
internal fun photoClosed(e: Throwable?): Boolean = when ((e as? ApiException)?.code) {
    "COMPLETION4004", "COMPLETION4091" -> true
    else -> false
}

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
 * 지도 위 마커를 지금 장소 목록으로 바꿈. 핀 색 = 카테고리 색(Color.kt의 categoryColor).
 *   - 진행 중인 퀘스트: 속까지 칠한 큰 핀. 검색 범위나 고른 카테고리 밖이어도 항상 그림
 *   - 오늘 인증 완료: 회색 핀에 체크
 *   - 뽈뽈 추천: 핀 오른쪽 위에 노란 점
 * 핀과 이름을 다른 레이어에 그림: 핀은 항상 다 보여주고, 이름은 서로 겹치면 한쪽을 숨김.
 * (한 레이어에서 겹침을 막으면 가까이 붙은 장소는 핀까지 사라짐)
 */
private fun showMarkers(map: KakaoMap, places: List<Place>, accepted: List<AcceptedQuest>, density: Float) {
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
        val inProgress = place.placeId in acceptedIds && !place.isCompleted
        val hot = place.isHot && !place.isCompleted
        val color = if (place.isCompleted) 0xFFB4B1C8.toInt() else categoryColor(place.category).toArgb()
        // 같은 모양의 핀은 한 번만 만들어 다시 씀 (id가 같으면 markerStyle이 만들어 둔 것을 돌려줌)
        val dot = markerStyle(map, "pin-$color-$inProgress-${place.isCompleted}-$hot", density) {
            // 진행 중인 핀은 1.3배로 크게
            pinBitmap(color, if (inProgress) density * 1.3f else density, check = place.isCompleted, filled = inProgress, badge = hot)
        }
        // tag = 눌렀을 때 어떤 장소인지 알려고 붙여 둠. 동그라미를 눌러도 이름을 눌러도 열림
        dots.addLabel(LabelOptions.from(position).setStyles(dot).setTag(place))
        names.addLabel(
            LabelOptions.from(position)
                // 투명한 핀 아래에 이름만 보임
                .setStyles(markerStyle(map, "name", density) { pinBitmap(Color.TRANSPARENT, density) })
                .setTexts(LabelTextBuilder().setTexts(place.name))
                // 이름끼리 겹치면 rank가 큰 쪽을 남김: 진행 중인 퀘스트 > 추천 장소 > 그 밖의 장소 > 오늘 인증한 장소
                .setRank(if (inProgress) 3 else if (place.isCompleted) 0 else if (place.isHot) 2 else 1)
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

/**
 * 물방울 모양 핀. 색이 투명이면 이름 라벨용으로 자리만 차지하는 빈 그림.
 *   check  = 발바닥 대신 체크를 그림 (오늘 인증 완료)
 *   filled = 흰 동그라미 없이 속까지 칠하고 그림을 흰색으로 (진행 중인 퀘스트)
 *   badge  = 오른쪽 위에 노란 점 (뽈뽈 추천)
 */
private fun pinBitmap(color: Int, density: Float, check: Boolean = false, filled: Boolean = false, badge: Boolean = false): Bitmap {
    val r = 15 * density // 머리(동그란 부분) 반지름
    val height = 38 * density
    val bitmap = Bitmap.createBitmap((2 * r).toInt(), height.toInt(), Bitmap.Config.ARGB_8888)
    if (color == Color.TRANSPARENT) return bitmap
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = color
    canvas.drawCircle(r, r, r, paint)
    // 꼬리: 머리 양옆에서 아래 끝으로 모이는 세모
    canvas.drawPath(
        Path().apply {
            moveTo(r * 0.24f, r * 1.65f)
            lineTo(r, height)
            lineTo(r * 1.76f, r * 1.65f)
            close()
        },
        paint,
    )
    if (!filled) {
        paint.color = Color.WHITE
        canvas.drawCircle(r, r, r * 0.66f, paint)
    }
    // 발바닥이나 체크(24x24 기준 path)를 14dp 크기로 줄여 머리 한가운데에 그림
    paint.color = if (filled) Color.WHITE else color
    val scale = 14 * density / 24
    val icon = PathParser.createPathFromPathData(if (check) CheckPath else PawPath)
    // 발바닥은 path가 조금 아래로 치우쳐 있어서 살짝 올림
    icon.transform(Matrix().apply { setScale(scale, scale); postTranslate(r - 12 * scale, r - (if (check) 12.5f else 11.3f) * scale) })
    canvas.drawPath(icon, paint)
    if (badge) {
        paint.color = Color.WHITE
        canvas.drawCircle(r * 1.6f, r * 0.4f, r * 0.36f, paint)
        paint.color = 0xFFFFC94D.toInt()
        canvas.drawCircle(r * 1.6f, r * 0.4f, r * 0.25f, paint)
    }
    return bitmap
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
