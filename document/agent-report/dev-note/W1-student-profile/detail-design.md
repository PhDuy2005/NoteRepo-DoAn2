# W1 — DD (Detail Design, dev-note)

Design intent và contract chi tiết ở [W1 dev-plan DD](../../dev-plan/W1-student-profile/detail-design.md). Implementation shape hiện hành được kiểm tra tĩnh ngày 2026-12-14:

~~~text
profile/
├── controller/ProfileController.java
├── service/ProfileService.java
├── repository/{StudentProfileRepository,CommandReceiptRepository}.java
└── domain/
    ├── ProfileValues.java
    ├── entity/{StudentProfile,CommandReceipt}.java
    └── dto/
        ├── request/{CreateProfileRequest,UpdateProfileRequest,ProfileInput}.java
        └── response/ProfileResponse.java
~~~

- `StudentProfileRepository` và `CommandReceiptRepository` mở rộng `JpaRepository`; runtime persistence methods/queries được khai báo trên repository interfaces.
- `StudentProfileRepository.lockOwner` giữ owner-row lock bằng native scalar query giới hạn trong repository. `findByOwnerForUpdate` dùng JPQL với `PESSIMISTIC_WRITE`.
- Receipt lookup dùng derived query theo owner + operation + idempotency key.
- `StudentProfile` và `CommandReceipt` dùng trường private và constructor không tham số protected cho JPA. `ProfileValues` kiểm tra giới hạn dạng `int` trước khi entity chuyển sang `short`. `StudentProfile.update` thay giá trị và tăng version một lần.
- `ProfileService` nhận hai repository interfaces, map response và sở hữu transaction boundary. Không còn SQL, JPQL, `JdbcTemplate` hoặc `EntityManager` query trực tiếp trong service theo static scan coordinator.
- Controller giới hạn role USER và lấy owner từ `CurrentUser.id`. Request DTO giữ sự hiện diện và kiểu JSON gốc khi bind. Sau khi kiểm tra khóa, receipt hoặc version theo thứ tự hiện hành, service yêu cầu DTO chuyển thành `ProfileValues`. Response dùng `ProfileResponse` phẳng cho cả lưu mới và replay.
- Frontend khóa các ô nhập, nút lưu và thao tác xác nhận đối chiếu trong khi chờ ghi. API transport chỉ serialize tám thuộc tính ghi được. Conflict giữ draft để người dùng xác nhận version trước khi lưu lại.

Xem [Test Report](test-plan-report.md) để đối chiếu source review và kiểm chứng runtime. User acceptance còn pending review cuối.
