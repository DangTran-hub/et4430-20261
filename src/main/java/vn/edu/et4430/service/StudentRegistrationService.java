package vn.edu.et4430.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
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

/**
 * Use case 2 – Sinh viên đăng ký học phần trực tuyến (giai đoạn 1: chỉ chọn học phần, chưa chọn lớp).
 *
 * Sinh viên chọn học phần vào <b>danh sách tạm</b>, sau đó bấm gửi. Chỉ kết quả <b>đã gửi</b> mới
 * được tính vào thống kê của Phòng Đào tạo. Mọi thao tác bị từ chối đều ném {@link BusinessException}
 * kèm lý do và không làm thay đổi dữ liệu.
 */
@Service
public class StudentRegistrationService {

    private final StudentProfileRepository studentRepo;
    private final RegistrationCampaignRepository campaignRepo;
    private final CampaignCourseRepository campaignCourseRepo;
    private final CourseRegistrationRepository registrationRepo;
    private final CoursePrerequisiteRepository prerequisiteRepo;
    private final CompletedCourseRepository completedRepo;
    private final CourseTermRuleRepository ruleRepo;

    public StudentRegistrationService(StudentProfileRepository studentRepo,
                                      RegistrationCampaignRepository campaignRepo,
                                      CampaignCourseRepository campaignCourseRepo,
                                      CourseRegistrationRepository registrationRepo,
                                      CoursePrerequisiteRepository prerequisiteRepo,
                                      CompletedCourseRepository completedRepo,
                                      CourseTermRuleRepository ruleRepo) {
        this.studentRepo = studentRepo;
        this.campaignRepo = campaignRepo;
        this.campaignCourseRepo = campaignCourseRepo;
        this.registrationRepo = registrationRepo;
        this.prerequisiteRepo = prerequisiteRepo;
        this.completedRepo = completedRepo;
        this.ruleRepo = ruleRepo;
    }

    /** Trạng thái của một học phần trong danh mục đối với một sinh viên. */
    public enum CourseState {
        /** Thêm được vào danh sách. */
        AVAILABLE,
        /** Đã có trong danh sách của sinh viên. */
        SELECTED,
        /** Sinh viên đã hoàn thành học phần này. */
        COMPLETED,
        /** Sinh viên chưa đạt học phần tiên quyết. */
        MISSING_PREREQUISITE
    }

    /** Một dòng trong danh mục học phần hiển thị cho sinh viên. */
    public record CatalogRow(CampaignCourse campaignCourse, CourseState state, String note) {
    }

    @Transactional(readOnly = true)
    public StudentProfile getStudent(String username) {
        return studentRepo.findByUser_Username(username)
                .orElseThrow(() -> new BusinessException("Tài khoản này không có hồ sơ sinh viên."));
    }

    // ------------------------------------------------------------------ danh mục (B3)

    /**
     * Danh mục học phần của đợt đối với một sinh viên: chỉ gồm học phần dự kiến mở (B3.01) dành cho
     * chương trình của sinh viên (B3.04), kèm đánh dấu đã hoàn thành (B3.02) / đã chọn (B3.03).
     */
    @Transactional(readOnly = true)
    public List<CatalogRow> catalog(StudentProfile student, RegistrationCampaign campaign) {
        List<CampaignCourse> open = campaignCourseRepo
                .findByCampaign_IdAndOfferingStatusOrderByCourse_CourseCodeAsc(campaign.getId(), CampaignService.OFFERING_OPEN);
        Set<Long> restricted = restrictedCourseIds(student, campaign);
        Map<Long, String> passed = passedGrades(student.getId());
        Set<Long> selected = new HashSet<>();
        for (CourseRegistration r : draft(student.getId(), campaign.getId())) {
            selected.add(r.getCampaignCourse().getId());
        }
        Map<Long, List<Course>> prerequisites = prerequisitesOf(open.stream().map(cc -> cc.getCourse().getId()).toList());

        List<CatalogRow> rows = new ArrayList<>();
        for (CampaignCourse cc : open) {
            Long courseId = cc.getCourse().getId();
            if (restricted.contains(courseId)) {
                continue;
            }
            if (passed.containsKey(courseId)) {
                rows.add(new CatalogRow(cc, CourseState.COMPLETED, "Đã hoàn thành (" + passed.get(courseId) + ")"));
            } else if (selected.contains(cc.getId())) {
                rows.add(new CatalogRow(cc, CourseState.SELECTED, "Đã chọn"));
            } else {
                List<Course> missing = missing(prerequisites.get(courseId), passed);
                if (missing.isEmpty()) {
                    rows.add(new CatalogRow(cc, CourseState.AVAILABLE, ""));
                } else {
                    rows.add(new CatalogRow(cc, CourseState.MISSING_PREREQUISITE, "Thiếu tiên quyết: " + codes(missing)));
                }
            }
        }
        return rows;
    }

    // ------------------------------------------------------------------ danh sách tạm (B4)

    /** Danh sách hiện tại của sinh viên trong đợt (cả học phần tạm lẫn đã gửi, trừ học phần vừa bỏ). */
    @Transactional(readOnly = true)
    public List<CourseRegistration> draft(Long studentId, Long campaignId) {
        return registrationRepo.findByStudent_IdAndCampaignCourse_Campaign_Id(studentId, campaignId).stream()
                .filter(r -> !r.isPendingRemoval())
                .toList();
    }

    /** Còn thay đổi chưa gửi: có học phần tạm hoặc học phần đã gửi vừa bị bỏ. */
    @Transactional(readOnly = true)
    public boolean hasUnsentChanges(Long studentId, Long campaignId) {
        return registrationRepo.findByStudent_IdAndCampaignCourse_Campaign_Id(studentId, campaignId).stream()
                .anyMatch(r -> r.isPendingRemoval() || !r.isSubmitted());
    }

    public static BigDecimal totalCredits(List<CourseRegistration> regs) {
        return regs.stream()
                .map(r -> r.getCampaignCourse().getCourse().getCredits())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * Thêm học phần vào danh sách tạm (B4.01–B4.06). Chưa ảnh hưởng tới thống kê (B4.11).
     * Thứ tự kiểm tra: thời gian → mức cảnh báo → danh mục/đối tượng → đã hoàn thành → trùng → tiên quyết → tín chỉ tối đa.
     * Không kiểm tra trùng lịch và sĩ số vì giai đoạn 1 chưa chọn lớp học phần.
     */
    @Transactional
    public void addToDraft(String username, Long campaignCourseId) {
        StudentProfile student = getStudent(username);
        CampaignCourse cc = campaignCourseRepo.findById(campaignCourseId)
                .orElseThrow(() -> new BusinessException("Không tìm thấy học phần."));
        RegistrationCampaign campaign = cc.getCampaign();
        Course course = cc.getCourse();

        checkWindow(campaign);
        int level = student.getAcademicWarningLevel();
        checkWarning(level);
        if (!CampaignService.OFFERING_OPEN.equals(cc.getOfferingStatus())
                || restrictedCourseIds(student, campaign).contains(course.getId())) {
            throw new BusinessException("Học phần " + course.getCourseCode()
                    + " không nằm trong danh sách dự kiến mở dành cho chương trình của bạn.");
        }
        Map<Long, String> passed = passedGrades(student.getId());
        if (passed.containsKey(course.getId())) {
            throw new BusinessException("Bạn đã hoàn thành học phần " + label(course)
                    + " (điểm " + passed.get(course.getId()) + ") nên không thể đăng ký lại.");
        }

        List<CourseRegistration> all = registrationRepo
                .findByStudent_IdAndCampaignCourse_Campaign_Id(student.getId(), campaign.getId());
        CourseRegistration existing = all.stream()
                .filter(r -> r.getCampaignCourse().getId().equals(cc.getId()))
                .findFirst().orElse(null);
        if (existing != null && !existing.isPendingRemoval()) {
            throw new BusinessException("Học phần " + label(course) + " đã có trong danh sách đăng ký.");
        }

        List<Course> missing = missing(prerequisitesOf(List.of(course.getId())).get(course.getId()), passed);
        if (!missing.isEmpty()) {
            throw new BusinessException("Chưa đạt điều kiện tiên quyết của học phần " + label(course)
                    + ". Học phần còn thiếu: " + labels(missing) + ".");
        }

        BigDecimal current = totalCredits(all.stream().filter(r -> !r.isPendingRemoval()).toList());
        int max = WarningPolicy.maxCredits(level);
        if (current.add(course.getCredits()).compareTo(BigDecimal.valueOf(max)) > 0) {
            throw new BusinessException("Vượt giới hạn tín chỉ: " + plain(current) + " + "
                    + plain(course.getCredits()) + " > " + max + " tín chỉ (" + WarningPolicy.label(level) + ").");
        }

        if (existing != null) {
            // Học phần đã gửi, vừa bỏ rồi chọn lại: quay về trạng thái đã gửi như cũ
            existing.setPendingRemoval(false);
            registrationRepo.save(existing);
            return;
        }
        CourseRegistration reg = new CourseRegistration();
        reg.setStudent(student);
        reg.setCampaignCourse(cc);
        reg.setStatus(CourseRegistration.DRAFT);
        registrationRepo.save(reg);
    }

    /**
     * Bỏ một học phần khỏi danh sách (B4.07). Học phần tạm bị xóa ngay; học phần đã gửi chỉ được đánh dấu,
     * thống kê giảm sau khi sinh viên gửi lại (B4.13).
     */
    @Transactional
    public void removeFromDraft(String username, Long campaignCourseId) {
        StudentProfile student = getStudent(username);
        CampaignCourse cc = campaignCourseRepo.findById(campaignCourseId)
                .orElseThrow(() -> new BusinessException("Không tìm thấy học phần."));
        checkWindow(cc.getCampaign());
        CourseRegistration reg = registrationRepo
                .findByStudent_IdAndCampaignCourse_Campaign_Id(student.getId(), cc.getCampaign().getId()).stream()
                .filter(r -> r.getCampaignCourse().getId().equals(cc.getId()) && !r.isPendingRemoval())
                .findFirst()
                .orElseThrow(() -> new BusinessException("Học phần này không có trong danh sách đăng ký của bạn."));
        if (reg.isSubmitted()) {
            reg.setPendingRemoval(true);
            registrationRepo.save(reg);
        } else {
            registrationRepo.delete(reg);
        }
    }

    /**
     * Gửi danh sách lên hệ thống (B4.08–B4.10, B4.12, B4.13). Kết quả đã gửi được đồng bộ đúng theo danh sách:
     * học phần tạm thành đã gửi, học phần đã bỏ bị gỡ. Gửi lại cùng danh sách không làm thay đổi gì.
     */
    @Transactional
    public void submit(String username, Long campaignId) {
        StudentProfile student = getStudent(username);
        RegistrationCampaign campaign = campaignRepo.findById(campaignId)
                .orElseThrow(() -> new BusinessException("Không tìm thấy đợt đăng ký."));
        checkWindow(campaign);
        int level = student.getAcademicWarningLevel();
        checkWarning(level);

        List<CourseRegistration> all = registrationRepo
                .findByStudent_IdAndCampaignCourse_Campaign_Id(student.getId(), campaignId);
        List<CourseRegistration> kept = all.stream().filter(r -> !r.isPendingRemoval()).toList();
        if (kept.isEmpty()) {
            throw new BusinessException("Danh sách đăng ký trống. Hãy chọn học phần trước khi gửi.");
        }
        BigDecimal credits = totalCredits(kept);
        int min = WarningPolicy.minCredits(level);
        int max = WarningPolicy.maxCredits(level);
        if (credits.compareTo(BigDecimal.valueOf(min)) < 0) {
            throw new BusinessException("Chưa đủ số tín chỉ tối thiểu: " + plain(credits) + " < " + min
                    + " tín chỉ (" + WarningPolicy.label(level) + ").");
        }
        if (credits.compareTo(BigDecimal.valueOf(max)) > 0) {
            throw new BusinessException("Vượt giới hạn tín chỉ: " + plain(credits) + " > " + max
                    + " tín chỉ (" + WarningPolicy.label(level) + ").");
        }

        for (CourseRegistration r : all) {
            if (r.isPendingRemoval()) {
                registrationRepo.delete(r);
            } else if (!r.isSubmitted()) {
                r.setStatus(CourseRegistration.SUBMITTED);
                r.setSubmittedAt(AppTime.now());
                registrationRepo.save(r);
            }
        }
    }

    /**
     * Chọn lớp học phần (B2.04). Giai đoạn 1 chỉ đăng ký học phần nên luôn bị từ chối;
     * việc chọn lớp thuộc giai đoạn 2 (use case đăng ký lớp).
     */
    public void chooseClassSection(String username, Long campaignCourseId, String classCode) {
        throw new BusinessException("Đang ở giai đoạn đăng ký học phần, chưa mở đăng ký lớp học phần nên không thể chọn lớp "
                + classCode + ".");
    }

    // ------------------------------------------------------------------ hỗ trợ

    /**
     * Thời gian đăng ký (B2.01–B2.03, B2.05): được thao tác khi giờ mở ≤ hiện tại ≤ giờ đóng,
     * tính cả đúng thời điểm mở và đúng thời điểm đóng.
     */
    private static void checkWindow(RegistrationCampaign campaign) {
        if (!CampaignService.isRegistrationOpen(campaign)) {
            throw new BusinessException("Ngoài thời gian đăng ký (" + AppTime.display(campaign.getRegistrationOpenAt())
                    + " – " + AppTime.display(campaign.getRegistrationCloseAt()) + ").");
        }
    }

    private static void checkWarning(int level) {
        if (!WarningPolicy.canRegister(level)) {
            throw new BusinessException("Bạn đang ở " + WarningPolicy.label(level)
                    + " nên không được đăng ký học phần.");
        }
    }

    /**
     * Các học phần sinh viên không thuộc đối tượng (B3.04): học phần có quy tắc mở cho loại học kỳ này
     * nhưng mọi quy tắc đều gắn với chương trình khác. Học phần không có quy tắc, hoặc có quy tắc
     * không ghi chương trình, là dành cho tất cả.
     */
    private Set<Long> restrictedCourseIds(StudentProfile student, RegistrationCampaign campaign) {
        Map<Long, Boolean> allowed = new HashMap<>();
        for (CourseTermRule rule : ruleRepo.findByTermCodeAndActiveTrue(campaign.getTerm().getTermCode())) {
            String program = rule.getProgramCode();
            boolean ok = program == null || program.isBlank() || Objects.equals(program, student.getProgramCode());
            allowed.merge(rule.getCourse().getId(), ok, Boolean::logicalOr);
        }
        Set<Long> restricted = new HashSet<>();
        allowed.forEach((courseId, ok) -> {
            if (!ok) {
                restricted.add(courseId);
            }
        });
        return restricted;
    }

    /** Học phần sinh viên đã đạt: id học phần → điểm chữ. */
    private Map<Long, String> passedGrades(Long studentId) {
        Map<Long, String> passed = new HashMap<>();
        for (CompletedCourse c : completedRepo.findByStudent_Id(studentId)) {
            if (c.isPassed()) {
                passed.put(c.getCourse().getId(), c.getGrade());
            }
        }
        return passed;
    }

    private Map<Long, List<Course>> prerequisitesOf(List<Long> courseIds) {
        Map<Long, List<Course>> result = new HashMap<>();
        if (courseIds.isEmpty()) {
            return result;
        }
        for (CoursePrerequisite p : prerequisiteRepo.findByCourse_IdIn(courseIds)) {
            result.computeIfAbsent(p.getCourse().getId(), k -> new ArrayList<>()).add(p.getPrerequisite());
        }
        return result;
    }

    private static List<Course> missing(List<Course> prerequisites, Map<Long, String> passed) {
        if (prerequisites == null) {
            return List.of();
        }
        return prerequisites.stream().filter(p -> !passed.containsKey(p.getId())).toList();
    }

    private static String codes(List<Course> courses) {
        return String.join(", ", courses.stream().map(Course::getCourseCode).toList());
    }

    private static String labels(List<Course> courses) {
        return String.join(", ", courses.stream().map(StudentRegistrationService::label).toList());
    }

    private static String label(Course course) {
        return course.getCourseCode() + " - " + course.getCourseName();
    }

    public static String plain(BigDecimal value) {
        return value == null ? "0" : value.stripTrailingZeros().toPlainString();
    }
}
