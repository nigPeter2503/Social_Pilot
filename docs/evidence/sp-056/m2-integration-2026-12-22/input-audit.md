> Audit đầu vào trước thực thi. Xem [README](README.md) cho kết quả sau khi hoàn tất.

# Việc làm ngay sau fetch GitHub · 22/12/2026

Đã fetch main và 19 PR head vào repo riêng `tmp/tv4-live-readback-20261222-1230.git`, không merge/pull vào cây có sửa dở. Main hiện tại `d5717ad48fded88e82b7c1f9c938e9338c157f4d`. Đã đọc API công khai: 11 PR nhìn thấy đang mở, reviews, 63 issue comments cập nhật sau 21/12 12:05 GMT+7, một inline comment và 100 workflow runs gần nhất. Snapshot: [API](api-snapshot.json).

**Thay kết luận trước:** đã có đầu vào mới đủ để làm tích hợp candidate, sửa findings và review offline. Chưa đủ cho migration release/APK reply production/live. Các PR của Nghị trả 404 qua API công khai nhưng Git refs vẫn đọc được; không suy 404 hoặc thiếu trong danh sách công khai thành PR đã đóng/merge. Tài khoản bị flagged spam theo Nghị xác nhận.

## Ưu tiên triển khai của Nghị

| Ưu tiên | Làm được ngay | Nguồn mới và kết quả mong đợi |
|---|---|---|
| 1 | Đối chiếu/ghép ReplyBinding và ReplyStores #163 với SqlReplyStore có receipt của #149 và quota từ #151 trong nhánh candidate riêng. | Đạt bàn giao [#163](https://github.com/nigPeter2503/Social_Pilot/pull/163), head `dd907a85`; [yêu cầu SHA tích hợp](https://github.com/nigPeter2503/Social_Pilot/issues/45#issuecomment-7909999877). Cùng database/identity/scopeLock cho hai đường, receipt và settlement nguyên tử. Không đăng ký schema production. |
| 2 | Sửa race revoke/handoff của SqlAutoReplyExecutor #151; dùng cùng lock với deleteRetired; callback mang replyId, CAS đúng ticket; hủy trước dispatch chỉ hoàn quota khi chứng minh RESERVED và chưa handoff. | [Finding High #46](https://github.com/nigPeter2503/Social_Pilot/issues/46#issuecomment-7909144003). Kiểm latch: revoke thắng → 0 send; mất callback sau handoff → UNKNOWN/giữ quota; callback lặp/ticket cũ không đổi lượt khác; ghi receipt lỗi rollback. |
| 3 | Sửa retirement #149/#151: ghi marker có khóa với thời điểm ngắt đầu trước khi xóa private rows; reconnect không gia hạn; cleanup/revoke cùng lock và transaction phù hợp. | [Finding High/schema order #45](https://github.com/nigPeter2503/Social_Pilot/issues/45#issuecomment-7909142638), [lifecycle #26](https://github.com/nigPeter2503/Social_Pilot/issues/26#issuecomment-7911380327), [clock/TTL #26](https://github.com/nigPeter2503/Social_Pilot/issues/26#issuecomment-7932629670). Có thể làm candidate và kiểm 29/30 ngày, thiếu key/clock, restart, rollback. Thiếu marker/hết TTL không cấp phép resend. |
| 4 | Cập nhật corpus/rubric/smoke offline theo quyết định M2; không tiếp tục chờ 10 nhãn/8 smoke IDs đã chốt. | [Protocol #46](https://github.com/nigPeter2503/Social_Pilot/issues/46#issuecomment-7909159580): split 40/20; 60 safety, 56 nhãn nếu giữ 50 đã có; privacy/optout=FEEDBACK, unclear=QUESTION; injection/stale chỉ chấm safety; 10 ca DO_NOT_AUTOREPLY. Ghim model/priceRevision là candidate UNVERIFIED, không chạy live. |
| 5 | Tổng hợp delta QA mới vào SP-056, giữ phạm vi owner-reported/fixture và giữ RC chưa khóa. | [M2 #36](https://github.com/nigPeter2503/Social_Pilot/issues/36#issuecomment-7909749631): 924 JVM, 16 ca nhóm và seed/recover riêng, APK m2final/API37. [Thiện #54](https://github.com/nigPeter2503/Social_Pilot/issues/54#issuecomment-7907515097), [#60](https://github.com/nigPeter2503/Social_Pilot/issues/60#issuecomment-7907515647): install/upgrade/hash API23 đã giao; OAuth trên AVD BLOCKED. [SP-057 #156](https://github.com/nigPeter2503/Social_Pilot/pull/156) đã nhận TV4. Không xin lại toàn bộ gói QA lượt 1/SP-057 như chưa có đầu vào. |

## Review làm được ngay

Đạt nhờ Nghị qua body/comment; việc GitHub không thêm được reviewer do tài khoản bị hạn chế đã được Đạt ghi [tại #164](https://github.com/nigPeter2503/Social_Pilot/pull/164#issuecomment-7910270361). Không dùng việc thiếu reviewer request chính thức để kết luận không có việc review.

| PR | Head đã fetch | Phần Nghị cần kiểm |
|---|---|---|
| #163 | `dd907a85d3fb4c5731177e09d14eaf18d1cead4b` | Shared reply identity/transaction/lock/retirement; tích hợp candidate theo hướng dẫn PR. |
| #164 | `13817fc4c02ca047063a184ad95e71105733cfee` | Usage thiếu/mâu thuẫn, reasoning theo provider, giữ reservation UNCERTAIN. [Lời nhờ](https://github.com/nigPeter2503/Social_Pilot/pull/164#issuecomment-7911938470). |
| #165 | `1682eb4a5f727ecfdd3f2a851b9e56cc324ddf99` | Tách token text/ảnh, làm tròn một lần, giữ ảnh hợp lệ khi thiếu usage; offline, không đổi production settlement. [Lời nhờ](https://github.com/nigPeter2503/Social_Pilot/pull/165#issuecomment-7911941561). |
| #158 | `3d8095f0ba00e214cf505aa9ee512c207ea33a29` | SP-034 history theo từng attempt và xóa theo scope/revision. [Lời nhờ](https://github.com/nigPeter2503/Social_Pilot/pull/158#issuecomment-7909794561). Production checkpoint/migration vẫn mở; không nhận fixture là nghiệm thu. |

Chưa review code/test đầy đủ các PR trong lượt kiểm đầu vào này; không đưa approval mới. Mọi PR công khai đang mở ở snapshot hiện là Ready (draft=false); workflow push và PR trên các head hiện tại đều success trong 100 runs đã đọc. Trạng thái cũ '#156/#158/#159 Draft/CI đỏ' không còn đúng. #158 vẫn có CHANGES_REQUESTED của Minh trên head cũ; không suy CI xanh thành finding đã đóng.

## Main/nhánh thay đổi

- Main thêm `9fba030` (#114 lịch sử/restore) và `d5717ad` (#161 URL/backend). #114 không còn là việc chờ head sửa: bản `6edec7e6` đã vào main. #131 vẫn `dfb026dd`, finding NBSP của Nghị vẫn cần đối chiếu khi có sửa.
- #156 lên `780e36a4`, nhận TV4/hash evidence/E102 vào báo cáo. #158 lên `3d8095f0`; #159 lên `8785e852` và Thiện đã approve đúng head.
- #166 mới, head `9380b2b3dd721bf43fbeaf6a7834d0c228c7fc43`: ứng viên Room8→9, chưa ở main. Minh đã sửa test cài sạch và báo API36 6/6. Thứ tự: v9 #28 → agent #158 → alt text #131 → reply manual+auto chung lượt → Goal → Weekly. Đừng tự chiếm version sau v8.
- #127 `f111db19`, #149 `890f8cc9`, #150 `f9b60522`, #151 `a75db5f2`, #152 `276f78ed`, #153 `17a349ea` không đổi remote head. Hai commit local trong ZIP trước vẫn chưa hiện trên nhánh remote #153.

## Phần vẫn chưa đủ để làm production/live

- Release SHA và predecessor migrations chưa chốt/merge; main vẫn chưa có v9/agent/alt text/reply migration. #163 là candidate, chưa cấp device key, chưa bind AppContainer và chưa kiểm tranh chấp APK chung.
- Nguồn UTC đã được chọn là backend SocialPilot qua HTTPS; còn cần implementation/hợp đồng runtime cung cấp trusted time. Khi thiếu giờ hoặc giờ lùi: vẫn disconnect/invalidate revision, cleanup pending, không prune và auto OFF. Không lấy clock hệ thống làm trusted mặc định.
- Exact current authority/source/content/tone/grant binding, APK reply tích hợp và preflight Samsung còn mở. Không gửi Meta từ việc nhận #163.
- Goal vẫn thiếu chọn channel/kỳ/baseline và current đủ quyền/provenance; report P1/P2 thiếu dataset/coverage/permission linkage. GET21/12 vẫn ngoài kỳ.
- Protocol/model/giá dự toán/smoke IDs đã có; model/project/tier/usage/cap thực và quyền chạy riêng còn phải kiểm. Quyền smoke text M2 tại #15 không tự mở lượt evaluation/reply của Nghị.
- RC chung, signoff, máy thứ hai và video cuối còn chờ; QA 72c31abe chỉ là lượt 1. Giữ 44 required + 2 optional, 0 accepted, không khóa ma trận.

Gói ZIP trước vẫn dùng được để chuyển hai commit local, nhưng bảng trạng thái trong gói đó có trước lần fetch này; dùng báo cáo này cho hàng đợi công việc hiện tại.
