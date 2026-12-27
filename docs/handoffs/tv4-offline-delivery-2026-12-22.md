# Bàn giao công việc local của Nghị · 22/12/2026

Tài khoản `bob35306` bị flagged spam theo xác nhận của Nghị. Không tiếp tục đổi token/SSH hoặc thử push lặp lại. Người có quyền ghi hợp lệ trong nhóm nhận gói và push bằng tài khoản của chính mình; tác giả các commit được giữ nguyên.

## Kết quả và giới hạn

- Đã hoàn tất [chuẩn hóa scope/metric/Goal/report/APK](tv4-source-inputs-2026-12-22.md) và [JSON](tv4-source-inputs-2026-12-22.json), commit `7ca07690bc387a8946feab3b12105c4611a27902`; 17 kiểm documentary PASS.
- Đã rà 6 checkout dưới đây: sạch, không còn sửa dở. Năm PR code không phát sinh commit mới trong phiên; không trộn nhánh sản phẩm vào nhánh bằng chứng.
- Script `scripts/Receive-TV4Work.ps1` kiểm SHA256, base commit và bundle HEAD trước khi nhập vào nhánh `handoff/tv4-*` mới. Mặc định chỉ verify; `-Apply` mới tạo ref. Không checkout/reset/merge/push và không ghi đè nhánh hiện có.
- Phản hồi/review/CI mới chưa đọc được. Snapshot nội dung cuối là API ngày 21/12 12:05; Git ls-remote ngày 22/12 chỉ xác minh được hai head #149/#153. Trạng thái CI cũ không được tính cho commit mới.

| PR / nhánh | Head local khi rà | Việc đã xong / phần chờ |
|---|---|---|
| #127 `feat/sp-046-production-projection` | `f111db1976b065d3925b6b21adff0b860de8fe7d` | Candidate/source/schema đã giao; chờ release/producer/authority/lifecycle. |
| #149 `feat/sp-043-comment-core` | `890f8cc92042c255b4d1f76cbf222d8f9a51c53f` | Transport/Reader/receipt/UI/QA E104 và APK inspection đã xong; chờ binding contracts trước APK reply. |
| #150 `feat/sp-048-goal-domain` | `f9b605223de6b973e4efe3443698cd591a5fa051` | Domain/persistence candidate/exact progress đã giao; chờ channel/kỳ/baseline/current/producer và consumer SP-049. |
| #151 `feat/sp-044-auto-reply-policy` | `a75db5f2bce25cf5343d7d69518bc99cef0564a7` | Policy/marker/quota candidate và hồi quy đã giao; chờ key/claim/clock/prune/settlement cùng model/gold/smoke. |
| #152 `feat/sp-050-report-source-validator` | `276f78ed79834a0c1961db2a2c1f0b2674aa1577` | Frozen sources/validator/wording đã giao; chờ P1 dataset/P2 weekly coverage, nguồn có quyền dùng và release binding. |
| #153 `docs/sp-056-working-evidence` | Xem `targetCommit` trong manifest gửi kèm | Gói scope/metric và hướng dẫn nhận offline; chờ người nhóm push, sau đó xác minh head/CI. |

Tên nhánh code trong bảng phải được người nhận đối chiếu PR trước khi thao tác; gói này chỉ nhập/push nhánh bằng chứng #153. Chỉ `targetBranch` trong manifest giao nhận dùng cho lệnh push bên dưới.

## Phần đủ đầu vào đã hết sau gói này

Reader, transport, receipt, UI touch/restart, HTTPS/SQLite và crash E104 đã hoàn tất. Không lặp fixture hoặc tự tạo schema/authority/claim để thay hợp đồng thiếu. Còn lại:

| Người | Đầu vào/việc cần giao | Mở bước nào cho Nghị |
|---|---|---|
| Đạt | Release SHA/schema/slot/receipt migration/key/namespace/shared claim/quota/scope lock; identity/clock/prune/recovery/settlement; authoritative producer/grant contracts. Model/tier/priceRevision/gold/8 smoke IDs; SP-057. | Bind production, build reply APK có source receipt; evaluation AI thật khi các gate còn lại đủ. Review #127/#149/#150/#151/#152. |
| Minh | Meta reuse basis/scope linkage/deletion receipt; chọn Goal channel/kỳ/baseline; P1 dataset và P2 weekly coverage; RC/SP-052. Sau khi có APK reply: exact capability/current revision/QA ROOT và grants. | Collector/Goal/report nguồn thật; preflight Samsung. Ownership/read/follower/consent/OAuth metadata đã có, không xin lại. Review #153. |
| Thiện | Consumer/common APK UI/Goal progressExact logs, install-upgrade/OAuth, máy thứ hai/signoff/video SP-058; sửa #131 NBSP và #114 image decode/architecture. | QA tích hợp và nghiệm thu theo RC; Nghị review lại khi có head sửa. |

Giữ 44 required + 2 optional, 0 nghiệm thu, RC chưa khóa. Không có Meta/AI call hay Android runtime test mới trong phiên đóng gói.

## Người nhận: Minh hoặc Đạt

Giải nén gói vào một thư mục. Gói gồm manifest, bundle tăng dần từ base `17a349ea533aa301da245deed172ea9f0c6cd5c4`, patch dự phòng, script nhận và hướng dẫn. SHA256 trong manifest kiểm hỏng file khi vận chuyển; người nhận vẫn review diff trước khi push.

Dùng PowerShell 7 và clone sạch của Social_Pilot có quyền đọc/ghi. Thay `D:\work\Social_Pilot` và `D:\received\TV4` bằng đường dẫn thực:

```powershell
$repo = 'D:\work\Social_Pilot'
$packet = 'D:\received\TV4'
git -C $repo fetch origin refs/heads/docs/sp-056-working-evidence
# Nếu lệnh fetch lỗi thì dừng, không chạy các lệnh nhập/push phía sau.
& "$packet\Receive-TV4Work.ps1" -Manifest "$packet\manifest.json" -Repository $repo
& "$packet\Receive-TV4Work.ps1" -Manifest "$packet\manifest.json" -Repository $repo -Apply
```

Chỉ tiếp tục nếu cả verify/import thành công. Lấy manifest và review toàn bộ delta:

```powershell
$delivery = Get-Content "$packet\manifest.json" -Raw | ConvertFrom-Json
git -C $repo log --oneline "$($delivery.baseCommit)..$($delivery.importBranch)"
git -C $repo diff --check "$($delivery.baseCommit)..$($delivery.importBranch)"
git -C $repo diff --stat "$($delivery.baseCommit)..$($delivery.importBranch)"
git -C $repo diff "$($delivery.baseCommit)..$($delivery.importBranch)"
```

Sau khi review, push bình thường (không `--force`):

```powershell
git -C $repo push origin "$($delivery.importBranch):refs/heads/$($delivery.targetBranch)"
git -C $repo ls-remote origin "refs/heads/$($delivery.targetBranch)"
```

Head trả về phải bằng `targetCommit`. Nếu remote đã tiến và push bị non-fast-forward, dừng để đối chiếu thay đổi mới; không reset/force hoặc tự chép đè. Người nhận kiểm CI và báo lại link/head/kết quả. Gói không tự đăng comment hoặc yêu cầu review.

Nếu dùng patch dự phòng: chỉ `git am` trên nhánh sạch bắt đầu đúng `baseCommit`; commit SHA có thể đổi khi nhập patch. Không nhập cả bundle lẫn patch. Bundle là phương án ưu tiên để giữ nguyên SHA.

## Tin nhắn có thể gửi kèm file ZIP

> Minh/Đạt nhận giúp gói TV4 này. Tài khoản Nghị đang bị flagged spam nên chưa push được. Gói có commit chuẩn hóa đầu vào W4–5 và hướng dẫn bàn giao, không đổi code production; base là 17a349ea, target đầy đủ trong manifest. Nhờ chạy verify, nhập nhánh riêng, review diff rồi push thường vào docs/sp-056-working-evidence (#153), không force. Sau đó gửi lại head và CI. Các phần runtime còn chờ contracts của Đạt; dữ liệu/QA còn thiếu đã ghi theo từng người. Bundle giữ nguyên tác giả commit.
