# Test Plan / Report

## Test Plan

Chạy toàn bộ test frontend và production build. Kiểm tra trên Chrome luồng đăng ký, menu hai kích thước, các đường dẫn cũ, chuyển cách xem và chuyển đúng tuần sang AI Planner. Dùng phản hồi API cô lập trong phiên Chrome thử nghiệm.

## Test Report

| Kiểm tra | Lệnh | Kết quả |
| --- | --- | --- |
| Toàn bộ frontend | `npm.cmd test` tại `FE` | **PASS**, 337 test trong 37 file. Log cục bộ `vitest.log`. |
| TypeScript và production bundle | `npm.cmd run build` tại `FE` | **PASS**. Log cục bộ `build.log`. |
| Chrome trên frontend tại cổng 5173, với phản hồi API mô phỏng | `node .tmp/evidence/navigation-cleanup/20261228-03/browser.cjs` tại root | **PASS**. Log cục bộ `browser.log`. |
| Chạy luồng đăng ký và tạo đề xuất Re-plan với backend thật | N/A | **NOT RUN**. Bài kiểm tra Chrome xác nhận điều hướng đến AI Planner, chưa chạy sinh đề xuất. |

Kiểm tra trước khi push trên bản xuất riêng của commit `6dc4bb6`: `npm.cmd test` và `npm.cmd run build` đều **PASS**, với 337 test trong 37 file. Log cục bộ tại `.tmp/evidence/navigation-cleanup/commit-test.log` và `.tmp/evidence/navigation-cleanup/commit-build.log`.

Các log của lượt cuối nằm trong `.tmp/evidence/navigation-cleanup/20261228-03/`. Lần Chrome đầu **FAIL** do selector mật khẩu trong script thử nghiệm hết thời gian. Lần cuối dùng selector theo thuộc tính `autocomplete` và chạy qua luồng từ trang gốc. Log lần đầu nằm tại `.tmp/evidence/navigation-cleanup/20261228-01/browser.log`.
