package com.sudam.domain.tutoring.service;

import com.sudam.domain.tutoring.dto.request.TutoringCreateRequest;
import com.sudam.domain.tutoring.dto.response.TextbookAddResponse;
import com.sudam.domain.tutoring.entity.Textbook;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.enums.ProgressUnit;
import com.sudam.domain.tutoring.enums.TutoringStatus;
import com.sudam.domain.tutoring.exception.TutoringException;
import com.sudam.domain.tutoring.exception.code.TutoringErrorCode;
import com.sudam.domain.tutoring.repository.TextbookRepository;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 과외를 만든 뒤 교재 추가 (과외당 1~5권).
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TextbookService {

    private static final int MAX_TEXTBOOKS = 5;

    private final TutoringRepository tutoringRepository;
    private final TextbookRepository textbookRepository;

    /***
     * 함수 기능: 교재를 한 권 추가한다. 과외 행을 잠가 동시에 추가해도 5권을 넘지 않게 한다.
     * @throws TutoringException 과외 없음(404_2) · 종료(409_2) · 5권 초과(409_5) · CUSTOM인데 단위 이름 없음(400_5)
     */
    @Transactional
    public TextbookAddResponse add(Long teacherId, Long tutoringId, TutoringCreateRequest.TextbookItem item) {
        Tutoring tutoring = tutoringRepository.findByIdForUpdate(tutoringId)
                .filter(found -> !found.isDeleted() && found.getTeacher().getId().equals(teacherId))
                .orElseThrow(() -> new TutoringException(TutoringErrorCode.TUTORING_NOT_FOUND));
        if (tutoring.getStatus() == TutoringStatus.ENDED) {
            throw new TutoringException(TutoringErrorCode.TUTORING_ENDED);
        }
        boolean custom = item.progressUnit() == ProgressUnit.CUSTOM;
        if (custom && (item.customUnitLabel() == null || item.customUnitLabel().isBlank())) {
            throw new TutoringException(TutoringErrorCode.INVALID_INPUT);
        }
        if (textbookRepository.countByTutoringId(tutoringId) >= MAX_TEXTBOOKS) {
            throw new TutoringException(TutoringErrorCode.TEXTBOOK_LIMIT);
        }

        Textbook saved = textbookRepository.save(Textbook.builder()
                .tutoring(tutoring)
                .name(item.name().strip())
                .progressUnit(item.progressUnit())
                .customUnitLabel(custom ? item.customUnitLabel().strip() : null)
                .startPosition(item.startPosition())
                .build());
        log.info("[교재 추가] tutoringId={}, textbookId={}", tutoringId, saved.getId());
        return new TextbookAddResponse(saved.getId());
    }
}
