package vn.edu.et4430.entity;

import jakarta.persistence.*;

/** Kết quả học tập của sinh viên với một học phần. Điểm F là chưa đạt (phải học lại). */
@Entity
@Table(name = "completed_course", uniqueConstraints = @UniqueConstraint(name = "uq_completed_course", columnNames = {"student_id", "course_id"}))
public class CompletedCourse {

    public static final String FAILED = "F";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "completed_course_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private StudentProfile student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "course_id", nullable = false)
    private Course course;

    @Column(name = "grade", nullable = false, columnDefinition = "text")
    private String grade;

    public CompletedCourse() {
    }

    public Long getId() {
        return id;
    }

    public StudentProfile getStudent() {
        return student;
    }

    public void setStudent(StudentProfile student) {
        this.student = student;
    }

    public Course getCourse() {
        return course;
    }

    public void setCourse(Course course) {
        this.course = course;
    }

    public String getGrade() {
        return grade;
    }

    public void setGrade(String grade) {
        this.grade = grade;
    }

    /** Đã đạt học phần (mọi điểm khác F). */
    public boolean isPassed() {
        return grade != null && !FAILED.equalsIgnoreCase(grade.trim());
    }
}
