package vn.edu.et4430.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import vn.edu.et4430.config.SecurityConfig;
import vn.edu.et4430.entity.AcademicTerm;
import vn.edu.et4430.entity.CampaignCourse;
import vn.edu.et4430.entity.Course;
import vn.edu.et4430.entity.CourseRegistration;
import vn.edu.et4430.entity.RegistrationCampaign;
import vn.edu.et4430.entity.StudentProfile;
import vn.edu.et4430.repository.NotificationRepository;
import vn.edu.et4430.repository.RegistrationCampaignRepository;
import vn.edu.et4430.repository.UserAccountRepository;
import vn.edu.et4430.service.AppTime;
import vn.edu.et4430.service.BusinessException;
import vn.edu.et4430.service.CampaignService;
import vn.edu.et4430.service.StudentRegistrationService;
import vn.edu.et4430.service.StudentRegistrationService.CatalogRow;
import vn.edu.et4430.service.StudentRegistrationService.CourseState;
import vn.edu.et4430.service.TermTypes;

/** Trang đăng ký học phần của sinh viên (UC2): dựng trang thật bằng Thymeleaf, service được giả lập. */
@WebMvcTest(StudentController.class)
@Import({SecurityConfig.class, ViewHelper.class})
class StudentControllerTest {

    @Autowired MockMvc mvc;
    @MockitoBean StudentRegistrationService registrationService;
    @MockitoBean NotificationRepository notificationRepo;
    @MockitoBean RegistrationCampaignRepository campaignRepo;
    @MockitoBean UserAccountRepository userRepo;

    RegistrationCampaign campaign;
    StudentProfile student;
    long nextId = 10;

    @BeforeEach
    void setup() {
        AcademicTerm term = new AcademicTerm();
        term.setAcademicYear("2026-2027");
        term.setTermCode(TermTypes.SEMESTER_2);
        campaign = new RegistrationCampaign();
        ReflectionTestUtils.setField(campaign, "id", 1L);
        campaign.setTerm(term);
        campaign.setStatus(CampaignService.PUBLISHED);
        campaign.setRegistrationOpenAt(AppTime.now().minusDays(1));
        campaign.setRegistrationCloseAt(AppTime.now().plusDays(1));

        student = new StudentProfile();
        ReflectionTestUtils.setField(student, "id", 5L);
        student.setStudentCode("20230001");
        student.setProgramCode("ET-E4");

        when(campaignRepo.findById(1L)).thenReturn(Optional.of(campaign));
        when(registrationService.getStudent("sv01")).thenReturn(student);
    }

    @Test
    @DisplayName("Trang đăng ký hiển thị đủ đánh dấu: đã hoàn thành, thiếu tiên quyết, đã chọn, tạm / đã gửi, nút gửi")
    void rendersRegistrationPage() throws Exception {
        CampaignCourse available = offer("ET3260", "Cơ sở dữ liệu", 3);
        CampaignCourse done = offer("SSH1111", "Triết học Mác-Lênin", 3);
        CampaignCourse blocked = offer("ET4250", "Hệ thống nhúng", 3);
        CampaignCourse temp = offer("MI1121", "Giải tích II", 3);
        CampaignCourse sent = offer("ET4430", "Lập trình nâng cao", 3);
        when(registrationService.catalog(student, campaign)).thenReturn(List.of(
                new CatalogRow(available, CourseState.AVAILABLE, ""),
                new CatalogRow(done, CourseState.COMPLETED, "Đã hoàn thành (B)"),
                new CatalogRow(blocked, CourseState.MISSING_PREREQUISITE, "Thiếu tiên quyết: ET3220"),
                new CatalogRow(temp, CourseState.SELECTED, "Đã chọn"),
                new CatalogRow(sent, CourseState.SELECTED, "Đã chọn")));
        when(registrationService.draft(5L, 1L)).thenReturn(List.of(
                registration(temp, CourseRegistration.DRAFT, null),
                registration(sent, CourseRegistration.SUBMITTED, OffsetDateTime.parse("2026-12-05T09:30:00+07:00"))));
        when(registrationService.hasUnsentChanges(5L, 1L)).thenReturn(true);

        String html = mvc.perform(get("/sv/campaigns/1").with(sv01()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html)
                .contains("ET3260", "Đã hoàn thành (B)", "Thiếu tiên quyết: ET3220")
                .contains("Tạm – chưa gửi", "Đã gửi", "Gửi lúc 09:30 05/12/2026")
                .contains("6/24 TC", "Cần đăng ký tối thiểu 12 tín chỉ")
                .contains("Có thay đổi chưa gửi", "/sv/campaigns/1/submit", "/sv/campaigns/1/courses/remove");
        // Chỉ học phần thêm được mới có nút "Thêm"
        assertThat(count(html, "/sv/campaigns/1/courses/add")).isEqualTo(1);
    }

    @Test
    @DisplayName("Ngoài thời gian đăng ký: chỉ xem, không có nút thêm / bỏ / gửi (B2.01, B2.03)")
    void readOnlyOutsideWindow() throws Exception {
        campaign.setRegistrationOpenAt(AppTime.now().minusDays(9));
        campaign.setRegistrationCloseAt(AppTime.now().minusDays(2));
        CampaignCourse available = offer("ET3260", "Cơ sở dữ liệu", 3);
        when(registrationService.catalog(student, campaign))
                .thenReturn(List.of(new CatalogRow(available, CourseState.AVAILABLE, "")));
        when(registrationService.draft(5L, 1L))
                .thenReturn(List.of(registration(available, CourseRegistration.SUBMITTED, AppTime.now().minusDays(3))));

        String html = mvc.perform(get("/sv/campaigns/1").with(sv01()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("Hiện không trong thời gian đăng ký", "ET3260")
                .doesNotContain("/courses/add", "/courses/remove", "/sv/campaigns/1/submit");
    }

    @Test
    @DisplayName("Thêm học phần: gọi service; bị từ chối thì hiện đúng lý do")
    void addCourse() throws Exception {
        mvc.perform(post("/sv/campaigns/1/courses/add").param("campaignCourseId", "7").with(sv01()).with(csrf()))
                .andExpect(redirectedUrl("/sv/campaigns/1"))
                .andExpect(flash().attributeExists("info"));
        verify(registrationService).addToDraft("sv01", 7L);

        doThrow(new BusinessException("Chưa đạt điều kiện tiên quyết của học phần ET4250."))
                .when(registrationService).addToDraft(eq("sv01"), anyLong());
        mvc.perform(post("/sv/campaigns/1/courses/add").param("campaignCourseId", "8").with(sv01()).with(csrf()))
                .andExpect(redirectedUrl("/sv/campaigns/1"))
                .andExpect(flash().attribute("error", "Chưa đạt điều kiện tiên quyết của học phần ET4250."));
    }

    @Test
    @DisplayName("Bỏ học phần và gửi đăng ký gọi đúng service")
    void removeAndSubmit() throws Exception {
        mvc.perform(post("/sv/campaigns/1/courses/remove").param("campaignCourseId", "7").with(sv01()).with(csrf()))
                .andExpect(redirectedUrl("/sv/campaigns/1"));
        verify(registrationService).removeFromDraft("sv01", 7L);

        mvc.perform(post("/sv/campaigns/1/submit").with(sv01()).with(csrf()))
                .andExpect(redirectedUrl("/sv/campaigns/1"))
                .andExpect(flash().attributeExists("info"));
        verify(registrationService).submit("sv01", 1L);

        doThrow(new BusinessException("Danh sách đăng ký trống.")).when(registrationService).submit(any(), anyLong());
        mvc.perform(post("/sv/campaigns/1/submit").with(sv01()).with(csrf()))
                .andExpect(flash().attribute("error", "Danh sách đăng ký trống."));
    }

    @Test
    @DisplayName("Chưa đăng nhập mà mở trang đăng ký -> chuyển về trang đăng nhập (B1.03)")
    void anonymousIsRedirectedToLogin() throws Exception {
        mvc.perform(get("/sv/campaigns/1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    @DisplayName("Tài khoản không phải sinh viên không vào được trang đăng ký")
    void pdtCannotOpenStudentPage() throws Exception {
        mvc.perform(get("/sv/campaigns/1").with(user("pdt").roles("PDT")))
                .andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------------ hỗ trợ

    static RequestPostProcessor sv01() {
        return user("sv01").roles("STUDENT");
    }

    CampaignCourse offer(String code, String name, int credits) {
        Course course = new Course();
        ReflectionTestUtils.setField(course, "id", nextId++);
        course.setCourseCode(code);
        course.setCourseName(name);
        course.setCredits(BigDecimal.valueOf(credits));
        CampaignCourse cc = new CampaignCourse();
        ReflectionTestUtils.setField(cc, "id", nextId++);
        cc.setCampaign(campaign);
        cc.setCourse(course);
        cc.setOfferingStatus(CampaignService.OFFERING_OPEN);
        return cc;
    }

    CourseRegistration registration(CampaignCourse cc, String status, OffsetDateTime submittedAt) {
        CourseRegistration r = new CourseRegistration();
        r.setStudent(student);
        r.setCampaignCourse(cc);
        r.setStatus(status);
        r.setSubmittedAt(submittedAt);
        return r;
    }

    static int count(String text, String part) {
        return text.split(java.util.regex.Pattern.quote(part), -1).length - 1;
    }
}
