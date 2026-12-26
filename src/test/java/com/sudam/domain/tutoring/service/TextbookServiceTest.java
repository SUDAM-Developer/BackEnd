package com.sudam.domain.tutoring.service;

import com.sudam.domain.payment.PaymentFixtures;
import com.sudam.domain.tutoring.dto.request.TutoringCreateRequest;
import com.sudam.domain.tutoring.dto.response.TextbookAddResponse;
import com.sudam.domain.tutoring.entity.Textbook;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.enums.ProgressUnit;
import com.sudam.domain.tutoring.repository.TextbookRepository;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import com.sudam.domain.user.enums.Subject;
import com.sudam.global.exception.ProjectException;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
@DisplayName("TextbookService 교재 추가")
class TextbookServiceTest {

    private static final Long TEACHER_ID = 1L;
    private static final Long TUTORING_ID = 31L;
    private static final TutoringCreateRequest.TextbookItem ITEM =
            new TutoringCreateRequest.TextbookItem(" 리딩튜터 ", ProgressUnit.UNIT, null, null);

    @Mock private TutoringRepository tutoringRepository;
    @Mock private TextbookRepository textbookRepository;

    private TextbookService service;
    private Tutoring tutoring;

    @BeforeEach
    void setUp() {
        service = new TextbookService(tutoringRepository, textbookRepository);
        tutoring = Tutoring.builder().teacher(PaymentFixtures.teacher(TEACHER_ID, "한서윤"))
                .subjects(List.of(Subject.ENGLISH)).studentName("윤서아").gradeLevel(10).gradeSchoolYear(2026).build();
        ReflectionTestUtils.setField(tutoring, "id", TUTORING_ID);
        given(tutoringRepository.findByIdForUpdate(TUTORING_ID)).willReturn(Optional.of(tutoring));
    }

    @Test
    @DisplayName("교재가 5권 미만이면 이름 앞뒤 공백을 지워 추가하고 교재 ID를 돌려준다")
    void 추가() {
        // given
        given(textbookRepository.countByTutoringId(TUTORING_ID)).willReturn(4L);
        given(textbookRepository.save(any(Textbook.class))).willAnswer(invocation -> {
            Textbook textbook = invocation.getArgument(0);
            ReflectionTestUtils.setField(textbook, "id", 77L);
            return textbook;
        });

        // when
        TextbookAddResponse response = service.add(TEACHER_ID, TUTORING_ID, ITEM);

        // then
        ArgumentCaptor<Textbook> saved = ArgumentCaptor.forClass(Textbook.class);
        then(textbookRepository).should().save(saved.capture());
        assertThat(saved.getValue().getName()).isEqualTo("리딩튜터");
        assertThat(saved.getValue().getStartPosition()).isZero();
        assertThat(response.textbookId()).isEqualTo(77L);
    }

    @Test
    @DisplayName("이미 5권이면 TUTORING409_5이고 추가하지 않는다")
    void 다섯_권_초과() {
        // given
        given(textbookRepository.countByTutoringId(TUTORING_ID)).willReturn(5L);

        // when & then
        assertErrorCode(() -> service.add(TEACHER_ID, TUTORING_ID, ITEM), "TUTORING409_5");
        then(textbookRepository).should(never()).save(any());
    }

    @Test
    @DisplayName("CUSTOM인데 단위 이름이 없으면 TUTORING400_5, 종료 과외는 TUTORING409_2, 남의 과외는 TUTORING404_2")
    void 추가할_수_없음() {
        // when & then
        assertErrorCode(() -> service.add(TEACHER_ID, TUTORING_ID,
                new TutoringCreateRequest.TextbookItem("수능특강", ProgressUnit.CUSTOM, " ", null)), "TUTORING400_5");
        assertErrorCode(() -> service.add(2L, TUTORING_ID, ITEM), "TUTORING404_2");
        tutoring.end(LocalDateTime.of(2026, 12, 1, 10, 0));
        assertErrorCode(() -> service.add(TEACHER_ID, TUTORING_ID, ITEM), "TUTORING409_2");
        then(textbookRepository).should(never()).save(any());
    }

    private static void assertErrorCode(ThrowingCallable call, String code) {
        assertThatThrownBy(call).isInstanceOf(ProjectException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode()).isEqualTo(code);
    }
}
