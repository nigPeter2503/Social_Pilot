# SP048 — payload tiêu thụ và oracle

READY_TO_DELIVER sample; calculator/editor/observation/envelope/mapper ALREADY_IMPLEMENTED ở PR150 1f74454e8a49155520e423a8b1e46a76a5f8cf2a. Không đổi contract/shared registry/schema. Tất cả sample SYNTHETIC_MO_PHONG.

[Request + oracle](../evidence/sp-048/consumer-2026-12-17/requests-oracle.json) có full typed scope, opaque scopeKey, registry version, UTC epoch bounds và IANA zone. [Response](../evidence/sp-048/consumer-2026-12-17/responses.json) do serializer Gson trên mapper → editor → calculator → envelope thật tạo; snapshot/collection/leaf IDs và provenance đi nguyên trong response. Đây là lời gọi module, chưa là HTTP API. baselineAt/start=2026-12-06T17:00:00Z; end=2026-12-13T17:00:00Z. Source IDs synthetic không phải source thật.

| Baseline → target / actual | Phép tính tay | Completion / reason |
|---|---|---|
| 100→120 /110 | (110−100)×100/20=50 | IN_PROGRESS/NONE |
| 100→120 /95 | (95−100)×100/20=−25 | IN_PROGRESS/NONE |
| 100→120 /125 | (125−100)×100/20=125 | REACHED/NONE |
| 100→120 /110, now=end |50|NOT_REACHED/NONE|
| stale/partial actual110 |50|UNKNOWN/STALE hoặc PARTIAL_COVERAGE|
| null/reset/exclusive end |null|UNKNOWN/MISSING_CURRENT hoặc COUNTER_RESET|
| 0→3 /1 |100/3 DECIMAL128|IN_PROGRESS, không làm tròn để suy completion|
| 9007199254740992→9007199254741012 /9007199254741002 |10×100/20=50|Exact, không qua double|

Thiện/SP049: nạp theo case.id; format progressExact, giữ completion/reason riêng; lỗi editor theo field/code; provenance gắn từng leaf. Long trong GoalView/raw source phải được parse losslessly (Java long/BigDecimal); JS Number không giữ mọi count. Giá trị decimal authoritative của progress là chuỗi. Test GoalConsumerSamplesTest kiểm oracle độc lập và JSON response chống drift; includes thiếu registry version, từng Boolean quality, exact Long.MAX_VALUE, metadata sai revision/definition và boundary LEVEL.

Đạt: payload cho goal_revisions + baseline refs composite FK; cần quyết định model cuối theo đề xuất đã có: cache key sourceSetHash/queryKey, current-scope+CAS transaction, rollback revision/refs, retention referenced source và disconnect A≤r giữ B/r+1. Lịch12→13 chỉ dự kiến, không xin lại precision/envelope ACK. WritePort trong test chỉ xác thực write intent, không là Room. Runtime save/observe/restart NOT_RUN.

Nghị producer: current scope/registry authoritative version và quality binding còn thiếu ở runtime; sample không cấp authority. ENGAGEMENT_INCREASE từ raw cumulative/observed total trả DELTA_EVIDENCE_REQUIRED: cần interval đóng góp, cohort/ownership, source refs và coverage/reset proof, không tự lấy total làm mức tăng. Giữ gate hiện hành của Minh.

Bộ29ca tách missing-baseline lúc save (INVALID/INVALID_SOURCE, không ghi) và read-missing-baseline cho goal đã có nhưng thiếu baseline refs (UNKNOWN/MISSING_BASELINE, actual/progress=null). readOnlyExisting là chế độ fixture đọc domain, không tuyên bố dữ liệu Room đã tồn tại.
