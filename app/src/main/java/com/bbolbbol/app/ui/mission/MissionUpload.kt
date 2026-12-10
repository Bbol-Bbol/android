package com.bbolbbol.app.ui.mission

import com.bbolbbol.app.data.ApiException
import com.bbolbbol.app.data.ApiService
import com.bbolbbol.app.data.PhotoUploadResponse
import com.bbolbbol.app.data.apiCall
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

/** 올린 사진과 함께 서버에 전하는 임무 결과 (폼 필드 missionCode, missionPassed) */
data class MissionReport(val code: String, val passed: Boolean)

/**
 * 사진 업로드 결과.
 *   reported = 서버에 실제로 전해진 임무 결과. 임무 없이 올렸으면 null (판정 없는 임무, 판정 못 함, 아래 안전장치로 다시 올림)
 */
internal data class PhotoUpload(val response: PhotoUploadResponse, val reported: MissionReport?)

/**
 * 인증 사진을 올림. report가 있으면 임무 결과를 폼 필드로 같이 보냄.
 *
 * 폼 필드는 글자 그대로 보냄 (createFormData(이름, 값)). Retrofit 변환기가 JSON 하나뿐이라 글자를 변환기에 맡기면 따옴표가 붙음.
 *
 * 안전장치: 임무 필드를 보냈는데 서버가 입력값 오류(COMMON400)로 거절하면 임무 없이 한 번만 다시 올림.
 * 사진은 인증 하나에 한 번만 올릴 수 있어서, 임무 필드 때문에 사진과 사진 보너스까지 잃지 않게 하려는 것.
 * 다시 올린 것도 거절되면 그 실패를 그대로 돌려줌
 */
internal suspend fun uploadPhotoWithMission(
    api: ApiService,
    completionId: Long,
    jpeg: ByteArray,
    report: MissionReport?,
): Result<PhotoUpload> {
    suspend fun send(mission: MissionReport?): Result<PhotoUpload> = apiCall {
        api.uploadPhoto(
            completionId,
            MultipartBody.Part.createFormData("photo", "photo.jpg", jpeg.toRequestBody("image/jpeg".toMediaType())),
            mission?.let { MultipartBody.Part.createFormData("missionCode", it.code) },
            mission?.let { MultipartBody.Part.createFormData("missionPassed", it.passed.toString()) },
        )
    }.map { PhotoUpload(it, mission) }

    val first = send(report)
    val rejectedInput = (first.exceptionOrNull() as? ApiException)?.code == "COMMON400"
    return if (report != null && rejectedInput) send(null) else first
}
