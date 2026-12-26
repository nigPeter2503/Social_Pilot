# SP048 — sửa finding và quyết định M2

Review nguồn: https://github.com/nigPeter2503/Social_Pilot/pull/150#pullrequestreview-6393608810. Đây là bổ sung sau packet consumer17/12; không tự resolve review hoặc nhận approval trên head mới.

Finding: cùng leaf tại start vừa baseline vừa observation làm actualSources rỗng. Regression trước sửa fail1/5. GoalCalculator.sourceIds thành công có prefix baselineIds và suffix actual IDs; mapper kiểm prefix, validate refs hợp nhất nhưng xuất riêng từng vai trò. Cùng Source được giữ trong cả hai danh sách khi thật sự được dùng; baseline không tự thành actual và UNKNOWN không bịa attempted refs. Thêm sample thứ30 baseline-also-current-at-start, xuất lại response qua code thật. Không đổi calculator/completion/precision/shared DTO.

Regression GoalReadEnvelopeTest kiểm cả shared leaf và baseline riêng, missing/reset UNKNOWN; GoalConsumerSamplesTest giữ oracle30case và so serialized response. SourceId không phải snapshotId; không thêm UUID/provenance giả.

## Storage đã chốt phía M2

 GoalRevision PK(goalId,revision), scope/definitionVersion/unit/cohort/timezone bất biến. GoalHead CAS theo expectedRevision và current A/r. Chèn revision + baseline refs (FK đủ cặp, PK thêm ordinal, unique theo nguồn trong vai trò) cùng transaction, CAS 0 dòng phải rollback. Dùng FK sample đầy đủ khi có raw. Cache tách (goalId,revision,queryKey,sourceSetHash), gồm scope, quality và provenance, không đổi nguồn cũ khi refresh. Chặn prune raw đang dùng, khi bắt buộc xóa thì invalidate rồi xóa cache/refs trước raw A≤r, giữ B/r+1. Chấp nhận mapper chưa bind, giữ DELTA_EVIDENCE_REQUIRED. Chưa cấp số migration.

Không xin lại quyết định trên. Chưa cấp schema/migration thực; port/fixture không thay Room/restart. migration chưa cấp, runtime binding/quality vẫn thiếu.

Kiểm: [receipt](../evidence/sp-048/owner-fix-2026-12-17/execution.json), red/green/full logs cùng thư mục; local sourceBase+manifest, CI đọc riêng sau push. Device/Room/live/AI NOT_RUN. Nghị giữ composer/report UI; thiếu quyền/scope/stamps/nguồn thật vẫn fail closed.
