# Minor ADR

[Chỉ mục](../W6-generation.md). Các quyết định vẫn OPEN trừ phần có ghi rõ quyết định của owner; xem D-08/10/12/13 trong [register](../../../approved-application-docs/system-design/08-decision-register.md).

| ID / status | Câu hỏi | Options / khuyến nghị | Hệ quả |
|---|---|---|---|
| W6-01 OPEN | Max3 là initial hay repair; latency? | Đề xuất 1 initial+max3 repair, absolute budget ưu tiên, 12s compute/15s UI target; alternative total3 | Freeze call count/queue budget, đo thực trước NFR acceptance |
| W6-02 PARTIALLY DECIDED | Model/provider/structured output? | Quyết định của owner ngày 2026-12-16: hỗ trợ OpenAI qua endpoint tương thích OpenAI và Ollama. Model cụ thể, structured output, cấu hình, ngân sách, cách chọn hoặc chuyển provider vẫn OPEN. | Dự kiến cấu hình, spike và kiểm thử riêng từng provider; fallback khi timeout/429/lỗi schema; không ghi PII hay prompt thô vào log. Gate triển khai công khai D-13 vẫn mở. Quyết định này không duyệt toàn bộ kế hoạch hay xác nhận đã hỗ trợ runtime. |
| W6-03 OPEN | Archive confirmation gắn Apply thế nào? | Khuyến nghị dedicated confirmed archive+revision command với fingerprint/version/key cùng transaction; alternative bước chuẩn bị trả token rồi Apply tiêu thụ | Freeze DTO/lifecycle/expiry; không thay D-09 policy và không để intermediate archive commit |
| W6-04 OPEN | Run/apply preconditions, receipt và queue policy? | Khuyến nghị owner lock+inputVersion+base active/latest draft+digest, durable DB run lease, key replay hash; alternative broker chưa cần | Freeze If-Match target và supersession/poll backoff/rate limits; stale trả conflict rõ |
| W6-05 OPEN | UX review/Apply tối thiểu? | Tái dùng component project, draft/active rõ, tuần calendar + thống kê/cảnh báo + confirmation; alternative list mobile cùng dữ liệu | Wireframe là proposal, không duyệt W7 manual edit hay W10 explanation |
| W6-06 OPEN | Nháp hợp lệ nhưng trống có được Apply? | Wireframe tạm ẩn Apply khi không có capacity; alternative cho xác nhận nháp trống với impact rõ | Chưa chốt policy; không biến việc ẩn nút trong mẫu thành acceptance rule. Phải xét lịch active và D-09 trước khi chọn. |

Envelope API mới là contract đã được owner cho phép 2026-12-15 tại [plan](../api-response-envelope.md); không phục hồi direct DTO trong D-10 cũ. D-13 có nguyên tắc privacy đã chấp nhận nhưng retention/provider deletion/deployment controls còn mở; không tự đặt policy hoặc tuyên bố public-ready. Khi chốt từng quyết định ghi nguồn và ngày.

