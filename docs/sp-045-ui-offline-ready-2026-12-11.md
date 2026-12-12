# SP-045 — UI/offline sẵn sàng review · 11/12/2026

Source cuối **`0e672b9952cf0c173d0cb944611202c1e3d1fa9d`**. Lượt này dùng0 Meta GET, không boot/sửa SP045_Live hoặc app gốc. Chỉ QA AVD/package riêng chứa fixture được reset. [Đề xuất7 GET để người dùng duyệt](sp-045-meta-get-proposal-2026-12-11.md) vẫn **0 approved/0 used**; không kế thừa ngân sách4GET đã hết.

## Vấn đề đã xử lý

1. Test shortcut gọi startActivity rồi có thể assert trước onNewIntent/route hoàn tất. Log trong UI dispatch cho thấy visibleBeforeDelivery=false, sau đó route ready. Thêm bounded wait cho đúng nút provider hiển thị; timeout vẫn fail, không biến lỗi thànhPASS. Thêm hai thứ tự language→shortcut và shortcut→language→shortcut. Đây là sửa đồng bộ test theo protocol bất đồng bộ; không khẳng định đã chứng minh mọi cơ chế của failure lịch sử.
2. Tìm được lỗi production thực ở khôi phục ngôn ngữ: framework/API yêu cầuen nhưng saved RadioButton state ghi ngượcvi qua listener. Regression trên API36 đã đỏ **requested en / observed vi / appLocales vi** trước sửa. Trong activity_main.xml, nhóm radio và hai nút ngôn ngữ đặt saveEnabled=false: selection là projection của LocaleManager/AppCompat, không là state độc lập để restore. Ngôn ngữ nội dung brief và các input khác vẫn được test bảo toàn.
3. Fixture locale được sửa để gọi API sau Activity.onCreate, khôi phục locale khi delegate còn tồn tại và chờ resource thực đã đổi. [AppCompat API contract](https://developer.android.com/reference/androidx/appcompat/app/AppCompatDelegate) và source cache1.7.0 được đối chiếu; không chỉ chờ tags yêu cầu.

Production Java metrics/schema không đổi so với source live3117e35; **production resource đã đổi** ở layout ngôn ngữ. Không gọi capture live cũ là live trên source mới. App/QA APK mới có hash riêng trong source manifest; chưa cài app mới lên clone live.

## Kiểm chứng cuối

| Kiểm tra | Kết quả | Phạm vi |
| --- | --- | --- |
| JDK21 offline app/test APK, JVM, lint | PASS; JVM774/774/53 suites được cache UP-TO-DATE cho input không đổi; lint0 lỗi/74 warning | Không tính774 ca là chạy mới. |
| API23 combined | **3 lượt ×11/11 PASS** | Cùng source/APK cuối, process mới giữa lượt; không resetQA package giữa3lượt. |
| API36 combined | **3 lượt ×11/11 PASS** | Có regression framework locale từng đỏ và cả hai ordering. |
| Channel states VI/EN | loading, ready-empty, offline/error empty, offline/error cached, quyền thiếu/unsupported/unverified/available, filter | Fixture renderer mô phỏng, không cấp quyền thật hay persist dữ liệu giả. |
| Room→UI/recreation thật trong QA | offline empty sau load và recreate; fixtures không xuất hiện sau recreate | Cached clone thật là evidence lịch sử đã có, không chạy lại lượt này. |

Tổng **66 lần thực thi test cuối**, mỗi run11case =5navigation+2language+2ordering+2Channel-state. Các failure/iteration trước được giữ riêng và không tínhPASS. [Kết quả máy](evidence/sp-045/ui-offline-ready-2026-12-11/results.json), [red regression đã lọc](evidence/sp-045/ui-offline-ready-2026-12-11/framework-locale-red-filtered.txt), [hash/source](evidence/sp-045/ui-offline-ready-2026-12-11/source-manifest.json).

State error/permission đi qua renderer bằng reflection sau khi ViewModel thật settle; đây là phép kiểm presentation, không giả vờ đã inject lỗi provider/storage end-to-end. Domain null/gap/401/backoff/dedup/migration/cleanup vẫn dựa suite111+4restart/API source067df37 và delta consumer1/API source6e84b6f đã ghi trong packet trước. Không mở rộng sang SP047 renderer snapshot hoặc toàn bộ UI ứng dụng, không claim visual/screenshot audit.

## Ba tiêu chí Issue47 và gate còn lại

| Tiêu chí | Bằng chứng hiện có | Còn lại |
| --- | --- | --- |
| Hai thời điểm thật và source/definition | IG reach0→0/source3117e35, IDs/readback giữ trên clone; follower6GET/source076a16f là lịch sử. | Metadata/follower mới chỉ là đề xuất7GET chưa duyệt; app tích hợp không backfill; không có lịch sử schedule nhiều ngày. |
| Missing/permission/gap, account, reach riêng impression | Fixture/Room/worker cũ và presentation VI/EN mới không promote generic grant; media vẫn UNVERIFIED_CALLER_INPUT. | Real-provider fault/permission/missed schedule chưa chạy; metadata đọc độc lập và follower mới chờ duyệt. Không thay impression bằngreach. |
| Dedup/backoff/delete/migration/platform | Suite source-specific111/API và restart; locale resource mới kiểm cảAPI23/36. | Main vẫnv6, nghiệm thu app tích hợpv7 và consumerSP046 7→8 chờ workflow/merge được phép. |

**Đã sẵn sàng gửi human review trong phạm vi SP045 đã làm.** Cần Minh/owner Channel-OAuth xác nhận contract envelope, hai thành viên khác tác giả approve head cuối. UI/offline phạm vi trên không còn failure mở trong6run cuối; mức bao phủ toàn ứng dụng/integrated acceptance vẫn có giới hạn. Không dùng test hoặc ngân sách Meta để thay approval.

7GET đề xuất gồm1 metadata media +3 followerPage +3 followerIG, exactURL/phase/stop-gates trong tài liệu riêng. Không xin insightsGET mới vì reachT1/T2 đã có. Metadata evidence không tự thêm enumVERIFIED vào contract hiện chỉ hỗ trợUNVERIFIED_CALLER_INPUT. Chưa có phạm vi/account test lỗi hợp lệ để hứa providerfailure thật; không revoke/token-sai/endpointlạ để ép lỗi.

Publication head/CI/reviews ghi sau push trong body [PR119](https://github.com/nigPeter2503/Social_Pilot/pull/119) và workspace receipt/masterplan. Chỉ stageSP045; không comment/request review, merge, closeIssue/Done, không sửa#127/SP046production7→8/047/048. New diff-check/JSON/link/secret scan và committed hashes kiểm trước/sau publication; capture whitespace lịch sử giữ nguyên.
