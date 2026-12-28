package com.sudam.domain.curriculum.service;

import com.sudam.domain.user.enums.Subject;
import com.sudam.global.reference.GradeBand;
import com.sudam.global.reference.ReferenceCsv;
import com.sudam.global.reference.ReferenceSelector;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * 인기 선생님 커리큘럼 사례 DB (11.4.1). 기동 때 classpath CSV를 한 번 읽어 메모리에 둔다 (500건).
 * <ul>
 *   <li>생성할 때 과목 · 학년대가 같은 사례 3건을 '참고 사례'(목표 · 단계 · 교재 이름 · 1회 수업 구성)로 붙인다.
 *       3건 미만이면 붙이지 않는다.</li>
 *   <li>프로젝트에 교재 DB가 없어서, 사례 DB '사용 교재' 칸의 교재 이름을 과목별 허용 목록으로 쓴다 (많이 쓰인 순).
 *       '자체 교재' · '프린트'처럼 교재 이름이 아닌 말은 뺀다. 교재 내용 · 목차는 다루지 않는다 (저작권).</li>
 * </ul>
 */
@Slf4j
@Component
public class CurriculumReferenceCatalog {

    static final String PATH = "reference/curriculum-references.csv";
    static final int PROMPT_MIN = 3;
    static final int PROMPT_MAX = 3;
    static final int TEXTBOOK_PROMPT_LIMIT = 10;

    private static final Pattern TEXTBOOK_SPLIT = Pattern.compile("[/,+;·]");
    private static final Pattern PARENTHESES = Pattern.compile("\\([^)]*\\)");
    // 교재 이름이 아닌 말 (자체 제작물 · 정해지지 않음 · 자료 종류).
    private static final Pattern NOT_A_TEXTBOOK = Pattern.compile(
            "자체|자작|제작|프린트|결정|협의|선정|상담|조정|명시|없음|자료|학습지|시험지|과제|게임|그림|노래|영상|키트|재료|양식"
                    + "|퀴즈|원하는|맞춤|수준별|레벨별|학년별|학생|외부|변형|콘텐츠|PPT|강의|인강|필기|원고지|교구|정리|요약|사이트"
                    + "|팟캐스트|아티클|예문|카드|^—$|:");
    private static final int TEXTBOOK_NAME_MAX = 20;
    // 교재 이름 비교용: 공백 · 괄호 · 학년 표시('중2' · '고1' · '초3')를 뺀다.
    private static final Pattern GRADE_MARK = Pattern.compile("[초중고]\\d|\\s|\\([^)]*\\)");

    private final List<CurriculumReference> references;
    private final Map<Subject, List<String>> textbooksBySubject;

    public CurriculumReferenceCatalog() {
        this(ReferenceCsv.load(PATH, CurriculumReference.COLUMN_COUNT));
        log.info("[사례 DB] 커리큘럼 사례 {}건을 읽음", references.size());
    }

    CurriculumReferenceCatalog(List<List<String>> rows) {
        this.references = IntStream.range(0, rows.size())
                .mapToObj(i -> CurriculumReference.from(i, rows.get(i)))
                .toList();
        this.textbooksBySubject = rankTextbooks(references);
    }

    public int size() {
        return references.size();
    }

    /***
     * 함수 기능: 프롬프트에 붙일 사례를 과목 · 학년대('중2' → 중)가 같은 것으로 3건 고른다. 3건 미만이면 빈 목록이다.
     * @param input 상담 학생 값
     */
    public List<CurriculumReference> select(CurriculumInput input) {
        Set<GradeBand> bands = GradeBand.parse(input.gradeLabel()).stream().limit(1).collect(Collectors.toSet());
        Set<Subject> subjects = input.subject() == null ? Set.of() : Set.of(input.subject());
        return ReferenceSelector.select(references, subjects, bands, PROMPT_MIN, PROMPT_MAX);
    }

    /***
     * 함수 기능: 과목의 교재 후보를 사례 DB에서 많이 쓰인 순으로 최대 10개 준다 (프롬프트 '교재 후보').
     * @return 후보 (사례가 없는 과목이면 빈 목록 → 서버 기본표 'OO 기본서 / 문제집 / 실전서'만 씀)
     */
    public List<String> textbookCandidates(Subject subject) {
        List<String> ranked = textbooksBySubject.getOrDefault(subject, List.of());
        return ranked.subList(0, Math.min(TEXTBOOK_PROMPT_LIMIT, ranked.size()));
    }

    /***
     * 함수 기능: AI가 고른 교재가 허용 목록(사례 DB 과목 교재 + 서버 기본표) 안인지 본다.
     *          학년 표시 · 공백 · 괄호를 빼고 비교하고, 한쪽이 다른 쪽으로 시작하면 같은 교재로 본다
     *          ('쎈 중2' = '쎈', '수능특강 영어' = '수능특강').
     * @param defaults 서버 교재 기본표 (주교재 후보 · 부교재)
     */
    public boolean isAllowedTextbook(Subject subject, String name, CurriculumPlan.Textbooks defaults) {
        String target = normalize(name);
        if (target.isEmpty()) {
            return false;
        }
        List<String> allowed = new ArrayList<>(textbooksBySubject.getOrDefault(subject, List.of()));
        allowed.addAll(defaults.mainCandidates());
        allowed.add(defaults.sub());
        return allowed.stream().map(CurriculumReferenceCatalog::normalize)
                .anyMatch(known -> !known.isEmpty() && (target.startsWith(known) || known.startsWith(target)));
    }

    private static Map<Subject, List<String>> rankTextbooks(List<CurriculumReference> references) {
        Map<Subject, Map<String, Integer>> counts = new EnumMap<>(Subject.class);
        for (CurriculumReference ref : references) {
            if (ref.subject() == Subject.OTHER || ReferenceCsv.isEmptyValue(ref.textbooks())) {
                continue;
            }
            Map<String, Integer> subjectCounts = counts.computeIfAbsent(ref.subject(), key -> new LinkedHashMap<>());
            for (String item : TEXTBOOK_SPLIT.split(PARENTHESES.matcher(ref.textbooks()).replaceAll(""))) {
                String name = item.strip();
                if (name.isEmpty() || name.length() > TEXTBOOK_NAME_MAX || NOT_A_TEXTBOOK.matcher(name).find()) {
                    continue;
                }
                subjectCounts.merge(name, 1, Integer::sum);
            }
        }
        Map<Subject, List<String>> ranked = new EnumMap<>(Subject.class);
        // 많이 쓰인 순, 같으면 처음 나온 순 (LinkedHashMap 순서 + 안정 정렬).
        counts.forEach((subject, subjectCounts) -> ranked.put(subject, subjectCounts.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue(Comparator.reverseOrder()))
                .map(Map.Entry::getKey)
                .toList()));
        return ranked;
    }

    static String normalize(String name) {
        return name == null ? "" : GRADE_MARK.matcher(name).replaceAll("");
    }
}
