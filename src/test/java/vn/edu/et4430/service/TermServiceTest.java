package vn.edu.et4430.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import vn.edu.et4430.entity.AcademicTerm;
import vn.edu.et4430.entity.RegistrationCampaign;
import vn.edu.et4430.repository.AcademicTermRepository;
import vn.edu.et4430.repository.CampaignCourseRepository;
import vn.edu.et4430.repository.RegistrationCampaignRepository;

class TermServiceTest {

    private final AcademicTermRepository termRepo = mock(AcademicTermRepository.class);
    private final RegistrationCampaignRepository campaignRepo = mock(RegistrationCampaignRepository.class);
    private final CampaignCourseRepository campaignCourseRepo = mock(CampaignCourseRepository.class);
    private final TermService service = new TermService(termRepo, campaignRepo, campaignCourseRepo);

    private AcademicTerm term() {
        AcademicTerm term = new AcademicTerm();
        term.setAcademicYear("2026-2027");
        term.setTermCode(TermTypes.SEMESTER_2);
        when(termRepo.findById(7L)).thenReturn(Optional.of(term));
        return term;
    }

    @Test
    void deletesTermWithoutCampaign() {
        AcademicTerm term = term();
        when(campaignRepo.findByTerm_Id(7L)).thenReturn(List.of());

        assertThat(service.delete(7L)).isEqualTo("20262");
        verify(termRepo).delete(term);
    }

    @Test
    void deletesCancelledDraftsTogetherWithTerm() {
        AcademicTerm term = term();
        RegistrationCampaign cancelled = mock(RegistrationCampaign.class);
        when(cancelled.getId()).thenReturn(3L);
        when(campaignRepo.findByTerm_Id(7L)).thenReturn(List.of(cancelled));

        service.delete(7L);

        verify(campaignCourseRepo).findByCampaign_Id(3L);
        verify(campaignRepo).delete(cancelled);
        verify(termRepo).delete(term);
    }

    @Test
    void refusesWhenTermHasLiveCampaign() {
        term();
        when(campaignRepo.existsByTerm_IdAndStatusNot(7L, CampaignService.CANCELLED)).thenReturn(true);

        assertThatThrownBy(() -> service.delete(7L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("20262");
        verify(termRepo, never()).delete(any(AcademicTerm.class));
    }

    @Test
    void refusesUnknownTerm() {
        when(termRepo.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(9L)).isInstanceOf(BusinessException.class);
    }
}
