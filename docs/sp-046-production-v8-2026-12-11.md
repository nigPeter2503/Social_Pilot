> Bản ghi lịch sử của source 731c9a1 trước default Provider. Trạng thái binding hiện tại và kiểm chứng source mới: [Default binding](sp-046-default-binding-2026-12-11.md).

# SP-046 — production v8 và hậu merge SP-045 · 11/12/2026

Source **`731c9a1756733b0419fc88085a531f4a47716b3f`**, merge mainv7 **`6939a62afb22adf01c04f87620819b6afd7c9537`**. User đã ủy quyền production7→8 sau khi SP045 hậumerge đạt. **0 Meta GET mới**, không boot/ghi app gốc hoặc SP045_Live. [Results](evidence/sp-046/production-v8-2026-12-11/results.json) · [Source/APK/input hashes](evidence/sp-046/production-v8-2026-12-11/source-manifest.json).

## SP-045 hậu merge đã làm

QA riêng trên main6939a62/v7: build/JVM782/54suites/lint0errors-74warnings PASS; API23 và36 mỗi36suite+2process-restart phases PASS. Bao gồm production fresh/1–6→7/root preservation, worker/Room/Channel vàlocale/navigation. MO_PHONG; không thu lại live evidence. [Upstream QA receipt](evidence/sp-046/production-v8-2026-12-11/upstream-v7-qa/results.json). MergeSP0454d195c0/schema7/DAO đã pin choSP046; không tựđóngIssue47 hoặcDone.

## Implementation v8

- Giữ shared AppDatabase/socialpilot.db, thêm ProjectionCommit vàProjectionExecution, DAOs/schema8, migration7→8 additive với indexes; giữ exports1–7 và chain migrations cũ. Không database runtime mới hoặc destructivefallback.
- Hòa giải AppContainer giữ metricAccess/Snapshot/worker, Channel/OAuth/PublishedPost/comment/editor/publish và các thay đổi main mới; thêm analytics conditional binding.
- Factory chỉREADY khi snapshots cùngdatabase/API_THAT, bridge dùng đúngstore vàplanner cùngDB. Mapper dùng đúngplanner củacollector; không còn composition durable UUID→unbound cache path.
- Background worker materialize sau collectioncommit; configuredsource theo dõi published_posts invalidation đểmaterialize metadata saucommit. Projection/plan retire cùngtransaction vớiSnapshot kểcả khi consumer chưa cấu hìnhregistry; giữ revisionB/r+1.
- Historical candidate fixtures loại port chưa có bằng unsupported overrides; các suite durableplan/cohort vàRoomAnalyticsSource hiện chạy trên productionbuilder8. Không ghi kết quả này vào capture cũ.

## Validation cuối

| Kiểm tra | Kết quả |
| --- | --- |
| Offline JDK21 app/testAPK/JVM/lint | PASS; JVM785/55suites,0failure/error; lint0/74. Build-final executed JVM; build-device cached unchanged JVM, không đếm chạy lại. |
| API23 +API36, packageQA riêng | Mỗi **75/75 suite +6/6 process-restart phases PASS**; tổng162 invocations, gồm sourcev8 mới. |
| Fresh/từng1–7→8 | Production builder; bảo toàn root/queue/comment/Snapshot, writes/reopen sauupgrade. |
| 7→8 rollback | Inject lỗi sau DDL: trởv7/không bảngprojection, draft giữ nguyên; mở lại production8 thànhcông. |
| Filtered real-evidence | Bốn capture follower FB/IG cùngexact IDs/timestamps/source/definition/status vàoQA schema7→8, factoryREADY→repository→typedDTO→reopenprojectionUUID; callbackcollect/provider phải không được gọi. Follower1→1 từngaccount, delta0/growth0 đã đốichiếu ởcalculator packettrước. |
| Durable UUID/cohort/cleanup | Missing/deleted/corruptplan, replaynopromotion, independentcohort, retainedgood/nullgap/timezone, metadataaftercommit, transactionrollback/retention/B-r+1 trênproduction8. |
| UI scope | Channel/locale/navigation/offline fixtures; không dashboardSP047 hoặc whole-app visual audit. |

Logs api23/api36-suite và6restartphases/API trong cùng thưmục evidence. Assets replay chứa dữ liệu đã lọc từngphasesource140a2ad; không token/Authorization/Keystore/cursor/rawDB. Synthetic credential refs chỉ thuộcQA; API_THAT namespace ởcase replay không phải lần collect/provider mới.

## Giới hạn và review cần chốt

**Factory/integration ports đã kiểm trênproduction8; defaultAppContainer vẫn DEPENDENCIES_UNAVAILABLE nếu consumer chưa cungcấp Provider với reviewedregistry/alignment.** Không tự tạo alignment proof/metricgrant hay tuyên bố dashboardREADY. Consumer/Thiện phải review cấu hìnhbinding thực vàtypedDTO0.1.0; dashboard thuộcSP047, không làm tronglượt này. Hooks AppContainer chỉactive cho source đãbind; test metadata/materialization riêng vàfactoryDAO/repository không được gọi là normal dashboardend-to-end.

Livepermission/data failure vàmissed schedule nhiều ngày không chạy; giữfixturecoverage vàcác giới hạn nguồnSP045. Registry/alignment consumerACK và2human approvals trênhead cuối vẫnPENDING. GiữPR127Draft, khôngmerge/Issueclose/Done.

## Ba tiêu chí Issue48

1. Fixture75 vàofflinecalculator haiaccount đã có; mới bổsung mainDB8mapper/factory/repository/DTOreplay trên evidence thật +timezone query VN. Đây là offline replay, không thêm HTTP/tuần lịch sử mới.
2. Zero denominator/nullgap/definition compatibility vàerror-retainedgood cóJVM/devicecoverage; không gọiprovider đểtạo lỗi quyền, không biếnmissing thành0%.
3. TypedDTO/query0.1.0 giữcontract; queuedconsumer tests vàfactoryDTOreplay PASS. HumanconsumerACK/bindingregistry/alignment/UI SP047 chưa có, không tựpromoteREADY.

[Draft review request, chưa gửi](sp-046-review-request-draft.md). Saufix review: exactheadCI,2approvals, normalmerge/acceptance/tracker theoủyquyền.
