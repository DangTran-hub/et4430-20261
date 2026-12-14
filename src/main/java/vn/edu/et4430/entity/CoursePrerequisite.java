package vn.edu.et4430.entity;

import jakarta.persistence.*;

/** Học phần tiên quyết: muốn đăng ký {@link #course} thì phải hoàn thành {@link #prerequisite}. */
@Entity
@Table(name = "course_prerequisite", uniqueConstraints = @UniqueConstraint(name = "uq_course_prerequisite", columnNames = {"course_id", "prerequisite_course_id"}))
public class CoursePrerequisite {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "prerequisite_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "course_id", nullable = false)
    private Course course;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "prerequisite_course_id", nullable = false)
    private Course prerequisite;

    public CoursePrerequisite() {
    }

    public Long getId() {
        return id;
    }

    public Course getCourse() {
        return course;
    }

    public void setCourse(Course course) {
        this.course = course;
    }

    public Course getPrerequisite() {
        return prerequisite;
    }

    public void setPrerequisite(Course prerequisite) {
        this.prerequisite = prerequisite;
    }
}
