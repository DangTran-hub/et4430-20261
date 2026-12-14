package vn.edu.et4430.config;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.et4430.entity.AcademicTerm;
import vn.edu.et4430.entity.CampaignCourse;
import vn.edu.et4430.entity.CompletedCourse;
import vn.edu.et4430.entity.Course;
import vn.edu.et4430.entity.CoursePrerequisite;
import vn.edu.et4430.entity.CourseTermRule;
import vn.edu.et4430.entity.Notification;
import vn.edu.et4430.entity.RegistrationCampaign;
import vn.edu.et4430.entity.StudentProfile;
import vn.edu.et4430.entity.UserAccount;
import vn.edu.et4430.repository.AcademicTermRepository;
import vn.edu.et4430.repository.CampaignCourseRepository;
import vn.edu.et4430.repository.CompletedCourseRepository;
import vn.edu.et4430.repository.CoursePrerequisiteRepository;
import vn.edu.et4430.repository.CourseRepository;
import vn.edu.et4430.repository.CourseTermRuleRepository;
import vn.edu.et4430.repository.NotificationRepository;
import vn.edu.et4430.repository.RegistrationCampaignRepository;
import vn.edu.et4430.repository.StudentProfileRepository;
import vn.edu.et4430.repository.UserAccountRepository;
import vn.edu.et4430.service.AppTime;
import vn.edu.et4430.service.CampaignService;
import vn.edu.et4430.service.TermTypes;

/**
 * Dữ liệu demo, chỉ tạo khi DB chưa có tài khoản "pdt".
 * Tắt bằng app.demo-data=false.
 *
 * Kịch bản demo UC1 (kỳ hiện tại 20261):
 *  - Tạo học kỳ mới 20262 -> Mở đợt: kế thừa từ đợt 20252 (đã công bố)
 *  - Tạo tiếp 20263 (hè)  -> Mở đợt: 3b, không có học phần mở kỳ hè
 *  - Tạo tiếp 20271       -> Mở đợt: 3a, chưa có đợt kỳ lẻ nào trước đó
 *  - Bấm "Mở lại" ở kỳ đã có đợt -> 4a
 */
@Component
@ConditionalOnProperty(name = "app.demo-data", havingValue = "true")
public class DemoDataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataInitializer.class);

    private final UserAccountRepository userRepo;
    private final StudentProfileRepository studentRepo;
    private final AcademicTermRepository termRepo;
    private final CourseRepository courseRepo;
    private final CourseTermRuleRepository ruleRepo;
    private final RegistrationCampaignRepository campaignRepo;
    private final CampaignCourseRepository campaignCourseRepo;
    private final NotificationRepository notificationRepo;
    private final CoursePrerequisiteRepository prerequisiteRepo;
    private final CompletedCourseRepository completedRepo;
    private final PasswordEncoder passwordEncoder;

    public DemoDataInitializer(UserAccountRepository userRepo,
                               StudentProfileRepository studentRepo,
                               AcademicTermRepository termRepo,
                               CourseRepository courseRepo,
                               CourseTermRuleRepository ruleRepo,
                               RegistrationCampaignRepository campaignRepo,
                               CampaignCourseRepository campaignCourseRepo,
                               NotificationRepository notificationRepo,
                               CoursePrerequisiteRepository prerequisiteRepo,
                               CompletedCourseRepository completedRepo,
                               PasswordEncoder passwordEncoder) {
        this.userRepo = userRepo;
        this.studentRepo = studentRepo;
        this.termRepo = termRepo;
        this.courseRepo = courseRepo;
        this.ruleRepo = ruleRepo;
        this.campaignRepo = campaignRepo;
        this.campaignCourseRepo = campaignCourseRepo;
        this.notificationRepo = notificationRepo;
        this.prerequisiteRepo = prerequisiteRepo;
        this.completedRepo = completedRepo;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (userRepo.findByUsername("pdt").isEmpty()) {
            seedBase();
        }
        // Dữ liệu cho UC2 được bổ sung riêng để database đã có dữ liệu UC1 cũng nhận được.
        if (prerequisiteRepo.count() == 0) {
            seedUc2();
        }
    }

    private void seedBase() {
        log.info("Tạo dữ liệu demo (tắt bằng app.demo-data=false)");

        // ---- Tài khoản ----
        UserAccount pdt = user("pdt", "pdt123", "Phòng Đào tạo", "pdt@example.edu.vn", "PDT");
        student("sv01", "20230001", "Nguyễn Văn An", 0);
        student("sv02", "20230002", "Trần Thị Bình", 1);
        student("sv03", "20230003", "Lê Văn Cường", 2);
        student("sv04", "20230004", "Phạm Thị Dung", 3);

        // ---- Học kỳ ----
        AcademicTerm past = term("2025-2026", TermTypes.SEMESTER_2, "2026-02-16", "2026-06-30", "FINISHED");
        term("2026-2027", TermTypes.SEMESTER_1, "2026-09-07", "2027-01-17", "ACTIVE");
        // Các kỳ sau (20262, 20263, 20271...) do PĐT tạo bằng nút "Tạo học kỳ mới"

        // ---- Học phần + quy tắc mở theo loại học kỳ ----
        String s1 = TermTypes.SEMESTER_1;
        String s2 = TermTypes.SEMESTER_2;
        Map<String, Course> c = new HashMap<>();
        c.put("ET4430", course("ET4430", "Lập trình nâng cao", 3, s1, s2));
        c.put("ET3260", course("ET3260", "Cơ sở dữ liệu", 3, s2));
        c.put("ET3230", course("ET3230", "Mạng máy tính", 3, s2));
        c.put("ET4250", course("ET4250", "Hệ thống nhúng", 3, s2));
        c.put("MI1121", course("MI1121", "Giải tích II", 3, s2));
        c.put("SSH1111", course("SSH1111", "Triết học Mác-Lênin", 3, s1, s2));
        c.put("PE1014", course("PE1014", "Giáo dục thể chất", 1, s1, s2));
        c.put("ET2031", course("ET2031", "Kỹ thuật lập trình C/C++", 3, s1));
        c.put("ET3210", course("ET3210", "Trường điện từ", 3, s1));
        c.put("ET4020", course("ET4020", "Xử lý tín hiệu số", 3, s1));
        c.put("MI1111", course("MI1111", "Giải tích I", 4, s1));

        // ---- Đợt đăng ký đã công bố của năm trước (nguồn kế thừa) ----
        RegistrationCampaign old = new RegistrationCampaign();
        old.setTerm(past);
        old.setStatus(CampaignService.PUBLISHED);
        old.setCreatedBy(pdt);
        old.setRegistrationOpenAt(vn("2026-01-05T07:00"));
        old.setRegistrationCloseAt(vn("2026-01-12T17:00"));
        old.setPublishedAt(vn("2025-12-20T09:00"));
        campaignRepo.save(old);
        for (String code : new String[]{"ET4430", "ET3260", "ET3230", "MI1121", "SSH1111"}) {
            CampaignCourse cc = new CampaignCourse();
            cc.setCampaign(old);
            cc.setCourse(c.get(code));
            cc.setOfferingStatus(CampaignService.OFFERING_OPEN);
            campaignCourseRepo.save(cc);
        }
        Notification n = new Notification();
        n.setCampaign(old);
        n.setTitle("Thông báo đăng ký học phần " + TermTypes.fullName(past));
        n.setBody("Thời gian đăng ký: từ " + AppTime.display(old.getRegistrationOpenAt())
                + " đến " + AppTime.display(old.getRegistrationCloseAt()) + ".");
        n.setPublishedAt(old.getPublishedAt());
        n.setCreatedBy(pdt);
        notificationRepo.save(n);
    }

    /**
     * Dữ liệu demo cho UC2 (đăng ký học phần giai đoạn 1):
     *  - thêm học phần kỳ 2 để tổng tín chỉ vượt được 24 TC (B4.05, B4.06)
     *  - IT3100 chỉ mở cho chương trình IT-E6, sinh viên ET-E4 không thấy (B3.04)
     *  - học phần tiên quyết (B4.02) và kết quả học tập của sv01, sv02 (B3.02, B4.03)
     * Học phần mới chỉ xuất hiện trong các đợt được mở sau khi có dữ liệu này.
     */
    private void seedUc2() {
        log.info("Tạo dữ liệu demo UC2: học phần tiên quyết, kết quả học tập");
        String s1 = TermTypes.SEMESTER_1;
        String s2 = TermTypes.SEMESTER_2;
        ensureCourse("ET2100", "Cấu trúc dữ liệu và giải thuật", 2, null, s1, s2);
        ensureCourse("ET3220", "Điện tử số", 3, null, s2);
        ensureCourse("ET2060", "Tín hiệu và hệ thống", 3, null, s2);
        ensureCourse("ET3300", "Kỹ thuật vi xử lý", 3, null, s2);
        ensureCourse("MI2020", "Xác suất thống kê", 3, null, s1, s2);
        ensureCourse("IT3100", "Lập trình hướng đối tượng", 2, "IT-E6", s1, s2);

        prerequisite("MI1121", "MI1111"); // Giải tích II <- Giải tích I
        prerequisite("ET4430", "ET2031"); // Lập trình nâng cao <- Kỹ thuật lập trình C/C++
        prerequisite("ET4250", "ET3220"); // Hệ thống nhúng <- Điện tử số
        prerequisite("ET3300", "ET3220"); // Kỹ thuật vi xử lý <- Điện tử số

        completed("sv01", "MI1111", "B");
        completed("sv01", "ET2031", "C+");
        completed("sv01", "SSH1111", "B");
        completed("sv02", "MI1111", "D");
        completed("sv02", "ET2031", "F"); // điểm F: chưa đạt, chưa đủ tiên quyết cho ET4430
    }

    private void ensureCourse(String code, String name, int credits, String programCode, String... termCodes) {
        if (courseRepo.findByCourseCode(code).isPresent()) {
            return;
        }
        Course course = new Course();
        course.setCourseCode(code);
        course.setCourseName(name);
        course.setCredits(BigDecimal.valueOf(credits));
        course.setActive(true);
        courseRepo.save(course);
        for (String termCode : termCodes) {
            CourseTermRule rule = new CourseTermRule();
            rule.setCourse(course);
            rule.setTermCode(termCode);
            rule.setProgramCode(programCode);
            rule.setActive(true);
            ruleRepo.save(rule);
        }
    }

    private void prerequisite(String courseCode, String prerequisiteCode) {
        Course course = courseRepo.findByCourseCode(courseCode).orElse(null);
        Course pre = courseRepo.findByCourseCode(prerequisiteCode).orElse(null);
        if (course == null || pre == null) {
            return;
        }
        CoursePrerequisite p = new CoursePrerequisite();
        p.setCourse(course);
        p.setPrerequisite(pre);
        prerequisiteRepo.save(p);
    }

    private void completed(String username, String courseCode, String grade) {
        StudentProfile student = studentRepo.findByUser_Username(username).orElse(null);
        Course course = courseRepo.findByCourseCode(courseCode).orElse(null);
        if (student == null || course == null) {
            return;
        }
        CompletedCourse c = new CompletedCourse();
        c.setStudent(student);
        c.setCourse(course);
        c.setGrade(grade);
        completedRepo.save(c);
    }

    private UserAccount user(String username, String password, String fullName, String email, String role) {
        UserAccount u = new UserAccount();
        u.setUsername(username);
        u.setPasswordHash(passwordEncoder.encode(password));
        u.setFullName(fullName);
        u.setEmail(email);
        u.setRole(role);
        u.setActive(true);
        return userRepo.save(u);
    }

    private void student(String username, String code, String fullName, int warningLevel) {
        UserAccount u = user(username, "sv123", fullName, username + "@example.edu.vn", "STUDENT");
        StudentProfile p = new StudentProfile();
        p.setUser(u);
        p.setStudentCode(code);
        p.setProgramCode("ET-E4");
        p.setCohortYear(2023);
        p.setClassCode("ET-E4 01");
        p.setAcademicWarningLevel(warningLevel);
        studentRepo.save(p);
    }

    private AcademicTerm term(String year, String code, String start, String end, String status) {
        AcademicTerm t = new AcademicTerm();
        t.setAcademicYear(year);
        t.setTermCode(code);
        t.setTermStartDate(LocalDate.parse(start));
        t.setTermEndDate(LocalDate.parse(end));
        t.setStatus(status);
        return termRepo.save(t);
    }

    private Course course(String code, String name, int credits, String... termCodes) {
        Course course = new Course();
        course.setCourseCode(code);
        course.setCourseName(name);
        course.setCredits(BigDecimal.valueOf(credits));
        course.setActive(true);
        courseRepo.save(course);
        for (String termCode : termCodes) {
            CourseTermRule rule = new CourseTermRule();
            rule.setCourse(course);
            rule.setTermCode(termCode);
            rule.setActive(true);
            ruleRepo.save(rule);
        }
        return course;
    }

    private static OffsetDateTime vn(String localDateTime) {
        return LocalDateTime.parse(localDateTime).atZone(AppTime.ZONE).toOffsetDateTime();
    }
}
