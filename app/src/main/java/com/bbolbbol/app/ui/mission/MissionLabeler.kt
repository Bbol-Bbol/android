package com.bbolbbol.app.ui.mission

import android.graphics.Bitmap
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
// 두 모델은 같이 돌리고 하나라도 통과면 통과. 전용 모델을 못 불러오면(파일 없음, 읽기 실패) 기본 모델만으로 판정함
// ======================================================================

/** 판정을 이 시간 안에 못 끝내면 "판정 못 함"으로 봄 */
internal const val JUDGE_TIMEOUT_MS = 5_000L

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

/** 이 임무를 전용 모델로도 판정하는지: 위 표에 이어진 분류가 있음. 없는 임무에는 전용 모델을 부르지 않음 */
internal val PlaceMission.usesCustomModel: Boolean get() = code in CUSTOM_MISSION_CLASSES

/** 사진 한 장에 이름표를 붙이는 모델 하나. 실패하면 예외를 던짐 */
internal fun interface LabelModel {
    suspend fun label(image: InputImage): List<MissionLabel>
}

/**
 * 찍은 사진으로 임무를 판정함.
 *   defaultModel = 기본 모델, customModel = 뽈뽈 전용 모델(null이면 기본 모델만 씀)
 */
internal class MissionLabeler(
    private val defaultModel: LabelModel = DefaultLabelModel,
    private val customModel: LabelModel? = CustomLabelModel,
) {
    /**
     * bitmap = 올리려고 줄여 둔 비트맵을 그대로 씀 (원본 해상도로 다시 읽으면 메모리를 많이 씀). 못 읽었으면 null → 판정 못 함
     * rotation = 사진을 바로 세우려면 돌려야 하는 각도 (0, 90, 180, 270)
     * 전용 모델은 이 임무에 이어진 분류가 있을 때만 부름
     */
    suspend fun judge(bitmap: Bitmap?, rotation: Int, mission: PlaceMission): MissionVerdict {
        if (bitmap == null) return MissionVerdict.UNKNOWN
        val image by lazy { InputImage.fromBitmap(bitmap, rotation) }
        return judgeWith(
            mission,
            default = { defaultModel.label(image) },
            custom = customModel?.takeIf { mission.usesCustomModel }?.let { model -> { model.label(image) } },
        )
    }
}

/**
 * 모델을 불러 임무를 판정함. 모델과 떼어 놓아서 단위 테스트로 확인함 (MissionJudgeTest).
 *   default, custom = 사진에 이름표를 붙이는 일. 실패하면 예외를 던짐
 * 기본 모델이 실패하면 이름표가 없는 것으로, 전용 모델이 실패하면 전용 모델이 없는 것으로 봄.
 * timeoutMs 안에 끝나지 않으면 판정 못 함 (두 모델은 같이 돌림)
 */
internal suspend fun judgeWith(
    mission: PlaceMission,
    default: suspend () -> List<MissionLabel>,
    custom: (suspend () -> List<MissionLabel>)? = null,
    timeoutMs: Long = JUDGE_TIMEOUT_MS,
): MissionVerdict = withTimeoutOrNull(timeoutMs) {
    coroutineScope {
        val customLabels = custom?.let { async { labelsOrNull(it) } }
        judge(labelsOrNull(default).orEmpty(), mission, customLabels?.await())
    }
} ?: MissionVerdict.UNKNOWN

/**
 * 모델이 실패하면 null. 취소(시간 초과, 시트를 닫음)는 그대로 위로 올림.
 * LinkageError = 모델의 네이티브 라이브러리나 클래스를 못 불러옴 (UnsatisfiedLinkError, NoClassDefFoundError 등).
 * Exception이 아니라서 따로 잡음. 안 잡으면 판정을 부른 쪽(viewModelScope)에서 앱이 죽음. 그 밖의 Error(메모리 부족 등)는 그대로 둠.
 * 모델의 클라이언트를 처음 만드는 일, 전용 모델 파일을 읽는 일, 사진을 InputImage로 바꾸는 일도 model() 안에서 일어나서 같은 길로 옴
 */
private suspend fun labelsOrNull(model: suspend () -> List<MissionLabel>): List<MissionLabel>? = try {
    model()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    null
} catch (e: LinkageError) {
    null
}

/** ML Kit 기본 모델. 클라이언트는 처음 판정할 때(label 안에서) 한 번 만들어 앱이 떠 있는 동안 다시 씀. 디버그 빌드의 시험 화면(LabelSpikeActivity)도 두 모델을 직접 부름 */
internal object DefaultLabelModel : LabelModel {
    private val client by lazy {
        ImageLabeling.getClient(ImageLabelerOptions.Builder().setConfidenceThreshold(LABEL_MIN_CONFIDENCE).build())
    }

    override suspend fun label(image: InputImage): List<MissionLabel> =
        client.process(image).await().map { MissionLabel(it.text, it.confidence) }
}

/**
 * 뽈뽈 전용 모델. ML Kit의 맞춤 모델 인식으로 assets의 모델 파일을 부름. 이름표의 text가 분류 이름("drink")임.
 * 클라이언트는 기본 모델처럼 처음 판정할 때 한 번 만들고, 모델 파일은 그 첫 판정(process) 때 읽음.
 * 파일이 없거나 읽지 못하면 process가 실패해서 예외가 나고, 부른 쪽(labelsOrNull)이 전용 모델이 없는 것으로 봄
 */
internal object CustomLabelModel : LabelModel {
    private val client by lazy {
        val model = LocalModel.Builder().setAssetFilePath(CUSTOM_MODEL_ASSET).build()
        ImageLabeling.getClient(CustomImageLabelerOptions.Builder(model).setConfidenceThreshold(CUSTOM_MIN_CONFIDENCE).build())
    }

    override suspend fun label(image: InputImage): List<MissionLabel> =
        client.process(image).await().map { MissionLabel(it.text.trim(), it.confidence) }
}

/** ML Kit의 Task를 기다림. 실패하면 그 예외를 던지고, Task가 취소되면 기다리던 쪽도 바로 취소함 (제한 시간까지 기다리지 않음) */
private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { continuation.resume(it) }
    addOnFailureListener { continuation.resumeWithException(it) }
    addOnCanceledListener { continuation.cancel() }
}
