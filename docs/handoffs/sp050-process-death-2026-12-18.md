# SP050 — recovery hai tiến trình

Report exact envelope/claims/citations/trace restored; same logical request not newly admitted; cleanup keeps B and A/r+1.

[Receipt](../evidence/sp-050/process-death-2026-12-18/execution.json) có manifest hai file test, PID/log/APK/testAPK hash, JVM/lint. API23 và36: đối chứng recover chưa seed bị từ chối; seed thành công → force-stop → ps không còn package → recover PID mới thành công.

Đây là QA synthetic candidate, seed commit xong rồi mới force-stop; không chứng minh kill giữa transaction, khôi phục Activity sau OS kill hay production/live/RC. Production code/schema/default gates không đổi. Test phase được bỏ qua khi chạy suite thường; cần runner rõ seed/recover và runId.
