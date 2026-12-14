# Use case 2: Đăng ký học phần trực tuyến (giai đoạn 1)

Nguồn: tài liệu `USECASE2.docx` của nhóm (đặc tả use case ID 3 và bảng test case B1–B5).

## Phạm vi

Sinh viên chọn **học phần** muốn học trong kỳ (chưa chọn lớp học phần), hệ thống kiểm tra điều kiện,
sinh viên xác nhận gửi và tra cứu lại kết quả.

- Đã làm: nhóm **B2** (thời gian đăng ký), **B3** (danh mục), **B4** (đăng ký học phần).
- Chưa làm theo ghi chú của tài liệu: **B1** (phiên đăng nhập – dùng sẵn Spring Security của UC1),
  **B5** (PĐT chốt mở / hủy học phần – thuộc phần đăng ký lớp).
- Không kiểm tra trùng lịch và sĩ số lớp: giai đoạn 1 chưa có lớp học phần (bước 8 của bản gốc đã bỏ).

## Luồng chính

1. Sinh viên đăng nhập, mở tab "Đăng ký học phần".
2. Hệ thống hiển thị danh mục học phần dự kiến mở của đợt, dành cho chương trình của sinh viên.
3. Sinh viên bấm "Thêm" ở học phần muốn học.
4. Hệ thống kiểm tra: thời gian đăng ký, mức cảnh báo học tập, học phần đã hoàn thành, trùng,
   học phần tiên quyết, giới hạn tín chỉ tối đa.
5. Hợp lệ thì học phần vào **danh sách tạm** (nhãn "Tạm – chưa gửi").
6. Sinh viên bấm "Gửi đăng ký".
7. Hệ thống lưu kết quả (nhãn "Đã gửi") và hiển thị lại để sinh viên tra cứu.

## Quy tắc nghiệp vụ

| Quy tắc | Chi tiết | Test |
|---|---|---|
| Thời gian | Được thêm / bỏ / gửi khi giờ mở ≤ hiện tại ≤ giờ đóng (tính cả đúng thời điểm mở và đóng). Ngoài thời gian chỉ xem được. | B2.01–B2.03, B2.05 |
| Chưa chọn lớp | Mọi yêu cầu chọn lớp học phần ở giai đoạn 1 đều bị từ chối. | B2.04 |
| Danh mục | Chỉ gồm học phần đang mở (`offering_status = OPEN`) của đợt đã công bố. | B3.01 |
| Đối tượng | Học phần có quy tắc mở (`course_term_rule`) chỉ gắn với chương trình khác thì bị ẩn và không đăng ký được. Quy tắc không ghi chương trình = dành cho tất cả. | B3.04 |
| Đã hoàn thành | Học phần đã có điểm đạt (khác F) được đánh dấu và không đăng ký lại. Điểm F được đăng ký lại. | B3.02, B4.03 |
| Tiên quyết | Phải đạt mọi học phần tiên quyết; thông báo nêu rõ học phần còn thiếu. | B4.02 |
| Tín chỉ | Tối đa và tối thiểu theo mức cảnh báo học tập (`WarningPolicy`, mức bình thường 12–24 TC). Tối đa kiểm tra khi thêm, tối thiểu kiểm tra khi gửi. | B4.05, B4.06, B4.09 |
| Gửi | Danh sách rỗng bị từ chối. Gửi lại cùng danh sách không đổi gì. | B4.08, B4.10, B4.12 |
| Thống kê | PĐT chỉ đếm đăng ký **đã gửi**. Bỏ một học phần đã gửi thì số chỉ giảm sau khi gửi lại. | B4.11, B4.13 |
| Danh sách tạm | Lưu trong database nên đăng xuất, đóng trình duyệt rồi đăng nhập lại vẫn còn. | B4.14 |

## Dữ liệu (migration V3)

- `course_registration.status`: `DRAFT` (tạm) hoặc `SUBMITTED` (đã gửi); dữ liệu `REGISTERED` cũ được chuyển thành `SUBMITTED`.
- `course_registration.pending_removal`: học phần đã gửi nhưng sinh viên vừa bỏ, chờ gửi lại mới gỡ.
- `course_registration.submitted_at`: thời điểm gửi.
- `course_prerequisite(course_id, prerequisite_course_id)`: học phần tiên quyết.
- `completed_course(student_id, course_id, grade)`: kết quả học tập.

## Mã nguồn

- `service/StudentRegistrationService` – toàn bộ quy tắc ở trên.
- `web/StudentController` + `templates/sv/campaign.html` – trang đăng ký.
- `web/PdtController` – cột số sinh viên đăng ký chỉ đếm bản đã gửi.
- `config/DemoDataInitializer.seedUc2` – học phần, tiên quyết, kết quả học tập mẫu.
- Test: `StudentRegistrationServiceTest` (mỗi test một mã B2.xx–B4.xx), `StudentControllerTest` (dựng trang).

## Điểm còn mở

- Sinh viên đã gửi rồi bỏ bớt xuống dưới mức tối thiểu thì không gửi lại được; kết quả cũ giữ nguyên.
- Chưa có màn hình cho PĐT nhập học phần tiên quyết và kết quả học tập (hiện chỉ có dữ liệu demo).
- Học phần được thêm vào hệ thống sau khi đợt đã công bố không tự xuất hiện trong đợt đó.
