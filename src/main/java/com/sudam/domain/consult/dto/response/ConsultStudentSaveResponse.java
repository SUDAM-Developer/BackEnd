package com.sudam.domain.consult.dto.response;

import java.time.LocalDateTime;

/**
 * 상담 학생 저장 · 수정 결과. 저장 직후 화면이 커리큘럼으로 넘어가므로 폼 값은 다시 내려주지 않는다.
 *
 * @param consultStudentId 커리큘럼 초안 요청 본문에 그대로 쓴다
 * @param curriculumId     이미 받은 커리큘럼. 커리큘럼 작업 전까지 항상 null
 * @param readOnly         과외로 만든 뒤면 true
 * @param updatedAt        마지막 저장 시각
 */
public record ConsultStudentSaveResponse(Long consultStudentId, Long curriculumId, boolean readOnly,
                                         LocalDateTime updatedAt) {
}
