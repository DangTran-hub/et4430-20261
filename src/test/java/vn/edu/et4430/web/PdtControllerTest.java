package vn.edu.et4430.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import vn.edu.et4430.config.SecurityConfig;
import vn.edu.et4430.entity.AcademicTerm;
import vn.edu.et4430.entity.RegistrationCampaign;
import vn.edu.et4430.repository.AcademicTermRepository;
import vn.edu.et4430.repository.CampaignCourseRepository;
import vn.edu.et4430.repository.CourseRegistrationRepository;
import vn.edu.et4430.repository.CourseRepository;
import vn.edu.et4430.repository.RegistrationCampaignRepository;
import vn.edu.et4430.repository.UserAccountRepository;
import vn.edu.et4430.service.AppTime;
import vn.edu.et4430.service.CampaignService;
import vn.edu.et4430.service.TermService;
import vn.edu.et4430.service.TermTypes;

/** Trang chủ Phòng Đào tạo: dựng trang thật bằng Thymeleaf, service được giả lập. */
@WebMvcTest(PdtController.class)
@Import({SecurityConfig.class, ViewHelper.class})
class PdtControllerTest {

    @Autowired MockMvc mvc;
    @MockitoBean CampaignService campaignService;
    @MockitoBean TermService termService;
    @MockitoBean AcademicTermRepository termRepo;
    @MockitoBean RegistrationCampaignRepository campaignRepo;
    @MockitoBean CampaignCourseRepository campaignCourseRepo;
    @MockitoBean CourseRepository courseRepo;
    @MockitoBean CourseRegistrationRepository registrationRepo;
    @MockitoBean UserAccountRepository userRepo;

    private static AcademicTerm term(long id, String termCode) {
        AcademicTerm term = new AcademicTerm();
        ReflectionTestUtils.setField(term, "id", id);
        term.setAcademicYear("2026-2027");
        term.setTermCode(termCode);
        term.setTermStartDate(LocalDate.of(2026, 9, 7));
        term.setTermEndDate(LocalDate.of(2027, 1, 24));
        return term;
    }

    @Test
    void indexShowsDeleteButtonPerTermAndDisablesItWhenTermHasCampaign() throws Exception {
        AcademicTerm free = term(1L, TermTypes.SEMESTER_1);
        AcademicTerm busy = term(2L, TermTypes.SEMESTER_2);
        RegistrationCampaign campaign = new RegistrationCampaign();
        ReflectionTestUtils.setField(campaign, "id", 9L);
        campaign.setTerm(busy);
        campaign.setStatus(CampaignService.PUBLISHED);
        campaign.setRegistrationOpenAt(AppTime.now().minusDays(1));
        campaign.setRegistrationCloseAt(AppTime.now().plusDays(1));

        when(termRepo.findAllByOrderByAcademicYearDescTermCodeAsc()).thenReturn(List.of(free, busy));
        when(campaignRepo.findByStatusNotOrderByCreatedAtDesc(CampaignService.CANCELLED)).thenReturn(List.of(campaign));
        when(termService.currentTerm()).thenReturn(Optional.of(free));
        when(termService.suggestNext()).thenReturn(new TermService.NextTerm("20263", "2026-2027", TermTypes.SUMMER,
                LocalDate.of(2027, 6, 1), LocalDate.of(2027, 7, 15)));

        String html = mvc.perform(get("/pdt").with(user("pdt").roles("PDT")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("/pdt/terms/1/delete").contains("/pdt/terms/2/delete");
        assertThat(html).contains("data-term=\"20261\"");
        assertThat(html).containsOnlyOnce("disabled=\"disabled\"");
    }
}
