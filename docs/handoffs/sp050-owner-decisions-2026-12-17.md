# SP050 — sửa finding và quyết định M2

Review nguồn: https://github.com/nigPeter2503/Social_Pilot/pull/152#pullrequestreview-6393611879. Đây là bổ sung sau packet consumer17/12; không tự resolve review hoặc nhận approval trên head mới.

Finding: JsonParser gộp duplicate field trước shape check, service trả JSON gốc còn mâu thuẫn. Regression trước sửa:3failure/26test, gồm service sai đường publish. Validator nay dùng JsonReader strict, tập tên decoded độc lập mỗi object trước khi tạo tree, END_DOCUMENT và giới hạn nesting phòng input bất thường; primitive số được giữ BigDecimal. Shape/type/source/claim/citation validators cũ giữ nguyên.

WeeklyReportDuplicateFieldsTest phủ duplicate same/different value, trước/sau, tên Unicode-escaped, root/claims/interpretations/hypotheses/actions, trailing document/comment. Hai object khác nhau vẫn dùng cùng tên field được. Service regression buộc INVALID_REPORT cho duplicate language VI/EN; không publish raw report mâu thuẫn. Không đổi typed source, frozen arithmetic, request trace hoặc gateway.

## Storage đã chốt phía M2

 ReportRevision PK(reportId,revision), UNIQUE(scopeKey,logicalRequestId), lưu sourceSetHash của typed manifest đã sắp thứ tự, tuần/zone/language và generation. SourceRef và Claim FK đủ cặp, PK thêm ordinal, ClaimSource nối đủ report/revision và hai ordinal. Trace lưu logicalRequestId và gatewayRequestId riêng, không bịa gateway ID khi admission fail. Completion chỉ publish khi CAS generation + current A/r + hash khớp, chèn claim/refs/trace nguyên tử. Chặn prune raw được tham chiếu. Khi phải xóa, invalidate rồi xóa output/refs trước raw theo A≤r, giữ B/r+1 và ledger đã gỡ định danh. Cần Minh chốt reuse/xóa và hai kỳ, Thiện xác nhận template. Chưa cấp version schema.

Không xin lại quyết định trên. Chưa cấp schema/migration thực; port/fixture không thay Room/restart. Minh hai kỳ/quyền reuse/xóa; Thiện template; chưa cấp schema.

Kiểm: [receipt](../evidence/sp-050/owner-fix-2026-12-17/execution.json), red/green/full logs cùng thư mục; local sourceBase+manifest, CI đọc riêng sau push. Device/Room/live/AI NOT_RUN. Nghị giữ composer/report UI; thiếu quyền/scope/stamps/nguồn thật vẫn fail closed.
