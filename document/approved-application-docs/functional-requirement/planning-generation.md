# Planning & Schedule Generation

<a id="fr-plan-001"></a>
## FR-PLAN-001 — Tự động sinh kế hoạch học tập tuần

- **Mô tả:** Hệ thống phải có khả năng tự động phân bổ danh sách các task tồn đọng vào các khoảng thời gian rảnh trong tuần để tạo thành một Kế hoạch học tập tuần (Weekly Study Plan) hoàn chỉnh.
- **Tiêu chí chấp nhận:**
  - Mỗi phân bổ là một Study Session có thời gian bắt đầu, kết thúc, ngày cụ thể và gắn với 01 Task xác định.
  - Toàn bộ các phân bổ phải tuân thủ nghiêm ngặt các Business Rules (BR-PLAN-001 đến BR-PLAN-008).
- **Mức độ ưu tiên:** MUST.

**Nguồn và trạng thái:** `docs/requirements_analysis_v0.1.md`, mục 9.4, FR-PLAN-001; được duyệt.

<a id="fr-plan-002"></a>
## FR-PLAN-002 — Tự động chia nhỏ task lớn thành nhiều Study Session

- **Mô tả:** Hệ thống phải tự động phân rã các task có Estimated Effort lớn hơn thời lượng tối đa của một phiên học (hoặc lớn hơn dung lượng của slot rảnh) thành nhiều Study Sessions rải đều qua các ngày trước deadline.
- **Tiêu chí chấp nhận:**
  - Tổng thời lượng của các session được phân bổ cho một task không vượt quá Remaining Effort của task đó.
  - Các session của cùng một task không bị xếp dồn ép thiếu thực tế (ví dụ: không xếp liên tục 6 tiếng trong 1 buổi nếu sinh viên không cho phép).
- **Mức độ ưu tiên:** MUST.

**Nguồn và trạng thái:** `docs/requirements_analysis_v0.1.md`, mục 9.4, FR-PLAN-002; được duyệt.

<a id="fr-plan-003"></a>
## FR-PLAN-003 — Review, Validation & Repair

- **Mô tả:** Mọi candidate phải được deterministic verifier kiểm tra mọi BR trước công bố. Review và sửa theo strategy contract, không bắt buộc ba LLM roles.
- **Tiêu chí chấp nhận:** Một initial generation và tối đa ba repair rounds trên toàn run, trong global budget. Khi lỗi hoặc hết budget, ưu tiên candidate AI hợp lệ đã xác minh; nếu không có, dùng deterministic fallback đã xác minh hoặc safe failure. Revalidate live snapshot trước publish và Apply; Human Apply tường minh là bắt buộc.
- **Mức độ ưu tiên:** MUST.

**Nguồn và trạng thái:** Owner amendment W6.1 ngày 2026-12-20, thay thế review cố định trước đây; xem [decision register](../system-design/08-decision-register.md).

<a id="fr-plan-004"></a>
## FR-PLAN-004 — Cảnh báo quá tải và nguy cơ trễ hạn

- **Mô tả:** Khi tổng Remaining Effort của các task cần hoàn thành trong tuần lớn hơn tổng số giờ rảnh khả dụng, hệ thống phải hiển thị cảnh báo quá tải rõ ràng, liệt kê các task có nguy cơ không kịp hoàn thành trước deadline.
- **Tiêu chí chấp nhận:**
  - Giao diện hiển thị chỉ báo quá tải màu đỏ/vàng kèm chênh lệch số giờ thiếu hụt.
- **Mức độ ưu tiên:** MUST.

**Nguồn và trạng thái:** `docs/requirements_analysis_v0.1.md`, mục 9.4, FR-PLAN-004; được duyệt.

<a id="fr-plan-005"></a>
## FR-PLAN-005 — Khóa cố định phiên học (Lock/Pin Session)

- **Mô tả:** Trong MVP, hệ thống phải cho phép sinh viên ghim cố định một phiên học trên lịch tuần để phiên học này không bị di chuyển trong các lần tái lập lịch sau.
- **Tiêu chí chấp nhận:**
  - Phiên học được đánh dấu biểu tượng "Đã khóa" (Pinned).
  - Thuật toán Re-plan giữ nguyên khung giờ của phiên học đã khóa.
- **Mức độ ưu tiên:** MUST.

**Nguồn và trạng thái:** `docs/requirements_analysis_v0.1.md`, mục 9.4, FR-PLAN-005; yêu cầu được duyệt. Mức COULD trong bản nguồn được thay bằng MUST cho MVP theo quyết định người dùng ngày 2026-10-14.

<a id="fr-plan-006"></a>
## FR-PLAN-006 — Planning Strategy Support

- **Mô tả:** Hỗ trợ DETERMINISTIC, WORKFLOW, SINGLE_AGENT và MULTI_AGENT trên cùng domain, snapshot, BR, verifier và lifecycle; chọn bằng backend config và cố định theo run.
- **Tiêu chí chấp nhận:** Ghi requested/actual strategy, provenance và outcome. Multi-Agent có delegation động, sequential và parallel, tối đa hai subagents đồng thời. Dùng chung evaluation framework; không tuyên bố PASS khi chưa đủ bằng chứng cho cả bốn strategy.
- **Mức độ ưu tiên:** MUST.

**Nguồn và trạng thái:** Owner amendment W6.1 ngày 2026-12-20; [decision register](../system-design/08-decision-register.md).
