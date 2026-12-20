# SP-048 · Handoff render Goal chính xác cho SP-049 · 20/12/2026

[Probe JVM](goal-dashboard-probe.txt) chạy 24 kiểm tra trên `GoalRevisionEditor` và `PersistedGoalReader` ở `9fdf4b50`, với store và write port giả lập. Bao phủ create/edit, CAS conflict giữ input, stale scope, callback nhầm request, rời màn, 0/UNKNOWN/−25%/125%.

[Dashboard main](https://github.com/nigPeter2503/Social_Pilot/blob/1ee8e2c1069f48751aed99be3ca8c063121c17c9/android/app/src/main/java/com/socialpilot/app/ui/AnalyticsDashboardActivity.java#L154) đang đọc `GoalView.progress()`. Legacy progress của envelope opt-in để null; consumer đọc `progressExact` để hiển thị đủ số chính xác, reason và completion. Giữ cặp request/calculation tới `deliver`, chỉ render phần được chấp nhận, hủy khi đổi scope hoặc rời màn. Với CAS conflict giữ nội dung form; reload sau `SAVED`.

| Người | Đầu vào còn chờ |
|---|---|
| Minh | Metric LEVEL thật đã xác nhận, scope/revision, baseline/current IDs, version/unit/quality/provenance. DELTA cần interval, cohort, coverage và điều kiện reset nếu muốn dùng. Capture follower cũ chỉ dùng đối chiếu. |
| Đạt | Review tương quan request/cache và shared-leaf provenance, xác nhận base phát hành + slot Goal theo #127. Head ứng viên còn export v7; export v8 main đã có. |
| Thiện | Nối form và dashboard qua save/observe, giữ giá trị exact và provenance. Giao log tạo → mở lại, sửa revision, CAS, stale scope A/B/r+1 và 0/UNKNOWN/âm/>100% trên app tích hợp. |

Bản probe kiểm boundary JVM; bằng chứng lưu bền và UI chính thức thuộc lượt Room/SP-049 sau khi có binding.
