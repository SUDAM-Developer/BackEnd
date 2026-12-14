package com.sudam.domain.payment;

import com.sudam.domain.payment.entity.CurriculumPass;
import com.sudam.domain.payment.entity.PaymentRequest;
import com.sudam.domain.payment.enums.PaymentProduct;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.entity.User;
import com.sudam.domain.user.enums.Provider;
import com.sudam.domain.user.enums.Subject;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 결제 테스트용 엔티티. 생성자가 막혀 있어 ID · is_admin은 리플렉션으로 넣는다.
 */
public final class PaymentFixtures {

    private PaymentFixtures() {
    }

    public static User user(long id, boolean admin) {
        User user = User.createTeacher(Provider.KAKAO, "kakao-" + id, "user" + id + "@sudam.app");
        ReflectionTestUtils.setField(user, "id", id);
        ReflectionTestUtils.setField(user, "isAdmin", admin);
        return user;
    }

    public static TeacherProfile teacher(long id, String name) {
        TeacherProfile profile = TeacherProfile.create(user(id, false), name, List.of(Subject.MATH), null);
        ReflectionTestUtils.setField(profile, "id", id);
        return profile;
    }

    public static PaymentRequest request(long id, TeacherProfile teacher, PaymentProduct product,
                                         LocalDateTime requestedAt) {
        PaymentRequest request = PaymentRequest.request(teacher, product, 12900, teacher.getName(), requestedAt);
        ReflectionTestUtils.setField(request, "id", id);
        return request;
    }

    public static CurriculumPass pass(long id, PaymentRequest request, LocalDateTime grantedAt) {
        CurriculumPass pass = CurriculumPass.grant(request, grantedAt);
        ReflectionTestUtils.setField(pass, "id", id);
        return pass;
    }
}
