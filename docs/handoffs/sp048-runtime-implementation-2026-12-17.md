# SP048 — implementation trên đầu vào M2 đã chốt

SqlGoalStore triển khai WritePort: immutable revision, baseline/raw FK, head CAS, cache và refs riêng vai trò, rollback/cleanup. PersistedGoalReader nối current goal với producer samples/envelope, refresh 110→50% và125→125%, generation chặn kết quả cũ. Chưa đăng ký migration/producer authority.

## Kiểm chứng

- Source base afd105dab63e67f1b63ce07d8460350c1347d1ee + working-tree manifest trong [receipt](../evidence/sp-048/implementation-2026-12-17/execution.json). Commit đính kèm docs không thay execution manifest.
- Bốn Gradle tasks PASS; 868 JVM/66 suites;0fail/error/skip; lint0/72.
- API23/API36: 4 test/API23, 4 test/API36 PASS. SQLite candidate và UI synthetic chạy thật; close/reopen không là process-death. Không cộng branch/suite chồng lấp.
- QA package riêng com.socialpilot.app.qa.sp048; không phải RC chung, không kiểm production migration.

## Cách dùng

- Các SQL adapter nhận SupportSQLiteDatabase do caller quản lý, authority/reference callbacks phải đọc trong cùng transaction; không tự mở database hoặc đăng ký schema. createCandidateSchema chỉ dùng cho schema candidate QA.
- AppDatabase/builder/shared contract/default registry không đổi. Chỉ debug QA suffix tùy chọn trong Gradle để tránh lẫn v7/v8 giữa nhánh; khi không truyền property applicationId giữ nguyên.
- Test package com.socialpilot.app.feature có nguồn và expected trực tiếp trong androidTest. Dữ liệu synthetic chỉ có ở instrumentation; production không có fallback fixture.

## Còn thiếu để chạy production/nghiệm thu

- Đạt giao release base/export/slot schema; không xin lại PK/FK/CAS/order/quota/report M2. 7→8 analytics projection,8→9 IG giữ nguyên.
- Minh giao authority grant/ownership/continuity/parent/UNKNOWN/TTL/zone/reuse/xóa và nguồn thật; FAQ thật/chữ ký chủ kênh, calibration có xác nhận và model/budget chưa được tự cấp.
- Thiện xác nhận wording/template; SP047/SP049 vẫn thuộc Thiện. Nghị giữ composer và màn báo cáo.
- Binding production/lifecycle toàn app, nguồn thật, gateway thật và RC chung vẫn cần kiểm sau khi các đầu vào trên có. Không tự resolve findings/approve/merge/Done.
