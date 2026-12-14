package vn.edu.et4430.web;

import java.math.BigDecimal;
import java.security.Principal;
import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import vn.edu.et4430.entity.CourseRegistration;
import vn.edu.et4430.entity.RegistrationCampaign;
import vn.edu.et4430.entity.StudentProfile;
import vn.edu.et4430.repository.NotificationRepository;
import vn.edu.et4430.repository.RegistrationCampaignRepository;
import vn.edu.et4430.service.BusinessException;
import vn.edu.et4430.service.CampaignService;
import vn.edu.et4430.service.StudentRegistrationService;
import vn.edu.et4430.service.WarningPolicy;

/** Màn hình sinh viên: UC1 bước 6–8 và UC2 đăng ký học phần (chọn vào danh sách tạm rồi gửi). */
@Controller
@RequestMapping("/sv")
public class StudentController {

    private final StudentRegistrationService registrationService;
    private final NotificationRepository notificationRepo;
    private final RegistrationCampaignRepository campaignRepo;

    public StudentController(StudentRegistrationService registrationService,
                             NotificationRepository notificationRepo,
                             RegistrationCampaignRepository campaignRepo) {
        this.registrationService = registrationService;
        this.notificationRepo = notificationRepo;
        this.campaignRepo = campaignRepo;
    }

    /** Thông báo, đợt đăng ký và mức cảnh báo học tập của chính sinh viên. */
    @GetMapping
    public String index(Principal principal, Model model) {
        StudentProfile student = registrationService.getStudent(principal.getName());
        model.addAttribute("student", student);
        model.addAttribute("notifications", notificationRepo.findAllByOrderByPublishedAtDesc());
        model.addAttribute("campaigns", campaignRepo.findByStatusOrderByPublishedAtDesc(CampaignService.PUBLISHED));
        return "sv/index";
    }

    /** Tab "Đăng ký học phần": mở đợt đang diễn ra, nếu không có thì đợt mới nhất. */
    @GetMapping("/register")
    public String currentCampaign(RedirectAttributes ra) {
        List<RegistrationCampaign> published = campaignRepo.findByStatusOrderByPublishedAtDesc(CampaignService.PUBLISHED);
        RegistrationCampaign target = published.stream()
                .filter(CampaignService::isRegistrationOpen)
                .findFirst()
                .orElse(published.isEmpty() ? null : published.get(0));
        if (target == null) {
            ra.addFlashAttribute("error", "Hiện chưa có đợt đăng ký học phần nào được công bố.");
            return "redirect:/sv";
        }
        return "redirect:/sv/campaigns/" + target.getId();
    }

    /** Danh sách học phần của đợt + đăng ký. */
    @GetMapping("/campaigns/{id}")
    public String campaign(@PathVariable("id") Long id, Principal principal, Model model, RedirectAttributes ra) {
        RegistrationCampaign campaign = campaignRepo.findById(id)
                .filter(c -> CampaignService.PUBLISHED.equals(c.getStatus()))
                .orElse(null);
        if (campaign == null) {
            ra.addFlashAttribute("error", "Không tìm thấy đợt đăng ký.");
            return "redirect:/sv";
        }
        StudentProfile student = registrationService.getStudent(principal.getName());
        List<StudentRegistrationService.CatalogRow> courses = registrationService.catalog(student, campaign);
        List<CourseRegistration> regs = registrationService.draft(student.getId(), id);
        BigDecimal total = StudentRegistrationService.totalCredits(regs);
        int level = student.getAcademicWarningLevel();

        model.addAttribute("campaign", campaign);
        model.addAttribute("student", student);
        model.addAttribute("courses", courses);
        model.addAttribute("registrations", regs);
        model.addAttribute("unsentChanges", registrationService.hasUnsentChanges(student.getId(), id));
        model.addAttribute("totalCredits", total);
        model.addAttribute("maxCredits", WarningPolicy.maxCredits(level));
        model.addAttribute("minCredits", WarningPolicy.minCredits(level));
        model.addAttribute("belowMin", total.compareTo(BigDecimal.valueOf(WarningPolicy.minCredits(level))) < 0);
        int max = WarningPolicy.maxCredits(level);
        int percent = max <= 0 ? (total.signum() > 0 ? 100 : 0)
                : Math.min(100, total.multiply(BigDecimal.valueOf(100)).intValue() / max);
        model.addAttribute("progressPercent", percent);
        model.addAttribute("windowOpen", CampaignService.isRegistrationOpen(campaign));
        model.addAttribute("canRegister", WarningPolicy.canRegister(level));
        return "sv/campaign";
    }

    /** Thêm học phần vào danh sách tạm (chưa gửi). */
    @PostMapping("/campaigns/{id}/courses/add")
    public String add(@PathVariable("id") Long id, @RequestParam("campaignCourseId") Long ccId,
                      Principal principal, RedirectAttributes ra) {
        try {
            registrationService.addToDraft(principal.getName(), ccId);
            ra.addFlashAttribute("info", "Đã thêm học phần vào danh sách. Bấm \"Gửi đăng ký\" để lưu.");
        } catch (BusinessException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/sv/campaigns/" + id;
    }

    /** Bỏ học phần khỏi danh sách. */
    @PostMapping("/campaigns/{id}/courses/remove")
    public String remove(@PathVariable("id") Long id, @RequestParam("campaignCourseId") Long ccId,
                         Principal principal, RedirectAttributes ra) {
        try {
            registrationService.removeFromDraft(principal.getName(), ccId);
            ra.addFlashAttribute("info", "Đã bỏ học phần khỏi danh sách.");
        } catch (BusinessException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/sv/campaigns/" + id;
    }

    /** Gửi danh sách đăng ký lên hệ thống. */
    @PostMapping("/campaigns/{id}/submit")
    public String submit(@PathVariable("id") Long id, Principal principal, RedirectAttributes ra) {
        try {
            registrationService.submit(principal.getName(), id);
            ra.addFlashAttribute("info", "Gửi đăng ký thành công. Kết quả đăng ký hiển thị ở cột bên phải.");
        } catch (BusinessException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/sv/campaigns/" + id;
    }
}
