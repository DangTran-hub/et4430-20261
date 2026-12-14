package vn.edu.et4430.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.edu.et4430.entity.CompletedCourse;

public interface CompletedCourseRepository extends JpaRepository<CompletedCourse, Long> {
    List<CompletedCourse> findByStudent_Id(Long studentId);
}
