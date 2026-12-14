package vn.edu.et4430.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import vn.edu.et4430.entity.AcademicTerm;
import vn.edu.et4430.entity.CampaignCourse;
import vn.edu.et4430.entity.CompletedCourse;
import vn.edu.et4430.entity.Course;
import vn.edu.et4430.entity.CoursePrerequisite;
import vn.edu.et4430.entity.CourseRegistration;
import vn.edu.et4430.entity.CourseTermRule;
import vn.edu.et4430.entity.RegistrationCampaign;
import vn.edu.et4430.entity.StudentProfile;
import vn.edu.et4430.repository.CampaignCourseRepository;
import vn.edu.et4430.repository.CompletedCourseRepository;
import vn.edu.et4430.repository.CoursePrerequisiteRepository;
import vn.edu.et4430.repository.CourseRegistrationRepository;
import vn.edu.et4430.repository.CourseTermRuleRepository;
import vn.edu.et4430.repository.RegistrationCampaignRepository;
import vn.edu.et4430.repository.StudentProfileRepository;
import vn.edu.et4430.service.StudentRegistrationService.CatalogRow;
import vn.edu.et4430.service.StudentRegistrationService.CourseState;

/**
 * Use case 2 – Đăng ký học phần trực tuyến (giai đoạn 1). Mỗi test ứng với một mã trong tài liệu
 * USECASE2, nhóm B2 (thời gian), B3 (danh mục), B4 (đăng ký). Nhóm B1 (phiên đăng nhập) và
 * B5 (PĐT chốt mở / hủy học phần) nằm ngoài phạm vi theo ghi chú của tài liệu.
 *
 * Các repository được giả lập bằng danh sách trong bộ nhớ nên test không cần database.
 */
@ExtendWith(MockitoExtension.class)
class StudentRegistrationServiceTest {

    static final long CAMPAIGN = 1L;
    static final OffsetDateTime OPEN = OffsetDateTime.parse("2026-12-01T08:00:00+07:00");
    static final OffsetDateTime CLOSE = OffsetDateTime.parse("2026-12-10T17:00:00+07:00");
    /** 7 học phần không có tiên quyết, tổng 22 TC. Thêm X2 (2 TC) là đúng 24 TC. */
    static final String[] TC22 = {"MA", "P1", "P2", "P3", "E1", "E2", "M2"};

    @Mock StudentProfileRepository studentRepo;
    @Mock RegistrationCampaignRepository campaignRepo;
    @Mock CampaignCourseRepository campaignCourseRepo;
    @Mock CourseRegistrationRepository registrationRepo;
    @Mock CoursePrerequisiteRepository prerequisiteRepo;
    @Mock CompletedCourseRepository completedRepo;
    @Mock CourseTermRuleRepository ruleRepo;
    @InjectMocks StudentRegistrationService service;

    RegistrationCampaign campaign;
    final Map<String, StudentProfile> students = new HashMap<>();
    final Map<String, CampaignCourse> offered = new HashMap<>();
    final Map<String, Course> courses = new HashMap<>();
    final List<CourseRegistration> registrations = new ArrayList<>();
    final List<CoursePrerequisite> prerequisites = new ArrayList<>();
    final List<CompletedCourse> completed = new ArrayList<>();
    final List<CourseTermRule> rules = new ArrayList<>();
    long nextId = 100;

    @BeforeEach
    void setup() {
        AcademicTerm term = new AcademicTerm();
        term.setAcademicYear("2026-2027");
        term.setTermCode(TermTypes.SEMESTER_2);
        campaign = new RegistrationCampaign();
        ReflectionTestUtils.setField(campaign, "id", CAMPAIGN);
        campaign.setTerm(term);
        campaign.setStatus(CampaignService.PUBLISHED);
        campaign.setRegistrationOpenAt(OPEN);
        campaign.setRegistrationCloseAt(CLOSE);
        at(OPEN.plusDays(3));

        offer("MA", 4, null);
        for (String code : new String[]{"P1", "P2", "P3", "E1", "E2", "M2", "C1"}) {
            offer(code, 3, null);
        }
        offer("X2", 2, null);
        offer("EE", 3, null);
        prerequisite("EE", "MA");
        offer("IT", 2, "IT-E6");                                           // chỉ dành cho chương trình IT-E6
        offer("OLD", 3, null).setOfferingStatus(CampaignService.OFFERING_REMOVED); // PĐT đã bỏ khỏi đợt
        student("sv", 0, "ET-E4");

        lenient().when(studentRepo.findByUser_Username(anyString()))
                .thenAnswer(i -> Optional.ofNullable(students.get(i.<String>getArgument(0))));
        lenient().when(campaignRepo.findById(CAMPAIGN)).thenReturn(Optional.of(campaign));
        lenient().when(campaignCourseRepo.findById(anyLong()))
                .thenAnswer(i -> offered.values().stream().filter(cc -> cc.getId().equals(i.getArgument(0))).findFirst());
        lenient().when(campaignCourseRepo.findByCampaign_IdAndOfferingStatusOrderByCourse_CourseCodeAsc(anyLong(), anyString()))
                .thenAnswer(i -> offered.values().stream()
                        .filter(cc -> cc.getOfferingStatus().equals(i.getArgument(1)))
                        .sorted((a, b) -> a.getCourse().getCourseCode().compareTo(b.getCourse().getCourseCode()))
                        .toList());
        lenient().when(registrationRepo.findByStudent_IdAndCampaignCourse_Campaign_Id(anyLong(), anyLong()))
                .thenAnswer(i -> registrations.stream()
                        .filter(r -> r.getStudent().getId().equals(i.getArgument(0)))
                        .toList());
        lenient().when(registrationRepo.save(any())).thenAnswer(i -> {
            CourseRegistration r = i.getArgument(0);
            if (!registrations.contains(r)) {
                registrations.add(r);
            }
            return r;
        });
        lenient().doAnswer(i -> registrations.remove(i.<CourseRegistration>getArgument(0)))
                .when(registrationRepo).delete(any());
        lenient().when(prerequisiteRepo.findByCourse_IdIn(any())).thenAnswer(i -> prerequisites.stream()
                .filter(p -> i.<Collection<Long>>getArgument(0).contains(p.getCourse().getId())).toList());
        lenient().when(completedRepo.findByStudent_Id(anyLong())).thenAnswer(i -> completed.stream()
                .filter(c -> c.getStudent().getId().equals(i.getArgument(0))).toList());
        lenient().when(ruleRepo.findByTermCodeAndActiveTrue(TermTypes.SEMESTER_2)).thenAnswer(i -> List.copyOf(rules));
    }

    @AfterEach
    void realClock() {
        AppTime.useClock(null);
    }

    // ------------------------------------------------------------------ B2. Thời gian đăng ký

    @Test
    @DisplayName("B2.01 Truy cập trước giờ mở giai đoạn 1 -> không đăng ký được, có thông báo")
    void b2_01() {
        at(OPEN.minusSeconds(1));
        assertThatThrownBy(() -> add("MA"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("Ngoài thời gian đăng ký");
        assertThat(draftCodes()).isEmpty();
    }

    @Test
    @DisplayName("B2.02 Truy cập trong giờ mở giai đoạn 1 -> đăng ký được")
    void b2_02() {
        add("MA");
        assertThat(draftCodes()).containsExactly("MA");
    }

    @Test
    @DisplayName("B2.03 Sau giờ đóng giai đoạn 1 -> không thêm, bỏ hay gửi được")
    void b2_03() {
        add("MA", "P1", "P2", "P3");
        at(CLOSE.plusSeconds(1));
        rejected(() -> add("E1"));
        rejected(() -> remove("MA"));
        rejected(this::submit);
        assertThat(draftCodes()).containsExactlyInAnyOrder("MA", "P1", "P2", "P3");
        assertThat(submittedCount("MA")).isZero();
    }

    @Test
    @DisplayName("B2.04 Đang ở giai đoạn 1 nhưng cố chọn lớp học phần -> bị từ chối")
    void b2_04() {
        add("MA");
        assertThatThrownBy(() -> service.chooseClassSection("sv", offered.get("MA").getId(), "MA-01"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("chưa mở đăng ký lớp");
    }

    @Test
    @DisplayName("B2.05 Đúng thời điểm mở / đóng -> cho phép; qua giờ đóng -> từ chối (nhất quán)")
    void b2_05() {
        at(OPEN);
        add("MA");
        at(CLOSE);
        add("P1");
        remove("P1");
        at(CLOSE.plusNanos(1_000_000));
        rejected(() -> add("P1"));
    }

    // ------------------------------------------------------------------ B3. Danh mục học phần

    @Test
    @DisplayName("B3.01 Mở danh mục -> chỉ hiển thị học phần trong danh sách dự kiến mở")
    void b3_01() {
        assertThat(catalogCodes()).contains("MA", "P1", "EE").doesNotContain("OLD");
        rejected(() -> add("OLD"));
    }

    @Test
    @DisplayName("B3.02 Học phần sinh viên đã hoàn thành -> được đánh dấu đúng")
    void b3_02() {
        completed("sv", "P1", "B");
        completed("sv", "P2", "F");
        assertThat(state("P1")).isEqualTo(CourseState.COMPLETED);
        assertThat(row("P1").note()).contains("B");
        assertThat(state("P2")).as("điểm F là chưa đạt, vẫn được đăng ký lại").isEqualTo(CourseState.AVAILABLE);
        assertThat(state("P3")).isEqualTo(CourseState.AVAILABLE);
    }

    @Test
    @DisplayName("B3.03 Học phần đã chọn -> được đánh dấu đúng")
    void b3_03() {
        add("MA");
        assertThat(state("MA")).isEqualTo(CourseState.SELECTED);
        assertThat(state("P1")).isEqualTo(CourseState.AVAILABLE);
        assertThat(state("EE")).as("thiếu tiên quyết MA").isEqualTo(CourseState.MISSING_PREREQUISITE);
    }

    @Test
    @DisplayName("B3.04 Học phần dự kiến mở nhưng sinh viên không thuộc đối tượng -> ẩn và từ chối")
    void b3_04() {
        student("it", 0, "IT-E6");
        assertThat(catalogCodes()).doesNotContain("IT");
        assertThat(catalogCodes("it")).contains("IT");
        rejected(() -> add("IT"));
        service.addToDraft("it", offered.get("IT").getId());
        assertThat(draftCodes("it")).containsExactly("IT");
    }

    // ------------------------------------------------------------------ B4. Đăng ký học phần (giai đoạn 1)

    @Test
    @DisplayName("B4.01 Chọn học phần hợp lệ -> vào danh sách tạm, tổng tín chỉ cập nhật")
    void b4_01() {
        add("MA");
        assertThat(credits()).isEqualTo(4);
        add("P1");
        assertThat(credits()).isEqualTo(7);
        assertThat(draft()).allMatch(r -> !r.isSubmitted());
    }

    @Test
    @DisplayName("B4.02 Chọn học phần chưa đạt tiên quyết -> bị từ chối, nêu rõ môn còn thiếu")
    void b4_02() {
        assertThatThrownBy(() -> add("EE"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("tiên quyết").hasMessageContaining("MA");
        assertThat(draftCodes()).isEmpty();
        completed("sv", "MA", "C");
        add("EE");
        assertThat(draftCodes()).containsExactly("EE");
    }

    @Test
    @DisplayName("B4.03 Chọn học phần đã hoàn thành -> bị từ chối")
    void b4_03() {
        completed("sv", "P1", "C+");
        assertThatThrownBy(() -> add("P1"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("đã hoàn thành");
        assertThat(draftCodes()).isEmpty();
    }

    @Test
    @DisplayName("B4.04 Chọn trùng học phần đã có trong danh sách -> bị từ chối")
    void b4_04() {
        add("MA");
        assertThatThrownBy(() -> add("MA"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("đã có trong danh sách");
        assertThat(draftCodes()).containsExactly("MA");
        assertThat(credits()).isEqualTo(4);
    }

    @Test
    @DisplayName("B4.05 Chọn vượt tín chỉ tối đa -> bị từ chối, danh sách không đổi")
    void b4_05() {
        add(TC22);
        assertThatThrownBy(() -> add("C1"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("Vượt giới hạn tín chỉ");
        assertThat(draftCodes()).containsExactlyInAnyOrder(TC22);
        assertThat(credits()).isEqualTo(22);
    }

    @Test
    @DisplayName("B4.06 Chọn đúng bằng tín chỉ tối đa -> cho phép")
    void b4_06() {
        add(TC22);
        add("X2");
        assertThat(credits()).isEqualTo(24);
        submit();
        assertThat(draft()).hasSize(8).allMatch(CourseRegistration::isSubmitted);
    }

    @Test
    @DisplayName("B4.07 Bỏ chọn một học phần -> biến mất khỏi danh sách, tín chỉ giảm đúng")
    void b4_07() {
        add("MA", "P1");
        remove("MA");
        assertThat(draftCodes()).containsExactly("P1");
        assertThat(credits()).isEqualTo(3);
    }

    @Test
    @DisplayName("B4.08 Gửi danh sách rỗng -> bị từ chối")
    void b4_08() {
        assertThatThrownBy(this::submit)
                .isInstanceOf(BusinessException.class).hasMessageContaining("Danh sách đăng ký trống");
        assertThat(registrations).isEmpty();
    }

    @Test
    @DisplayName("B4.09 Gửi khi chưa đủ tín chỉ tối thiểu -> bị từ chối")
    void b4_09() {
        add("MA", "P1", "P2"); // 10 TC
        assertThatThrownBy(this::submit)
                .isInstanceOf(BusinessException.class).hasMessageContaining("tối thiểu");
        assertThat(draft()).noneMatch(CourseRegistration::isSubmitted);
        add("X2"); // đúng 12 TC
        submit();
        assertThat(draft()).allMatch(CourseRegistration::isSubmitted);
    }

    @Test
    @DisplayName("B4.10 Gửi danh sách hợp lệ -> lưu thành công, tra cứu được kết quả")
    void b4_10() {
        add("MA", "P1", "P2", "P3");
        submit();
        assertThat(draftCodes()).containsExactlyInAnyOrder("MA", "P1", "P2", "P3");
        assertThat(draft()).allMatch(r -> r.isSubmitted() && r.getSubmittedAt() != null);
        assertThat(service.hasUnsentChanges(id("sv"), CAMPAIGN)).isFalse();
    }

    @Test
    @DisplayName("B4.11 Thêm vào danh sách tạm nhưng chưa gửi -> thống kê chưa tăng")
    void b4_11() {
        add("MA", "P1", "P2", "P3");
        assertThat(submittedCount("MA")).isZero();
        assertThat(service.hasUnsentChanges(id("sv"), CAMPAIGN)).isTrue();
        submit();
        assertThat(submittedCount("MA")).isEqualTo(1);
    }

    @Test
    @DisplayName("B4.12 Gửi lại nhiều lần giống nhau -> thống kê không tăng thêm")
    void b4_12() {
        add("MA", "P1", "P2", "P3");
        submit();
        submit();
        submit();
        assertThat(submittedCount("MA")).isEqualTo(1);
        assertThat(registrations).hasSize(4);
    }

    @Test
    @DisplayName("B4.13 Gửi lại sau khi bỏ một môn -> thống kê của môn đó giảm đúng")
    void b4_13() {
        add("MA", "P1", "P2", "P3", "E1"); // 16 TC
        submit();
        remove("MA");                      // còn 12 TC
        assertThat(draftCodes()).doesNotContain("MA");
        assertThat(submittedCount("MA")).as("chưa gửi lại thì thống kê chưa giảm").isEqualTo(1);
        assertThat(service.hasUnsentChanges(id("sv"), CAMPAIGN)).isTrue();
        submit();
        assertThat(submittedCount("MA")).isZero();
        assertThat(submittedCount("P1")).isEqualTo(1);
    }

    @Test
    @DisplayName("B4.13b Bỏ một môn đã gửi rồi chọn lại -> trở về đã gửi, không sinh bản ghi trùng")
    void b4_13b() {
        add("MA", "P1", "P2", "P3");
        submit();
        remove("MA");
        add("MA");
        assertThat(registrations).hasSize(4);
        assertThat(service.hasUnsentChanges(id("sv"), CAMPAIGN)).isFalse();
        assertThat(submittedCount("MA")).isEqualTo(1);
    }

    @Test
    @DisplayName("B4.14 Thoát giữa chừng rồi đăng nhập lại -> danh sách tạm còn nguyên")
    void b4_14() {
        add("MA", "P1");
        // Danh sách tạm nằm trong database (course_registration, status DRAFT), không nằm trong phiên đăng nhập:
        // một service mới (phiên mới) đọc lại vẫn thấy đủ.
        StudentRegistrationService afterRelogin = new StudentRegistrationService(studentRepo, campaignRepo,
                campaignCourseRepo, registrationRepo, prerequisiteRepo, completedRepo, ruleRepo);
        List<CourseRegistration> again = afterRelogin.draft(afterRelogin.getStudent("sv").getId(), CAMPAIGN);
        assertThat(again).extracting(r -> r.getCampaignCourse().getCourse().getCourseCode())
                .containsExactlyInAnyOrder("MA", "P1");
        assertThat(StudentRegistrationService.totalCredits(again)).isEqualByComparingTo("7");
    }

    @Test
    @DisplayName("Giới hạn theo mức cảnh báo học tập (UC1) vẫn áp dụng: mức 1 tối đa 14 TC, mức 3 không được đăng ký")
    void warningLevels() {
        student("w1", 1, "ET-E4");
        for (String code : new String[]{"MA", "P1", "P2", "P3"}) { // 13 TC
            service.addToDraft("w1", offered.get(code).getId());
        }
        assertThatThrownBy(() -> service.addToDraft("w1", offered.get("X2").getId()))
                .isInstanceOf(BusinessException.class).hasMessageContaining("14");
        service.submit("w1", CAMPAIGN); // mức 1 không có mức tối thiểu
        student("w3", 3, "ET-E4");
        assertThatThrownBy(() -> service.addToDraft("w3", offered.get("MA").getId()))
                .isInstanceOf(BusinessException.class).hasMessageContaining("không được đăng ký");
    }

    // ------------------------------------------------------------------ hỗ trợ

    void at(OffsetDateTime time) {
        AppTime.useClock(Clock.fixed(time.toInstant(), AppTime.ZONE));
    }

    void add(String... codes) {
        for (String code : codes) {
            service.addToDraft("sv", offered.get(code).getId());
        }
    }

    void remove(String code) {
        service.removeFromDraft("sv", offered.get(code).getId());
    }

    void submit() {
        service.submit("sv", CAMPAIGN);
    }

    void rejected(Runnable action) {
        assertThatThrownBy(action::run).isInstanceOf(BusinessException.class);
    }

    Long id(String username) {
        return students.get(username).getId();
    }

    List<CourseRegistration> draft() {
        return service.draft(id("sv"), CAMPAIGN);
    }

    List<String> draftCodes() {
        return draftCodes("sv");
    }

    List<String> draftCodes(String username) {
        return service.draft(id(username), CAMPAIGN).stream()
                .map(r -> r.getCampaignCourse().getCourse().getCourseCode()).toList();
    }

    int credits() {
        return StudentRegistrationService.totalCredits(draft()).intValueExact();
    }

    /** Số liệu thống kê PĐT nhìn thấy: số sinh viên đã GỬI đăng ký học phần. */
    long submittedCount(String code) {
        return registrations.stream()
                .filter(r -> r.getCampaignCourse() == offered.get(code) && r.isSubmitted())
                .count();
    }

    List<String> catalogCodes() {
        return catalogCodes("sv");
    }

    List<String> catalogCodes(String username) {
        return service.catalog(students.get(username), campaign).stream()
                .map(r -> r.campaignCourse().getCourse().getCourseCode()).toList();
    }

    CatalogRow row(String code) {
        return service.catalog(students.get("sv"), campaign).stream()
                .filter(r -> r.campaignCourse() == offered.get(code)).findFirst().orElseThrow();
    }

    CourseState state(String code) {
        return row(code).state();
    }

    StudentProfile student(String username, int warningLevel, String program) {
        StudentProfile s = new StudentProfile();
        ReflectionTestUtils.setField(s, "id", nextId++);
        s.setStudentCode(username);
        s.setProgramCode(program);
        s.setAcademicWarningLevel(warningLevel);
        students.put(username, s);
        return s;
    }

    /** Tạo học phần và đưa vào đợt; program != null thì chỉ mở cho chương trình đó. */
    CampaignCourse offer(String code, int credits, String program) {
        Course course = new Course();
        ReflectionTestUtils.setField(course, "id", nextId++);
        course.setCourseCode(code);
        course.setCourseName("Học phần " + code);
        course.setCredits(BigDecimal.valueOf(credits));
        courses.put(code, course);

        CourseTermRule rule = new CourseTermRule();
        rule.setCourse(course);
        rule.setTermCode(TermTypes.SEMESTER_2);
        rule.setProgramCode(program);
        rules.add(rule);

        CampaignCourse cc = new CampaignCourse();
        ReflectionTestUtils.setField(cc, "id", nextId++);
        cc.setCampaign(campaign);
        cc.setCourse(course);
        cc.setOfferingStatus(CampaignService.OFFERING_OPEN);
        offered.put(code, cc);
        return cc;
    }

    void prerequisite(String code, String prerequisiteCode) {
        CoursePrerequisite p = new CoursePrerequisite();
        p.setCourse(courses.get(code));
        p.setPrerequisite(courses.get(prerequisiteCode));
        prerequisites.add(p);
    }

    void completed(String username, String code, String grade) {
        CompletedCourse c = new CompletedCourse();
        c.setStudent(students.get(username));
        c.setCourse(courses.get(code));
        c.setGrade(grade);
        completed.add(c);
    }
}
