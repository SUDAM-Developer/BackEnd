package com.sudam.domain.schedule.service;

import com.sudam.domain.participant.service.LinkTokenGenerator;
import com.sudam.domain.schedule.dto.response.CalendarSubscriptionResponse;
import com.sudam.domain.schedule.entity.CalendarSubscription;
import com.sudam.domain.schedule.enums.CalendarOwnerType;
import com.sudam.domain.schedule.exception.ScheduleException;
import com.sudam.domain.schedule.exception.code.ScheduleErrorCode;
import com.sudam.domain.schedule.repository.CalendarSubscriptionRepository;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.repository.TeacherProfileRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;

/**
 * 선생님 캘린더 구독 주소 (5.1.2). 주소는 추측할 수 없는 토큰이고, 선생님마다 살아 있는 것은 1개다.
 * 피드 주소는 백엔드 주소(app.calendar.feed-base-url) + /cal/{token}.ics 다. 캘린더 앱이 직접 가져가기 때문이다.
 */
@Service
@Transactional
public class CalendarSubscriptionService {

    private static final String GOOGLE_ADD_BY_URL = "https://calendar.google.com/calendar/r?cid=";

    private final CalendarSubscriptionRepository subscriptionRepository;
    private final TeacherProfileRepository teacherProfileRepository;
    private final LinkTokenGenerator tokenGenerator;
    private final Clock clock;
    private final String feedBaseUrl;

    public CalendarSubscriptionService(CalendarSubscriptionRepository subscriptionRepository,
                                       TeacherProfileRepository teacherProfileRepository,
                                       LinkTokenGenerator tokenGenerator, Clock clock,
                                       @Value("${app.calendar.feed-base-url}") String feedBaseUrl) {
        this.subscriptionRepository = subscriptionRepository;
        this.teacherProfileRepository = teacherProfileRepository;
        this.tokenGenerator = tokenGenerator;
        this.clock = clock;
        this.feedBaseUrl = feedBaseUrl.endsWith("/") ? feedBaseUrl.substring(0, feedBaseUrl.length() - 1)
                : feedBaseUrl;
    }

    /***
     * 함수 기능: 살아 있는 구독 주소를 돌려주고, 없으면 새로 발급한다 ([＋ 내 캘린더에 추가]).
     * @throws ScheduleException 프로필 없음(404_3)
     */
    public CalendarSubscriptionResponse current(Long teacherId) {
        TeacherProfile teacher = lockTeacher(teacherId);
        CalendarSubscription subscription = subscriptionRepository
                .findByOwnerTypeAndTeacherIdAndRevokedAtIsNull(CalendarOwnerType.TEACHER, teacherId)
                .orElseGet(() -> issue(teacher));
        return toResponse(subscription);
    }

    /***
     * 함수 기능: 기존 주소를 폐기하고 새로 발급한다 (설정 '재발급', 주소 유출 의심 때). 이전 주소는 바로 404가 된다.
     * @throws ScheduleException 프로필 없음(404_3)
     */
    public CalendarSubscriptionResponse reissue(Long teacherId) {
        TeacherProfile teacher = lockTeacher(teacherId);
        subscriptionRepository.findByOwnerTypeAndTeacherIdAndRevokedAtIsNull(CalendarOwnerType.TEACHER, teacherId)
                .ifPresent(old -> {
                    old.revoke(LocalDateTime.now(clock));
                    // 폐기를 먼저 반영해야 새 행이 '살아 있는 주소 1개' 유일 제약(active_key)에 걸리지 않는다.
                    subscriptionRepository.flush();
                });
        return toResponse(issue(teacher));
    }

    // 같은 선생님이 동시에 눌러도 주소가 두 개 생기지 않게 프로필로 줄을 세운다.
    private TeacherProfile lockTeacher(Long teacherId) {
        return teacherProfileRepository.findByIdForUpdate(teacherId)
                .orElseThrow(() -> new ScheduleException(ScheduleErrorCode.TEACHER_PROFILE_NOT_FOUND));
    }

    private CalendarSubscription issue(TeacherProfile teacher) {
        return subscriptionRepository.save(
                CalendarSubscription.forTeacher(teacher, tokenGenerator.generate(), LocalDateTime.now(clock)));
    }

    private CalendarSubscriptionResponse toResponse(CalendarSubscription subscription) {
        String feedUrl = feedBaseUrl + "/cal/" + subscription.getToken() + ".ics";
        String webcalUrl = feedUrl.replaceFirst("^https?://", "webcal://");
        String googleUrl = GOOGLE_ADD_BY_URL + URLEncoder.encode(webcalUrl, StandardCharsets.UTF_8);
        return new CalendarSubscriptionResponse(feedUrl, webcalUrl, googleUrl, subscription.getIssuedAt());
    }
}
