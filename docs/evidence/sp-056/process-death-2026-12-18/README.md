# E073–E078 — recovery PID mới và composition QA

[Index](index-delta.json) ghim source/result/hash của5PR và10lượt seed/recover API23/36; E078 kiểm bản ghép riêng: 1035 JVM, lint0error, mỗiAPI31ca feature đạt +5phase tests bỏ qua có chủ đích. Không cộng suite giữa nhánh/API.

Seed instrumentation commit và kết thúc rồi force-stop packageQA; recover mở lại cùngDB với PID mới. Không chứng minh kill giữa transaction hoặc Activity khôi phục sau OS kill. Dùng fake authority/candidate schema; không API/AI/live, worker hay send production.

Giữ nguyên canonical65, ma trận46rows, E066–E072; rc=null/locked=false/videoNOT_RECORDED và không nâng nghiệm thu. [Composition](composition-execution.json) ghi recipe, manifest đầy đủ, fixture assembly correction và default bindings.
