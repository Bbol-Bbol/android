package com.bbolbbol.app.ui.mission

import android.graphics.Bitmap
import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.LocalModel
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.custom.CustomImageLabelerOptions
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

// ======================================================================
// 사진에 이름표를 붙이는 모델을 불러서 임무를 판정함. 판정 규칙은 MissionJudge.kt
//
//   기본 모델   ML Kit 이미지 인식의 번들판(앱에 들어 있음. 처음 쓸 때 내려받지 않음). 이름표 447개, 영어
//   전용 모델   뽈뽈 전용 모델(assets/ml/mission_model.tflite, 8.5MB). MobileNetV2에 분류 층만 새로 학습해서
//               기본 모델이 모르는 것(테이크아웃 잔, 책)을 보완함. 분류는 5개: book, dessert, drink, other, skytree
//               학습 사진은 Openverse에서 받은 CC 라이선스 사진 (사진별 출처는 학습 폴더의 credits.csv)
//               다시 학습하면 assets/ml/의 두 파일을 바꾸고, 분류 이름이 달라졌으면 아래 CUSTOM_MISSION_CLASSES도 고침
//
// 두 모델은 같이 돌리고 하나라도 통과면 통과 (judgeWith). 카메라를 여는 순간에 모델을 미리 불러 둠 (MissionLabeler.warmUp).
// 전용 모델을 못 불러오면(파일 없음, 읽기 실패) 그 사진은 판정 못 함이 되고, 그 뒤로는 기본 모델만으로 판정함 (customModelBroken)
// ======================================================================

/** 모델 하나가 이 시간 안에 못 끝내면 그 모델의 결과는 없는 것으로 봄 (시간은 모델마다 따로 잼. judgeWith) */
internal const val JUDGE_TIMEOUT_MS = 5_000L

/** 모델 실패를 logcat에 남길 때의 태그 */
private const val LOG_TAG = "MissionLabeler"

/** 기본 모델에서 받을 이름표의 최소 확신도. 통과 기준(MissionJudge.kt)보다 낮게 받아서, 통과는 못 해도 "무엇인가는 봤다"를 구분함 */
private const val LABEL_MIN_CONFIDENCE = 0.3f

/** 뽈뽈 전용 모델 파일 (assets 안의 경로). 분류 이름(labels.txt)과 입력 정규화 값은 이 파일의 메타데이터에 들어 있고 ML Kit이 거기서 읽음 */
internal const val CUSTOM_MODEL_ASSET = "ml/mission_model.tflite"

/**
 * 전용 모델에서 받을 분류의 최소 확신도. 0이라서 다섯 분류를 모두 받음 (확신도를 다 더하면 1).
 * 통과 기준(CUSTOM_LABEL_CONFIDENCE)은 MissionJudge.kt가 따로 봄. 기본 모델처럼 0.3부터 받으면 어느 분류도 0.3을 못 넘은 사진이
 * "찾는 것이 아님"(불통과)이 아니라 "판정 못 함"이 됨
 */
private const val CUSTOM_MIN_CONFIDENCE = 0f

/**
 * 뽈뽈 전용 모델의 분류와 임무를 잇는 표. 임무 코드 → 그 임무로 인정하는 분류 이름 (모델의 labels.txt에 적힌 그대로).
 * 표에 있는 임무는 전용 모델로도 판정하고(둘 중 하나라도 통과면 통과), 기본 이름표가 없는 임무(도서관의 책)는 이 표로 판정하는 임무가 됨 (PlaceMission.judged)
 *   - other(그 밖의 사진) 분류는 어디에도 잇지 않아서 어느 임무도 통과시키지 않음
 *   - 문화유산의 "지붕과 하늘"에는 skytree를 잇지 않음: 지붕이 있어야 하는 임무인데 skytree는 하늘과 나무만 찍어도 높게 나옴
 */
internal val CUSTOM_MISSION_CLASSES: Map<String, Set<String>> = mapOf(
    "CAFE_DRINK" to setOf("drink"),
    "CAFE_DESSERT" to setOf("dessert"),
    "LIBRARY_BOOK" to setOf("book"),
    "PARK_SKY_TREE" to setOf("skytree"),
)

/**
 * 이 기기에서 전용 모델을 못 쓰는지. 판정하다가 기본 모델은 사진을 읽었는데 전용 모델만 실패하면(파일을 못 읽음, 라이브러리 오류)
 * true가 되고, 앱을 다시 켤 때까지 그대로임. 시간 안에 못 끝낸 것은 고장으로 보지 않음.
 * true면 전용 모델을 부르지 않고(usesCustomModel), 전용 모델로만 판정하던 임무(도서관의 책)는 판정 없는 임무로 돌아감 (PlaceMission.judged)
 * → 받을 수 없는 임무 보너스를 의뢰서의 목표 줄 점수에 보이지 않음. 목표 줄 점수와 [사진 올리기]는 그릴 때마다 judged를 다시 봄
 */
@Volatile
internal var customModelBroken = false

/** 이 임무를 전용 모델로도 판정하는지: 위 표에 이어진 분류가 있고, 이 기기에서 전용 모델을 쓸 수 있음. 아니면 전용 모델을 부르지 않음 */
internal val PlaceMission.usesCustomModel: Boolean get() = !customModelBroken && code in CUSTOM_MISSION_CLASSES

/** 사진 한 장에 이름표를 붙이는 모델 하나. 실패하면 예외를 던짐 */
internal fun interface LabelModel {
    suspend fun label(image: InputImage): List<MissionLabel>

    /** 모델을 미리 불러 둠 (MissionLabeler.warmUp). 미리 할 일이 없는 모델은 그대로 둠 */
    fun warmUp() {}
}

/**
 * 찍은 사진으로 임무를 판정함.
 *   defaultModel = 기본 모델, customModel = 뽈뽈 전용 모델(null이면 기본 모델만 씀)
 *   log = 모델이 실패했을 때 남길 글을 받음. 예외의 종류와 글만 남기고 사진은 남기지 않음
 */
internal class MissionLabeler(
    private val defaultModel: LabelModel = DefaultLabelModel,
    private val customModel: LabelModel? = CustomLabelModel,
    private val log: (String) -> Unit = { Log.w(LOG_TAG, it) },
) {
    /**
     * 이 임무를 판정할 모델을 미리 불러 둠. 카메라를 여는 순간에 부름 (MapViewModel.warmUpMission):
     * 사진을 찍는 동안 모델을 다 읽어서, 첫 판정이 모델(전용 모델은 8.5MB)을 읽느라 제한 시간에 걸리지 않게 함.
     * 판정 없는 임무면 아무 일도 안 함. 실패하면 기록만 함 (판정할 때 같은 실패가 다시 나고, 거기서 판정 못 함으로 처리함)
     */
    fun warmUp(mission: PlaceMission?) {
        if (mission?.judged != true) return
        warmUp(defaultModel, custom = false)
        if (mission.usesCustomModel) customModel?.let { warmUp(it, custom = true) }
    }

    private fun warmUp(model: LabelModel, custom: Boolean) = try {
        model.warmUp()
    } catch (e: Exception) {
        log(failureText(custom, e))
    } catch (e: LinkageError) {
        log(failureText(custom, e))
    }

    /**
     * bitmap = 올리려고 줄여 둔 비트맵을 그대로 씀 (원본 해상도로 다시 읽으면 메모리를 많이 씀). 못 읽었으면 null → 판정 못 함
     * rotation = 사진을 바로 세우려면 돌려야 하는 각도 (0, 90, 180, 270)
     * 전용 모델은 이 임무에 이어진 분류가 있을 때만 부름. 전용 모델만 실패하면 이 기기에서는 못 쓰는 것으로 적어 둠 (customModelBroken)
     */
    suspend fun judge(bitmap: Bitmap?, rotation: Int, mission: PlaceMission): MissionVerdict {
        if (bitmap == null) return MissionVerdict.UNKNOWN
        val image by lazy { InputImage.fromBitmap(bitmap, rotation) }
        return judgeWith(
            mission,
            default = { defaultModel.label(image) },
            custom = customModel?.takeIf { mission.usesCustomModel }?.let { model -> { model.label(image) } },
            onError = { custom, error -> log(failureText(custom, error)) },
            onCustomBroken = { customModelBroken = true },
        )
    }
}

/** 모델이 실패했을 때 남기는 글: 어느 모델인지, 예외의 종류와 글 */
private fun failureText(custom: Boolean, error: Throwable): String =
    "${if (custom) "전용" else "기본"} 모델 실패: ${error.javaClass.simpleName}: ${error.message}"

/**
 * 모델을 돌려 임무를 판정함. 모델과 떼어 놓아서 단위 테스트로 확인함 (MissionJudgeTest). 결과를 합치는 규칙은 MissionJudge.kt의 judgeBoth
 *   default, custom = 사진에 이름표를 붙이는 일. 실패하면 예외를 던짐. custom은 임무가 전용 모델의 분류에 이어져 있을 때만 돌림
 *   onError         = 모델이 실패할 때마다 부름 (기록용). 첫 인자 = 전용 모델인지
 *   onCustomBroken  = 기본 모델은 사진을 읽었는데 전용 모델이 실패했을 때 부름. 시간 안에 못 끝낸 것은 실패가 아님
 *
 * 두 모델을 같이 시작하고, 시간은 모델마다 따로 잼 (저마다 timeoutMs)
 *   - 기본 모델이 시간 안에 못 끝내거나 실패하면 판정 못 함 (전용 모델만으로는 판정하지 않음)
 *   - 기본 모델만으로 결과가 정해지면(통과, 화면을 찍은 사진) 전용 모델을 기다리지 않고 그만두게 함
 *   - 전용 모델이 시간 안에 못 끝내거나 실패하면 판정 못 함 (불통과로 못 박지 않음)
 * 19-B 계획의 "5초 안에 결과가 없으면 판정 못 함"(두 모델을 한 제한 시간으로 묶음)과 달라짐:
 * 전용 모델이 늦거나 실패해도 기본 모델이 통과시킨 사진은 바로 통과임
 */
internal suspend fun judgeWith(
    mission: PlaceMission,
    default: suspend () -> List<MissionLabel>,
    custom: (suspend () -> List<MissionLabel>)? = null,
    timeoutMs: Long = JUDGE_TIMEOUT_MS,
    onError: (custom: Boolean, error: Throwable) -> Unit = { _, _ -> },
    onCustomBroken: () -> Unit = {},
): MissionVerdict = coroutineScope {
    val customRun = custom?.takeIf { mission.code in CUSTOM_MISSION_CLASSES }
        ?.let { model -> async { attempt(timeoutMs, model) { onError(true, it) } } }
    val labels = attempt(timeoutMs, default) { onError(false, it) }?.getOrNull()
    val verdict = judgeBoth(labels, mission, usesCustom = customRun != null) {
        val run = customRun?.await() // 시간 안에 못 끝냈으면 null
        if (run?.isFailure == true) onCustomBroken()
        run?.getOrNull()
    }
    // 기본 모델만으로 결과가 정해졌으면 전용 모델을 그만두게 함. 안 그러면 이 함수가 전용 모델이 끝날 때까지(길면 timeoutMs) 돌아가지 않음
    customRun?.cancel()
    verdict
}

/**
 * 모델 하나를 timeoutMs 안에 돌림. 이름표를 받았으면 성공, 모델이 실패했으면 실패(예외), 시간 안에 못 끝냈으면 null.
 * 취소(시트를 닫음, 결과가 필요 없어짐)는 그대로 위로 올림.
 * LinkageError = 모델의 네이티브 라이브러리나 클래스를 못 불러옴 (UnsatisfiedLinkError, NoClassDefFoundError 등).
 * Exception이 아니라서 따로 잡음. 안 잡으면 판정을 부른 쪽(viewModelScope)에서 앱이 죽음. 그 밖의 Error(메모리 부족 등)는 그대로 둠.
 * 모델의 클라이언트를 처음 만드는 일, 전용 모델 파일을 읽는 일, 사진을 InputImage로 바꾸는 일도 model() 안에서 일어나서 같은 길로 옴
 */
private suspend fun attempt(
    timeoutMs: Long,
    model: suspend () -> List<MissionLabel>,
    onError: (Throwable) -> Unit,
): Result<List<MissionLabel>>? = withTimeoutOrNull(timeoutMs) {
    try {
        Result.success(model())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        onError(e)
        Result.failure(e)
    } catch (e: LinkageError) {
        onError(e)
        Result.failure(e)
    }
}

/**
 * ML Kit 기본 모델. 클라이언트는 처음 쓸 때(warmUp이나 첫 판정) 한 번 만들어 앱이 떠 있는 동안 다시 씀.
 * 디버그 빌드의 시험 화면(LabelSpikeActivity)도 두 모델을 직접 부름
 */
internal object DefaultLabelModel : LabelModel {
    private val client by lazy {
        ImageLabeling.getClient(ImageLabelerOptions.Builder().setConfidenceThreshold(LABEL_MIN_CONFIDENCE).build())
    }

    override suspend fun label(image: InputImage): List<MissionLabel> =
        client.process(image).await().map { MissionLabel(it.text, it.confidence) }

    override fun warmUp() = client.let { }
}

/**
 * 뽈뽈 전용 모델. ML Kit의 맞춤 모델 인식으로 assets의 모델 파일을 부름. 이름표의 text가 분류 이름("drink")임.
 * 클라이언트는 기본 모델처럼 한 번만 만듦 (warmUp이나 첫 판정 때). ML Kit은 클라이언트를 만들 때 자기 작업 스레드에서 모델 파일을 읽기 시작함.
 * 파일이 없거나 읽지 못하면 판정(process)이 실패해서 예외가 나고, 부른 쪽(judgeWith)이 전용 모델의 결과가 없는 것으로 봄
 */
internal object CustomLabelModel : LabelModel {
    private val client by lazy {
        val model = LocalModel.Builder().setAssetFilePath(CUSTOM_MODEL_ASSET).build()
        ImageLabeling.getClient(CustomImageLabelerOptions.Builder(model).setConfidenceThreshold(CUSTOM_MIN_CONFIDENCE).build())
    }

    override suspend fun label(image: InputImage): List<MissionLabel> =
        client.process(image).await().map { MissionLabel(it.text.trim(), it.confidence) }

    override fun warmUp() = client.let { }
}

/** ML Kit의 Task를 기다림. 실패하면 그 예외를 던지고, Task가 취소되면 기다리던 쪽도 바로 취소함 (제한 시간까지 기다리지 않음) */
private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { continuation.resume(it) }
    addOnFailureListener { continuation.resumeWithException(it) }
    addOnCanceledListener { continuation.cancel() }
}
