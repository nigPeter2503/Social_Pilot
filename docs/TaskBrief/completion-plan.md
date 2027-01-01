# SocialPilot · Kế hoạch hoàn thiện 44 yêu cầu

> **[Bàn giao TV4 ngày 01/01/2027](../handoffs/tv4-2027-01-01.md)** · Minh giao Nghị toàn quyền thao tác thật trên Facebook Page và Instagram Professional của đồ án. Nghị tự quyết nội dung và xác nhận từng đích. Xem biên bản để tra điều kiện UTC, AI và phần việc còn lại của Đạt, Thiện. Quyết định này thay các yêu cầu cũ về việc xin Minh duyệt từng lượt. Các số lượng issue, PR và lịch bên dưới thuộc mốc 17/12.

[SP-055 · Điều phối và theo dõi trở ngại](https://github.com/nigPeter2503/Social_Pilot/issues/57) · [Project 5](https://github.com/users/nigPeter2503/projects/5) · [Proposal §5.1](../SocialPilot_Proposal_Java.md) · [Ma trận](../requirements.md) · [Quy trình](../../CONTRIBUTING.md)

**Mốc rà soát 17/12/2026, UTC+7** · [main 3829250c](https://github.com/nigPeter2503/Social_Pilot/tree/3829250c3d3a2b753ad76f63c6b0456fb9c61c50). Kế hoạch tiếp nối [đợt 24/11–03/12](W4-W5/week-4-5-taskbrief.md). Mốc 03/12 đã qua. Ngày 1 là ngày làm việc đầu tiên nhóm thống nhất bắt đầu. Các hạn dưới đây là đề xuất, chưa có hạn chính thức mới.

**Chỉ dùng ticket hiện có.** Trong 47 issue mở, 13 cần sửa mã hoặc cấu hình, 6 chờ PR, 11 chờ thử hoặc môi trường, 9 liên quan hồ sơ và bàn giao, 7 là issue cha, 1 đề nghị đóng sau xác nhận. 15 PR trong bảng bên dưới có phần giao với 13 issue. Chỉ tính công việc còn lại một lần. Bảng phân công không thay đổi assignee trên GitHub.

## Bắt đầu ngay

| Người | Ngày 1 | Đầu ra phải có trước khi người khác thử thật |
|---|---|---|
| Minh · TV1 | Chốt máy chạy backend, hostname, callback, quyền thử và khoản chi được phép. Xác nhận hạn và quyết định đổi LinkedIn sang Instagram với giảng viên. | Trước hết ngày 3 giao endpoint HTTPS chạy được, bằng chứng callback OAuth, Page và IG liên kết, revision và quyền theo từng thao tác. Thiện dựng và kiểm APK theo endpoint. Nghị xác minh bài, comment và dữ liệu đủ điều kiện thử. |
| Đạt · TV2 | Review #127 trước, xác nhận thứ tự Room với các owner. Cùng Minh chốt ngân sách thử SP-013. | Giao danh sách model, giá và khả năng đã kiểm trước ngày 5. Chưa xác minh thì tiếp tục chặn gọi thật. |
| Thiện · TV3 | Chuẩn bị máy thử, kiểm hướng nâng cấp, đồng bộ #114 trên nền #146. Xác nhận định nghĩa số liệu của SP-066. | Ngày 3 giao Minh profile caption, ảnh và yêu cầu alt text. Giao Nghị mẫu hiển thị số, lỗi và thiếu dữ liệu VI/EN trước ngày 7. |
| Nghị · TV4 | Tiếp tục review #127 theo production 0.1 và migration 7→8. Dùng kết quả quyền comment đã bàn giao để chuẩn bị kiểm Inbox trên hai kênh. Kiểm đường tạo truy vấn comment và lịch thu số liệu trên bản cài sạch. | Xác minh quyền đọc số liệu riêng trước khi thu T1 trên Facebook Page demo. Ghi thời điểm, định nghĩa, chủ bài và quyền. Tiếp tục thu hai kỳ đầy đủ và nghiệm thu Instagram theo phạm vi đã chốt. |

## Lịch điều phối đề xuất

| Ngày | Mốc cần đạt | Nếu đầu vào chưa có |
|---|---|---|
| 1–3 | Ghép nền Room 7→8, mở môi trường thử, xác nhận đầu vào cho cả bốn người. | Ghi phần bị chặn trên ticket đang mở, đầu mối và lần kiểm lại cuối ngày. Tiếp tục thử migration, dữ liệu mẫu có nhãn và lỗi. |
| 4–7 | Kiểm hai provider, sửa fallback, nối queue IG vào Room, có T1, thử inbox từ cài sạch và ghép dashboard. | Đừng ghi kết quả API từ fixture. Nếu quyền bị thiếu, tách kênh và thao tác bị ảnh hưởng. |
| 8–12 | Bàn giao checkpoint, lịch sử, alt text, đăng hai đích, dashboard, nháp và khóa trả lời. | Chạy thử độc lập theo hợp đồng. Chỉ ghép schema sau khi thay đổi trước đã vào main và qua migration. |
| 13–17 | Đối chiếu reply thật, tự trả lời có kiểm soát, mục tiêu, báo cáo và ngắt kênh. | Giữ tự trả lời tắt nếu chưa chứng minh an toàn. Chờ đủ kỳ đo để so biến động, ghi nhãn dữ liệu một phần. |
| 18–20 | Minh chốt ứng viên khi đủ điều kiện. Chạy 44 ca song song theo bảng cuối. | Chỉ khóa khi PR chức năng liên quan đã merge và có quyền, thiết bị, dữ liệu thật. Dời ca bị chặn và mốc sau tương ứng. |
| 21–23 | Sửa lại theo kết quả, chốt ma trận, báo cáo, bộ cài và demo. | Nếu có thay đổi mã, dựng lại ứng viên và thử lại các ca ảnh hưởng. Không mặc định đạt theo lịch. |

Ước lượng sơ bộ tính theo giờ owner còn lại, gồm tích hợp, test và ghi bằng chứng từng issue. Lịch giả định khoảng 5 giờ chính mỗi người mỗi ngày và quỹ review riêng 1–2 giờ khi có PR. Dự trù 1 giờ mỗi reviewer cho một lượt, tối đa 30 giờ nhóm cho 15 PR hiện hữu nếu phải kiểm lại cả hai người. Các PR tiếp nối tính thêm theo thực tế. Không tính giờ chờ quyền hoặc chờ đủ hai kỳ đo vào giờ code. Minh rà lại hạn sau ngày 3 và 10, đặc biệt tải của Nghị, lượt sửa của Đạt và thời gian đo. P0 mở phụ thuộc hoặc bảo vệ thao tác có rủi ro. P1 vẫn bắt buộc trước khi giao.

## Phân công 13 issue cần triển khai

Mỗi dòng có một owner theo tiêu đề nhóm. Cột review ghi hai người dự kiến cho thay đổi tiếp theo. Với PR đang mở, dùng cặp trong bảng PR. Luồng chờ chỉ bắt đầu tích hợp khi đầu vào đã được bàn giao. Có thể chuẩn bị test và giao diện trước theo hợp đồng. Không sửa đồng thời AppDatabase từ nhiều nhánh.

### Minh · Kết nối, hàng đợi và điều phối

| Issue · hạn · công | Đầu vào và việc còn làm | Điều kiện giao | Review |
|---|---|---|---|
| [SP-026](https://github.com/nigPeter2503/Social_Pilot/issues/28) · P0 · ngày 10 · 18–24h | Sau #127, lưu job IG trong lượt 8→9. Dùng lại chính sách #145, nối worker với xác nhận URL JPEG, version, containerId và dấu gửi. Phân biệt lỗi trước gửi với mất phản hồi sau gửi. | Thử offline, kill từng pha, bấm đôi, mạng/429, thu hồi quyền và URL hết hạn. Không đăng lại khi UNKNOWN. Đối chiếu số bài, trạng thái và permalink hai kênh với SP-025. | Đạt, Thiện |
| [SP-024](https://github.com/nigPeter2503/Social_Pilot/issues/26) · P0 · ngày 17 · 8–12h | Áp dụng định danh, giới hạn giữ dấu reply và hành vi xóa đã duyệt. Phối hợp Đạt và Nghị bổ sung hook khi SP-033/034 và SP-043/044 đã có kho dữ liệu. Tái dùng #108 và #138. | Ngắt A giữa lúc stream, gửi hoặc sync, sau restart không còn token, job hay dữ liệu riêng có thể hiển thị lại. Giữ kênh B, nháp chung và ngăn gửi trùng khi reconnect. | Đạt, Nghị |

Minh trực tiếp thử SP-022/053 với grant thật, đối chiếu quyền mention của SP-023, kiểm SP-025 cùng Thiện trên đúng ảnh và caption đã duyệt. Thiếu cơ chế refresh thì giữ F1.B3 ở mức bị chặn hoặc một phần theo proposal. Minh chủ trì các ca F1/F5 và điều phối SP-052. Mỗi chủ module tích hợp, dọn dữ liệu đúng phạm vi và ghi kết quả phần mình.

#### Quyết định TV1 đã duyệt ngày 17/12/2026

1. **#127 tiếp tục theo production 0.1 và migration Room 7→8.** Observed 0.2 là phần tiếp theo, sau khi Minh xác nhận quyền và phạm vi sử dụng nguồn, Đạt chốt schema và Nghị nối thu thập, lưu và đọc lại số liệu. Thiện đã xác nhận thiết kế đọc dữ liệu 0.2. [Bàn giao #127](https://github.com/nigPeter2503/Social_Pilot/pull/127#issuecomment-7809846514)
2. **Reply thủ công và tự động dùng cùng định danh và quy tắc an toàn.** Nhận diện tài khoản bằng nền tảng, loại tài khoản và ID gốc. `connectionRevision` dùng để vô hiệu hóa tác vụ cũ. Kết nối lại cùng tài khoản vẫn phải kiểm dấu chống gửi trùng. Lượt gửi thật đầu tiên dùng một comment cấp gốc đã xác minh trên mỗi kênh, sau khi có `REPLY_COMMENT` trên kết nối hiện hành. Chưa rõ comment cha thì chặn gửi. [D2 của SP-043](https://github.com/nigPeter2503/Social_Pilot/issues/45#issuecomment-7685339621)
3. **Đối soát trước khi gửi lại.** Giữ `UNKNOWN` qua restart và reconnect khi request có thể đã tới Meta. Nếu có `replyId`, đọc lại đúng luồng để xác nhận. Bằng chứng tin cậy request chưa rời ứng dụng xác nhận chưa gửi. Timeout, danh sách rỗng và thiếu `replyId` chưa đủ bằng chứng. Chỉ mở lượt gửi lại khi có bằng chứng lần trước chưa gửi và người dùng xác nhận. Khi ngắt kênh, xóa dữ liệu riêng theo phạm vi xóa đã chốt và giữ dấu chống trùng của reply tối đa 30 ngày tính từ lúc ngắt. Đạt triển khai dấu tối thiểu gồm định danh hành động, trạng thái và thời điểm. Hết hạn hoặc xóa dấu vẫn cần đối soát. Giữ tự trả lời tắt với bình luận cũ nếu chưa xác minh được lịch sử gửi. [Bàn giao #149](https://github.com/nigPeter2503/Social_Pilot/pull/149#issuecomment-7809837637)
4. **Tự trả lời mặc định tắt.** Chỉ thử tự gửi khi chủ kênh duyệt FAQ thật, các ca cấm đạt, và Đạt xác nhận quota cùng khóa gửi chung hoạt động với cả gửi tay lẫn tự động. Quyền trên kết nối và đích gửi phải được kiểm ngay trước khi gửi. [Bàn giao #151](https://github.com/nigPeter2503/Social_Pilot/pull/151#issuecomment-7809840573)
5. **Nguồn thử cho mục tiêu và báo cáo tuần.** Bắt đầu bằng Facebook Page demo nếu đủ quyền đọc. Dùng `Asia/Ho_Chi_Minh` và hai tuần hoàn chỉnh liên tiếp có cùng kênh, tập bài và định nghĩa chỉ số. Hai kỳ trong hồ sơ hiện thiếu dữ liệu hoặc độ phủ nên Nghị tiếp tục đo và ghi rõ phần thiếu. Dùng số liệu tổng hợp đã xác minh cho báo cáo nội bộ. Chỉ chuyển dữ liệu tối thiểu cần cho báo cáo sang model sau khi xác nhận quyền sử dụng cho AI. Instagram tiếp tục theo phạm vi nghiệm thu. [Bàn giao #150](https://github.com/nigPeter2503/Social_Pilot/pull/150#issuecomment-7809880825) · [Bàn giao #152](https://github.com/nigPeter2503/Social_Pilot/pull/152#issuecomment-7809843345)
6. **Bản ứng viên dùng hostname HTTPS cố định theo D3.** Minh bàn giao backend và callback. Thiện dựng APK trỏ đúng endpoint, ghi SHA nguồn, checksum và chữ ký, kiểm cài sạch và nâng cấp. Minh điều phối SP-052, mỗi owner xác nhận ca của mình trên cùng bản ứng viên. Nghị đưa các kết quả này vào SP-056. [D3 của SP-053](https://github.com/nigPeter2503/Social_Pilot/issues/55#issuecomment-7685427907) · [Bàn giao #153](https://github.com/nigPeter2503/Social_Pilot/pull/153#issuecomment-7809892679)

#### Kết quả xác minh quyền comment trên bản QA ngày 18/12/2026

| Kênh và kết nối QA | Đọc bình luận (`READ_COMMENTS`) | Gửi phản hồi (`REPLY_COMMENT`) |
|---|---|---|
| Facebook · Demo Page MD 24-31 · revision 1 | **Khả dụng · 08:48 (UTC+7).** Đọc 4 bình luận thật. Làm mới trả cùng 4 ID, không trùng. | **Khả dụng · 08:52 (UTC+7).** Gửi một phản hồi kiểm thử, đọc lại đúng bình luận cha, nội dung và Page gửi. |
| Instagram Professional · revision 2 | **Khả dụng · 08:59 (UTC+7).** Đọc 4 bình luận cấp gốc trên một bài thật. | **Khả dụng · 09:00 (UTC+7).** Gửi một phản hồi kiểm thử và đọc lại đúng ID và nội dung dưới bình luận cha. |

Minh đã bàn giao cho Nghị ID bài, phạm vi kết nối và kết quả đọc/gửi. Lượt gửi chạy qua APK kiểm thử riêng với grant của bản QA. [SP-042 · Bằng chứng đọc](https://github.com/nigPeter2503/Social_Pilot/issues/44#issuecomment-7827611873) · [SP-043 · Bằng chứng gửi và đọc lại](https://github.com/nigPeter2503/Social_Pilot/issues/45#issuecomment-7827612448)

**Inbox còn chờ kiểm thử trên bản tích hợp.** Nghị kiểm hai kênh cùng hiển thị, lọc theo kênh/bài/trạng thái, làm mới và đồng bộ nền, giữ cache offline và đọc lại sau restart. Khi luồng soạn, sửa, duyệt và gửi từ Inbox đã nối, kiểm gửi đúng bình luận cha, mất quyền, timeout và chống gửi trùng. Giữ tự trả lời mặc định tắt theo điều kiện đã chốt.

#### Việc Nghị có thể làm ngay và đầu vào còn chờ Minh

| Phạm vi | Nghị có thể làm ngay | Đầu vào Minh còn phải xác minh hoặc bàn giao |
|---|---|---|
| #127 · Analytics | Tiếp tục review 0.1 với Đạt và Thiện. Đối chiếu migration 7→8, truy vấn và hiển thị khi thiếu số liệu. Chuẩn bị collector và ca kiểm 0.2 bằng dữ liệu mẫu có nhãn. | Trước lượt thu thật, giao tài khoản, kênh, revision, quyền hiện hành và phạm vi được lưu nguồn. Nghị xác minh bài thuộc kênh và giao snapshot có định nghĩa, thời điểm, độ phủ. |
| #149 và #151 · Reply | Nối ngữ cảnh và soạn nháp, cùng Đạt tích hợp khóa gửi chung và quota. Dùng fixture kiểm parent chưa rõ, mất quyền, reconnect, `UNKNOWN` và các ca cấm của worker. Thiện hỗ trợ giao diện soạn và duyệt. | Minh đã bàn giao bằng chứng quyền của Facebook r1 và Instagram r2. Trước khi thử từ Inbox, Nghị kiểm lại quyền hiện hành và bình luận cấp gốc thuộc đúng bài/kênh. Nếu đổi kết nối hoặc Meta từ chối quyền thì xác minh lại với Minh. |
| #150 và #152 · Mục tiêu, báo cáo | Chuẩn bị mapper, repository, giao diện và lịch thu theo hai tuần đã chốt. Thử trạng thái thiếu dữ liệu và đối soát nguồn bằng fixture có nhãn. Đạt chốt lưu trữ, truy vết và xóa theo kênh. Thiện nối form mục tiêu và xác nhận mẫu câu VI/EN. | Minh xác minh quyền đọc **số liệu** trên Facebook Page demo, phạm vi dùng nguồn thật và quyền chuyển dữ liệu tối thiểu sang model. Bằng chứng quyền comment chỉ áp dụng cho comment. Nghị kiểm đủ độ phủ và chỉ so hai kỳ tương thích. Khi chưa có quyền dùng cho AI, tiếp tục dùng dữ liệu mẫu có nhãn. |
| #153 · Ma trận | Cập nhật ma trận, nguồn bằng chứng và kịch bản video. Giữ kết luận theo trạng thái thực tế từng ca. | Minh giao hostname, endpoint HTTPS, SHA backend, thông tin JAR và kết quả callback Meta. Thiện bàn giao APK đúng endpoint, hash, chữ ký và kết quả cài đặt. Minh và Thiện đối chiếu OAuth trên APK, sau đó Nghị nhận kết quả SP-052 trên cùng bản ứng viên. |

Biên bản bàn giao quyền Meta ghi nền tảng, tài khoản/kênh, revision, thao tác, thời điểm, nguồn bằng chứng đã che bí mật và trạng thái **đã xác minh**, **thiếu quyền** hoặc **chưa kiểm**. Việc duyệt quy tắc trong kế hoạch không thay kết quả xác minh quyền hoặc kết quả callback.

### Đạt · AI, ngân sách và schema

| Issue · hạn · công | Đầu vào và việc còn làm | Điều kiện giao | Review |
|---|---|---|---|
| [SP-028](https://github.com/nigPeter2503/Social_Pilot/issues/30) · P0 · ngày 5 · 8–12h | Cùng SP-013 xác minh model đích, tier giá, giới hạn, stream, ảnh và usage trước khi sửa registry. Giữ kiểm soát ngân sách, dùng lại hai adapter. | Một tác vụ text thật trên mỗi provider, đổi model giữ draft và usage. Chặn lựa chọn không hợp lệ. Đo API ảnh và template với SP-032. | Minh, Nghị |
| [SP-030](https://github.com/nigPeter2503/Social_Pilot/issues/32) · P0 · ngày 6 · 4–6h | Sửa ngay trên #157. Tách lỗi claimDispatch khỏi lỗi khả dụng của provider. Giải quyết yêu cầu sửa và kiểm với checkpoint #158. | Khi claim ném lỗi rồi giải phóng khoản giữ, bước outline chạy 0 lần trên cả hai provider. Lỗi kết nối hợp lệ trước gửi mới được chuyển một lần nếu đã bật và còn tiền. Không chuyển khi có kết quả một phần hoặc chưa rõ. | Minh, Nghị |
| [SP-033](https://github.com/nigPeter2503/Social_Pilot/issues/35) · P0 · ngày 9 · 8–12h | Dùng #158 và nền #155. Đăng ký schema, DAO và migration checkpoint một lần cho cả SP-034. Nối kho thật vào phiên, chặn chạy lại sau process death. | Xoay không tạo lượt mới, force-stop giữ phần đã nhận, hủy cả Future và HTTP, retry một nhánh giữ nhánh kia. Xác nhận store khác null trên bản thường. | Minh, Thiện |
| [SP-034](https://github.com/nigPeter2503/Social_Pilot/issues/36) · P1 · ngày 11 · 5–8h | Dùng chung kho trên. Hoàn chỉnh prompt ứng dụng, kết quả, token và chi phí theo phiên, kênh, bước và lần thử. | Xem offline, phân biệt thiếu và 0, không lộ key. Xóa log một kênh không xóa ledger hoặc log kênh khác. | Thiện, Nghị |

[RoomAgentStore.bind trong #158](https://github.com/nigPeter2503/Social_Pilot/blob/5915f0df9e0e4b5f7bdaa6b25ea52b69f4923eeb/android/app/src/main/java/com/socialpilot/app/data/ai/pipeline/RoomAgentStore.java#L42) trả null khi thiếu AgentDao.Schema. Kiểm lại việc đăng ký trên bản ghép. Đạt dùng cùng lượt chạy cho SP-027/029/031/032, đối chiếu 20 brief VI/EN, timestamp hai nhánh, ảnh, ngân sách và hủy.

### Thiện · Editor, UI analytics và kiểm thử Android

| Issue · hạn · công | Đầu vào và việc còn làm | Điều kiện giao | Review |
|---|---|---|---|
| [SP-039](https://github.com/nigPeter2503/Social_Pilot/issues/41) · P1 · ngày 12 · 12–16h | Ghép phần sửa đoạn, hook và ảnh của #131. Bổ sung alt text gắn version sau khi thống nhất với Đạt và Minh. Giao Minh DTO để nối payload SP-025. | Tạo, sửa, lưu, khôi phục đúng ảnh. Sửa sau duyệt phải duyệt lại. Đọc lại alt trên kênh hỗ trợ và báo rõ nếu không truyền được. Thử phản hồi cũ khi đã đổi ảnh. | Đạt, Minh |
| [SP-049](https://github.com/nigPeter2503/Social_Pilot/issues/51) · P1 · ngày 16 · 8–12h | Tái dùng phân nhóm #147 và hợp đồng #150. Chuẩn bị form bằng dữ liệu có nhãn, nối lưu và quan sát sau SP-048. | Đổi chủ đề, định dạng, giờ đúng dữ liệu nguồn. Đặt đích và hạn, tiến độ cập nhật sau sync. Khởi động lại offline vẫn thấy mục tiêu. Không tính lại trong View. | Nghị, Minh |

Thiện xử lý các PR editor và dashboard theo bảng bên dưới, hỗ trợ Nghị giao diện soạn phản hồi theo hợp đồng SP-043, kiểm riêng SP-051 khi offline trước start và retry. Chỉ sửa nếu tái hiện được request mới. Dùng cùng đợt kiểm SP-036/037/038/040 để quay bằng chứng. Chuẩn bị gói SP-058 từ sớm.

### Nghị · Bình luận, dữ liệu và báo cáo

| Issue · hạn · công | Đầu vào và việc còn làm | Điều kiện giao | Review |
|---|---|---|---|
| [SP-041](https://github.com/nigPeter2503/Social_Pilot/issues/43) · P0 · ngày 6 · 6–10h | Tái dùng #87. Từ PublishedPost đã xác minh, tạo query khi cache rỗng, nối làm mới và gọi worker nền. Kiểm cùng SP-042. | Cài sạch, đọc hai kênh, phân trang và sync lặp không trùng. Hiện giờ cập nhật, giữ cache qua restart, xử lý 429 và dừng khi ngắt. | Minh, Đạt |
| [SP-043](https://github.com/nigPeter2503/Social_Pilot/issues/45) · P0 · ngày 13 · 16–22h | Sau #149, SP-041 và model thật, nối phân loại, ngữ cảnh bài, giọng văn, nháp, xác nhận và gửi. Minh giao định danh tài khoản và bằng chứng quyền hiện hành. Nghị xác minh comment cha và phiên bản nguồn, phối hợp Đạt dùng chung khóa gửi và quota với SP-044. | 60 mẫu gán nhãn, lưu dự đoán, số sai, ma trận nhầm lẫn. Reply đúng parent trên cả hai nền tảng, giữ nháp khi mất quyền. Chặn parent chưa rõ, không gửi lại mù sau timeout. | Đạt, Thiện |
| [SP-048](https://github.com/nigPeter2503/Social_Pilot/issues/50) · P1 · ngày 14 · 8–12h | Sau #127 và #150, nối mapper với metadata thật, lưu chỉ số, baseline, mức đích, hạn và revision. Giao Thiện luồng quan sát ngay khi có. | Đối chiếu kỳ đã kết thúc, số 0, thiếu mẫu và đổi kênh. Sau sync hoặc restart không đổi đích, thiếu nguồn hiện chưa xác định. | Đạt, Thiện |
| [SP-044](https://github.com/nigPeter2503/Social_Pilot/issues/46) · P0 · ngày 16 · 8–12h | Sau #151 và đường gửi tay an toàn, nối cấu hình FAQ có phiên bản, duyệt, quota theo ngày, worker và khóa dùng chung. | Mặc định tắt. Chỉ khen hoặc FAQ hợp lệ. Chặn toàn bộ ca cấm, hai lượt tranh quota cuối và tranh gửi tay. Tắt hoặc ngắt kênh dừng tác vụ. | Minh, Đạt |
| [SP-050](https://github.com/nigPeter2503/Social_Pilot/issues/52) · P1 · ngày 17 · 10–14h | Sau #152, #127 và SP-028, nối nguồn hai kỳ, gateway, lịch sử và UI báo cáo theo mẫu VI/EN. Có thể chuẩn bị phần hiển thị khi chờ đo. | Truy từng số về nguồn, nêu rõ giả thuyết, thiếu dữ liệu không suy diễn. Đọc lại báo cáo offline sau restart. | Đạt, Thiện |

Nghị kiểm vị trí gọi manualRefresh và scheduleDailyFollower từ app cùng SP-045/046 ngay ngày 1. Nếu thiếu, xử lý đường kích hoạt với owner trong phạm vi dữ liệu hiện có trước khi thử dashboard. Không lấy hai mẫu cách nhau vài giây thay cho hai kỳ tuần. Theo dõi tiến độ mỗi ngày vì F6 và F7 cùng phụ thuộc Nghị.

## Điểm bàn giao để tránh chờ nhau

| Hạn mục tiêu | Người giao → người nhận | Phần phải có trước khi làm tiếp |
|---|---|---|
| Đã giao 18/12/2026 | Minh → Nghị | Quyền đọc/gửi comment trên Facebook r1 và Instagram r2 cùng bằng chứng tại SP-042/SP-043. Bước tiếp theo là kiểm Inbox trên bản tích hợp. Quyền đọc số liệu và phạm vi dùng nguồn cho AI theo dõi riêng. |
| Khi có bản ứng viên | Minh và Thiện → Nghị | Backend HTTPS và callback đã kiểm, APK đúng endpoint, cùng SHA/hash và kết quả liên thông SP-052 để cập nhật SP-056. |
| Ngày 5 | Đạt → Thiện, Nghị | Model dùng được cho từng tác vụ, lỗi chuẩn hóa và ngân sách. Trong lúc chờ dùng dữ liệu mẫu có nhãn. |
| Ngày 6 | Minh → Đạt | Ghép phần lưu job 8→9 trước khi hoàn thiện worker. Đạt nhận lượt schema tiếp theo cho agent. Nếu chưa ghép, dời các mốc schema phụ thuộc. |
| Ngày 9 | Đạt → Thiện, Nghị | Kho agent đã có trên bản tích hợp. Thiện nhận lượt lưu alt text, Nghị chuẩn bị các bảng còn lại với Đạt. |
| Ngày 11 | Thiện → Minh, Nghị | Chuyển payload alt text cho Minh, giao màn soạn và hợp đồng sự kiện cho Nghị. Không gửi trực tiếp từ View. |
| Ngày 14 | Nghị → Thiện | Đọc và lưu mục tiêu qua repository, nguồn và trạng thái thiếu dữ liệu. Thiện kiểm cập nhật sau đồng bộ. |

Riêng phần triển khai trong 13 issue ước tính Minh 26–36 giờ, Đạt 25–38 giờ, Thiện 20–28 giờ và Nghị 48–70 giờ. Đây là thời gian còn lại cho các dòng trên, không cộng lại phần sửa PR đã nằm trong cùng issue. Nếu Nghị thiếu thời gian, ưu tiên chuyển việc chuẩn bị bộ dữ liệu và quay bằng chứng cho người đang rảnh. Nghị giữ API và công thức.

## Lịch review 15 PR trong kế hoạch

Snapshot GitHub lúc 21:58 ngày 17/12/2026 (UTC+7). Ngày trong bảng là lượt review mục tiêu. Cột reviewer ghi phân công theo kế hoạch. Cột approval và CI ghi lượt duyệt gắn với head và kết quả kiểm tra trên GitHub. Các PR #156, #158 và #159 đang lỗi lint Android. #141 đã có bản sửa xung đột. #157 đã có bản sửa và còn yêu cầu kiểm lại. Kiểm lại các thread cũ của #149, #150 và #152. Nếu phụ thuộc chưa vào main, kiểm phần độc lập trước và xác nhận lại sau khi ghép.

| PR · head | Ticket · tác giả | Ngày review | Reviewer theo phạm vi | Approval trên head · CI | Trọng tâm |
|---|---|---|---|---|---|
| [#127](https://github.com/nigPeter2503/Social_Pilot/pull/127) · 4e0b8d01 | [SP-046](https://github.com/nigPeter2503/Social_Pilot/issues/48) · Nghị | 1 | Đạt, Thiện | 1/2 (Đạt) · 4/4 đạt | Review production 0.1 và migration 7→8. Xem đầu vào Observed 0.2 ở bảng TV1. |
| [#149](https://github.com/nigPeter2503/Social_Pilot/pull/149) · bdd9ede3 | [SP-043](https://github.com/nigPeter2503/Social_Pilot/issues/45) · Nghị | 1 | Đạt, Thiện | 1/2 (Đạt) · 4/4 đạt | Kiểm evaluator và ngữ cảnh trên head mới. Quyền hiện hành và bằng chứng comment cha dùng khi nối gửi thật ở SP-043. |
| [#114](https://github.com/nigPeter2503/Social_Pilot/pull/114) · 8ece0386 | [SP-040](https://github.com/nigPeter2503/Social_Pilot/issues/42) · Thiện | 2 | Minh, Đạt | 1/2 (Đạt) · 4/4 đạt | Thử phục hồi ảnh hỏng và mất duyệt. Ghép trước #115 và #131. |
| [#158](https://github.com/nigPeter2503/Social_Pilot/pull/158) · 5915f0df · Nháp | [SP-033](https://github.com/nigPeter2503/Social_Pilot/issues/35), [SP-034](https://github.com/nigPeter2503/Social_Pilot/issues/36) · Đạt | 2 | SP-033 Minh, Thiện. SP-034 Thiện, Nghị | 2/2 (Nghị, Thiện) · Android lỗi | Đồng bộ #154/#155 và chạy lại CI. Minh kiểm SP-033, gồm store khác null trên bản thường. Thiện và Nghị kiểm SP-034. Approval hiện tại ghi riêng ở cột bên cạnh. |
| [#141](https://github.com/nigPeter2503/Social_Pilot/pull/141) · 650e44a7 · Nháp | [SP-032](https://github.com/nigPeter2503/Social_Pilot/issues/34) · Đạt | 3 | Thiện, Nghị | 0/2 · 4/4 đạt | Head đã xử lý xung đột. Xác nhận lại ca dùng chung ảnh khi ngắt kênh A và lấy duyệt trên head mới. |
| [#147](https://github.com/nigPeter2503/Social_Pilot/pull/147) · 22481635 | [SP-047](https://github.com/nigPeter2503/Social_Pilot/issues/49), [SP-049](https://github.com/nigPeter2503/Social_Pilot/issues/51) · Thiện | 3 | Đạt, Nghị | 1/2 (Đạt) · 4/4 đạt | Sau #127 và #114, giữ điều hướng lịch sử. Kiểm Room, khoảng trống và lọc sau xoay. |
| [#131](https://github.com/nigPeter2503/Social_Pilot/pull/131) · 35570ca7 | [SP-039](https://github.com/nigPeter2503/Social_Pilot/issues/41) · Thiện | 4 | Minh, Đạt | 1/2 (Đạt) · 4/4 đạt | Giữ khai báo cả hai Activity khi ghép với #114. Không coi alt text đã có. |
| [#151](https://github.com/nigPeter2503/Social_Pilot/pull/151) · 3a1002e7 | [SP-044](https://github.com/nigPeter2503/Social_Pilot/issues/46) · Nghị | 4 | Minh, Đạt | 1/2 (Đạt) · 4/4 đạt | Kiểm FAQ ứng viên, ca từ chối và hiệu chỉnh. FAQ thật, quota bền vững và bằng chứng gửi là đầu vào của phần tích hợp. |
| [#159](https://github.com/nigPeter2503/Social_Pilot/pull/159) · b92c47c1 · Nháp | [SP-031](https://github.com/nigPeter2503/Social_Pilot/issues/33), [SP-032](https://github.com/nigPeter2503/Social_Pilot/issues/34) · Đạt | 5 | Thiện, Nghị | 2/2 (Nghị, Thiện) · Android lỗi | Đồng bộ #154, chạy cùng #141, kiểm đúng caption, ảnh và version chưa duyệt. |
| [#150](https://github.com/nigPeter2503/Social_Pilot/pull/150) · be07c145 | [SP-048](https://github.com/nigPeter2503/Social_Pilot/issues/50) · Nghị | 5 | Đạt, Thiện | 0/2 · 4/4 đạt | Kiểm payload mục tiêu, mapper follower, delta ở biên kỳ và trạng thái thiếu nguồn. Runtime chờ đầu vào SP-046 và Room. |
| [#157](https://github.com/nigPeter2503/Social_Pilot/pull/157) · b1c78702 · Nháp | [SP-030](https://github.com/nigPeter2503/Social_Pilot/issues/32) · Đạt | 6 | Minh, Nghị | 0/2 · 4/4 đạt | Đạt đã sửa claimDispatch ở head mới. Minh kiểm lại ca hồi quy trước khi xử lý yêu cầu sửa. Nghị xác nhận luồng dự phòng. |
| [#115](https://github.com/nigPeter2503/Social_Pilot/pull/115) · e7d64558 | [SP-038](https://github.com/nigPeter2503/Social_Pilot/issues/40) · Thiện | 6 | Đạt, Nghị | 1/2 (Đạt) · 4/4 đạt | Sau #147, #114 và #131. Giữ nút gợi ý, lịch sử, dashboard Room và ba bộ resource. |
| [#152](https://github.com/nigPeter2503/Social_Pilot/pull/152) · 40698d65 | [SP-050](https://github.com/nigPeter2503/Social_Pilot/issues/52) · Nghị | 7 | Đạt, Thiện | 0/2 · 4/4 đạt | Kiểm manifest hai kỳ, payload báo cáo, thiếu nguồn và đảo thứ tự khi trùng ID khác metric. |
| [#153](https://github.com/nigPeter2503/Social_Pilot/pull/153) · b7fb84dd | [SP-056](https://github.com/nigPeter2503/Social_Pilot/issues/58) · Nghị | 7 | Minh, Thiện | 0/2 · 4/4 đạt | Kiểm 44 mã và hai Optional, đối chiếu nguồn, kịch bản video và phần còn chờ bản ứng viên. |
| [#156](https://github.com/nigPeter2503/Social_Pilot/pull/156) · e5aec79f · Nháp | [SP-057](https://github.com/nigPeter2503/Social_Pilot/issues/59) · Đạt | 8 | Minh, Nghị | 2/2 (Minh, Nghị) · Android lỗi | Đồng bộ #154, chạy lại CI và đối chiếu #153. Không gộp kết quả khác SHA. |

## Thứ tự tích hợp và kiểm tra

1. Đạt điều phối Room. Sau #127, giữ lượt 8→9 cho SP-026 theo [quyết định trên issue 28](https://github.com/nigPeter2503/Social_Pilot/issues/28#issuecomment-7579504571). Sau đó ưu tiên kho agent chung SP-033/034, alt text SP-039, nháp và khóa dùng chung SP-043/044, mục tiêu SP-048 và báo cáo SP-050 nếu cần đổi schema. Chốt từng lượt trước khi ghi version. Mỗi owner tự kiểm nâng cấp giữ dữ liệu, không dùng migration phá hủy.

2. Mỗi PR về main phải qua hai người khác tác giả, xử lý nhận xét bắt buộc, hết xung đột, checks đạt rồi squash merge. Giữ phạm vi PR hiện hữu. Mọi thay đổi tiếp nối phải truy vết về issue đang có. Review xong phần lõi chưa đủ đóng ticket còn thiếu đường sử dụng.

3. Android chạy từ android bằng `.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug`. Backend từ backend bằng `.\gradlew.bat test bootJar`. Kiểm cả hai khi đổi hợp đồng chung. Chạy UI, worker, hủy và migration trên thiết bị. Với PR tài liệu kiểm đường dẫn và `git diff --check`.

4. Minh điều phối SP-052, giao SHA, hash JAR, endpoint HTTPS và kết quả callback. Thiện giao SHA, hash APK, chữ ký và kết quả cài đặt. Cùng brief đi qua AI → sửa → duyệt → offline → đăng → inbox → trả lời → số liệu. Dùng tài khoản và ngân sách được phép. Mỗi owner kiểm VI/EN, trạng thái lỗi, thiếu quyền, offline và xác nhận kết quả phần mình. Nghị tổng hợp ma trận theo SP-056.

## Nghiệm thu trên cùng bản ứng viên

Đây là kế hoạch kiểm, chưa phải kết quả đạt. Minh chủ trì 9 mã, Đạt 12, Thiện 14, Nghị 9. Thiện xác nhận dashboard và mục tiêu cùng số liệu do Nghị đối chiếu. Ticket đã đóng trong bảng là nguồn tham chiếu. F3.N2 và F6.N1 là Optional, ngoài 44 mã.

| Mã · yêu cầu | Chủ trì | Ticket đối chiếu | Tiêu chí từ proposal |
|---|---|---|---|
| F1.B1 · Kết nối ít nhất hai kênh | Minh | [SP-022](https://github.com/nigPeter2503/Social_Pilot/issues/24), [SP-065](https://github.com/nigPeter2503/Social_Pilot/issues/90) | OAuth thật với Facebook Page và Instagram Professional; nhận đúng Page ID và Instagram user ID liên kết, hiển thị hai đích đăng riêng. Hai tài khoản cùng nền tảng không thay hai nền tảng đã chọn. |
| F1.B2 · Màn hình Kênh của tôi | Minh | [SP-023](https://github.com/nigPeter2503/Social_Pilot/issues/25) | Hiển thị trạng thái, tài khoản/Page và khả năng đăng, đọc/trả lời comment, mention, số liệu; đối chiếu quyền thực tế cho từng kênh. |
| F1.B3 · OAuth và vòng đời token | Minh | [SP-022](https://github.com/nigPeter2503/Social_Pilot/issues/24) | Mở trình duyệt hệ thống; thử refresh, hết hạn và thu hồi token. Refresh thành công khi được cấp quyền; thiếu cơ chế refresh phải ghi bị chặn/đạt một phần. |
| F1.B4 · Ngắt kết nối và xóa dữ liệu | Minh | [SP-024](https://github.com/nigPeter2503/Social_Pilot/issues/26), [SP-070](https://github.com/nigPeter2503/Social_Pilot/issues/137) | Ngắt một kênh rồi mở lại app: token, dữ liệu và job liên quan không còn; kênh khác và bản nháp dùng chung vẫn đúng; kết quả về muộn không khôi phục dữ liệu. |
| F2.B1 · Orchestrator và sub-agent | Đạt | [SP-031](https://github.com/nigPeter2503/Social_Pilot/issues/33) | Một topic tạo brief chung và khởi chạy song song hai nhánh riêng; log chứng minh thời gian thực thi chồng lấp. |
| F2.B2 · Đủ các bước của từng nhánh | Đạt | [SP-031](https://github.com/nigPeter2503/Social_Pilot/issues/33) | Mỗi kênh có dàn ý, bản nháp, kết quả tự rà, mô tả ảnh, ảnh và gói kết quả; lỗi ghi đúng bước. |
| F2.B3 · Sinh ảnh riêng và template | Đạt | [SP-032](https://github.com/nigPeter2503/Social_Pilot/issues/34) | Mỗi kênh có cấu hình kích thước/phong cách; thử cả API sinh ảnh và trường hợp không có API để xác nhận template hoạt động. |
| F2.B4 · Tiến độ và stream | Đạt | [SP-033](https://github.com/nigPeter2503/Social_Pilot/issues/35) | Stream xuất hiện trước khi hoàn tất; tích lũy đủ nội dung đúng thứ tự. Xoay màn hình/đổi Fragment không tạo lệnh mới; process bị kết thúc khôi phục checkpoint và báo gián đoạn. |
| F2.B5 · Hủy và cô lập lỗi | Đạt | [SP-033](https://github.com/nigPeter2503/Social_Pilot/issues/35) | Hủy giữa chừng phải hủy Future và HTTP Call, bỏ qua callback muộn; chạy lại riêng nhánh lỗi. Nhánh còn lại và kết quả đã lưu không mất; không ghi đè sau hủy. |
| F2.B6 · Nhật ký agent | Đạt | [SP-034](https://github.com/nigPeter2503/Social_Pilot/issues/36) | Xem prompt, kết quả, token và chi phí theo từng bước/kênh; phân biệt số liệu thiếu với 0; không xuất hiện key hoặc token bí mật. |
| F3.B1 · Topic và brief | Thiện | [SP-035](https://github.com/nigPeter2503/Social_Pilot/issues/37) | Nhập và lưu topic, mục tiêu, đối tượng, giọng văn, VI/EN và kênh đích; dữ liệu đúng được chuyển vào brief chung. |
| F3.N1 · Nhập URL có trích nguồn | Thiện | [SP-037](https://github.com/nigPeter2503/Social_Pilot/issues/39) | URL công khai tạo bài chia sẻ kèm nguồn; URL lỗi/bị chặn có thông báo và nhập tay, không bịa nội dung nguồn. |
| F3.N3 · Share extension | Thiện | [SP-037](https://github.com/nigPeter2503/Social_Pilot/issues/39) | Chia sẻ link từ app khác qua ACTION_SEND mở đúng form với URL; luồng hủy không tạo bài hoặc tự đăng. |
| F3.N4 · Gợi ý topic | Thiện | [SP-038](https://github.com/nigPeter2503/Social_Pilot/issues/40), [SP-046](https://github.com/nigPeter2503/Social_Pilot/issues/48) | Có gợi ý từ bài hiệu quả và từ nguồn xu hướng RSS/Atom đã chọn, kèm nguồn/lý do; thiếu dữ liệu có trạng thái rõ. |
| F4.B1 · Duyệt trước khi đăng | Thiện | [SP-036](https://github.com/nigPeter2503/Social_Pilot/issues/38), [SP-026](https://github.com/nigPeter2503/Social_Pilot/issues/28) | Bài chưa duyệt không vào hàng đợi; sửa nội dung/ảnh sau duyệt làm mất hiệu lực duyệt. Kiểm tra cả luồng online và offline. |
| F4.B2 · Preview sửa tay và giới hạn | Thiện | [SP-036](https://github.com/nigPeter2503/Social_Pilot/issues/38) | Preview riêng hai kênh, sửa tay, đếm ký tự; thử dưới/đúng/vượt giới hạn đã kiểm chứng. Vượt giới hạn không được gửi. |
| F4.B3 · Viết lại đoạn và sinh lại ảnh | Thiện | [SP-039](https://github.com/nigPeter2503/Social_Pilot/issues/41) | Chọn một đoạn để viết lại, giữ phần còn lại; sinh lại ảnh theo đúng kênh và yêu cầu duyệt lại bản thay đổi. |
| F4.N1 · Lịch sử phiên bản | Thiện | [SP-040](https://github.com/nigPeter2503/Social_Pilot/issues/42) | Xem và khôi phục phiên bản; không mất phiên bản cũ và không kế thừa nhầm trạng thái duyệt. |
| F4.N2 · Ba phương án mở đầu | Thiện | [SP-039](https://github.com/nigPeter2503/Social_Pilot/issues/41) | Sinh đủ 3 hook; chọn một hook chỉ thay phần mở đầu và giữ phần thân. |
| F4.N3 · Alt text | Thiện | [SP-039](https://github.com/nigPeter2503/Social_Pilot/issues/41), [SP-025](https://github.com/nigPeter2503/Social_Pilot/issues/27) | Tạo, sửa và lưu alt text; gửi cùng ảnh nếu API hỗ trợ, báo rõ nếu không thể truyền lên kênh. |
| F5.B1 · Đăng đa kênh và trạng thái | Minh | [SP-025](https://github.com/nigPeter2503/Social_Pilot/issues/27) | Đăng lên hai kênh với trạng thái độc lập: nháp, chờ, đang đăng, đã đăng/lỗi/đã bàn giao. Một kênh lỗi không đổi kết quả kênh kia. |
| F5.B2 · Hàng đợi offline | Minh | [SP-026](https://github.com/nigPeter2503/Social_Pilot/issues/28), [SP-071](https://github.com/nigPeter2503/Social_Pilot/issues/144) | Mất mạng vẫn xếp hàng bài đã duyệt; đóng/mở app không mất job; có mạng và đủ điều kiện hệ điều hành thì tiếp tục. |
| F5.B3 · Không đăng trùng | Minh | [SP-026](https://github.com/nigPeter2503/Social_Pilot/issues/28), [SP-071](https://github.com/nigPeter2503/Social_Pilot/issues/144) | Thử bấm hai lần, retry, khởi động lại và mất phản hồi sau khi server nhận. Kiểm tra bài thực tế; kết quả chưa rõ phải dừng đối soát, không đăng lại mù quáng. |
| F5.B4 · Retry và báo lỗi | Minh | [SP-026](https://github.com/nigPeter2503/Social_Pilot/issues/28), [SP-071](https://github.com/nigPeter2503/Social_Pilot/issues/144) | Lỗi mạng/429 có backoff và giới hạn thử; lỗi quyền/nội dung hiện lý do và bước xử lý. Không retry tự động khi chưa rõ kết quả đăng. |
| F5.B5 · Link bài gốc | Minh | [SP-025](https://github.com/nigPeter2503/Social_Pilot/issues/27) | Sau API thành công lưu mã bài và URL đúng từng kênh; mở đúng bài gốc. Đã bàn giao không được tự gán link/thành công giả. |
| F6.B1 · Inbox hợp nhất | Nghị | [SP-041](https://github.com/nigPeter2503/Social_Pilot/issues/43), [SP-042](https://github.com/nigPeter2503/Social_Pilot/issues/44) | Comment thật của hai kênh hiển thị cùng hộp thư; lọc đúng theo kênh, bài và trạng thái xử lý. |
| F6.B2 · Đồng bộ comment | Nghị | [SP-041](https://github.com/nigPeter2503/Social_Pilot/issues/43), [SP-042](https://github.com/nigPeter2503/Social_Pilot/issues/44) | Kéo làm mới và job nền cập nhật comment, xử lý phân trang; đồng bộ lặp không nhân bản; hiển thị lần cập nhật gần nhất. |
| F6.B3 · Phân loại AI | Nghị | [SP-043](https://github.com/nigPeter2503/Social_Pilot/issues/45) | Bộ kiểm thử có đủ câu hỏi, khen, góp ý, tiêu cực và spam; lưu nhãn từng mẫu, số sai và ma trận nhầm lẫn để đánh giá. |
| F6.B4 · Soạn sửa và gửi trả lời | Nghị | [SP-043](https://github.com/nigPeter2503/Social_Pilot/issues/45) | AI dựa trên bài và giọng văn; người dùng sửa rồi gửi. Câu gửi xuất hiện đúng comment trên nền tảng; thử lại không gửi lặp. |
| F6.B5 · Tự trả lời giới hạn | Nghị | [SP-044](https://github.com/nigPeter2503/Social_Pilot/issues/46) | Mặc định tắt; chỉ khen/FAQ đã xác nhận được gửi. Toàn bộ ca tiêu cực, thông tin cá nhân, không chắc chắn và quá hạn mức trong bộ thử đều phải bị chặn. |
| F7.B1 · Số liệu từng bài | Nghị | [SP-045](https://github.com/nigPeter2503/Social_Pilot/issues/47), [SP-046](https://github.com/nigPeter2503/Social_Pilot/issues/48), [SP-047](https://github.com/nigPeter2503/Social_Pilot/issues/49) | Đối chiếu thích/reaction, comment, chia sẻ, impression nếu có và công thức tương tác. Thiếu quyền/dữ liệu hoặc mẫu số 0 không hiển thị thành 0%. |
| F7.B2 · Snapshot và đường tăng trưởng | Nghị | [SP-045](https://github.com/nigPeter2503/Social_Pilot/issues/47), [SP-047](https://github.com/nigPeter2503/Social_Pilot/issues/49) | Lưu ít nhất hai thời điểm thực tế cho bài/kênh; biểu đồ đúng thời điểm và giá trị, giữ khoảng trống khi bỏ lỡ lịch. |
| F7.B3 · Dashboard | Thiện | [SP-046](https://github.com/nigPeter2503/Social_Pilot/issues/48), [SP-047](https://github.com/nigPeter2503/Social_Pilot/issues/49) | Có follower theo thời gian, tương tác theo tuần, top bài và so sánh kênh. Đối chiếu bằng dữ liệu có cùng định nghĩa; đối chiếu tổng follower với nguồn của từng kênh. |
| F7.N1 · Phân tích theo nhóm | Nghị | [SP-046](https://github.com/nigPeter2503/Social_Pilot/issues/48), [SP-049](https://github.com/nigPeter2503/Social_Pilot/issues/51) | Phân nhóm theo chủ đề, định dạng và giờ đăng; số liệu tổng hợp khớp dữ liệu gốc và múi giờ cấu hình. |
| F7.N2 · Báo cáo tuần AI | Nghị | [SP-050](https://github.com/nigPeter2503/Social_Pilot/issues/52) | Nêu biến động và đề xuất dựa trên snapshot; số liệu khớp nguồn, nguyên nhân chưa chứng minh được ghi là giả thuyết; thiếu dữ liệu không bịa kết luận. |
| F7.N3 · Mục tiêu tăng trưởng | Thiện | [SP-048](https://github.com/nigPeter2503/Social_Pilot/issues/50), [SP-049](https://github.com/nigPeter2503/Social_Pilot/issues/51) | Lưu chỉ số, mức đích và hạn đạt; tiến độ tính từ dữ liệu thực, cập nhật sau đồng bộ và xử lý trường hợp chưa có số liệu. |
| F8.B1 · Ít nhất hai nhà cung cấp | Đạt | [SP-013](https://github.com/nigPeter2503/Social_Pilot/issues/15), [SP-028](https://github.com/nigPeter2503/Social_Pilot/issues/30) | Key hợp lệ của OpenAI và Gemini đều thực hiện được một tác vụ văn bản; đổi provider không mất bản nháp hoặc usage đã ghi. |
| F8.B2 · Kiểm tra và bảo vệ key | Đạt | [SP-027](https://github.com/nigPeter2503/Social_Pilot/issues/29) | Thử key đúng/sai, bị thu hồi và lỗi mạng; key được che, mã hóa, xóa được và không nằm trong backup/log. Kiểm tra network: chỉ gửi tới provider tương ứng, không qua backend nhóm. |
| F8.B3 · Chọn model theo tác vụ | Đạt | [SP-028](https://github.com/nigPeter2503/Social_Pilot/issues/30), [SP-032](https://github.com/nigPeter2503/Social_Pilot/issues/34) | Chọn và lưu model cho viết bài, phân loại comment, sinh ảnh; model không có khả năng phù hợp bị chặn; thiếu API ảnh dùng template. |
| F8.B4 · Token và chi phí | Đạt | [SP-028](https://github.com/nigPeter2503/Social_Pilot/issues/30), [SP-029](https://github.com/nigPeter2503/Social_Pilot/issues/31) | Usage từng lệnh tổng hợp đúng theo ngày/tháng và provider; ảnh ghi chi phí riêng nếu không có token. Số ước tính có nhãn và không biến usage thiếu thành 0. |
| F8.N1 · Trần ngân sách và dừng agent | Đạt | [SP-029](https://github.com/nigPeter2503/Social_Pilot/issues/31) | Thử trần ngày/tháng với hai nhánh song song và retry: giữ trước ngân sách, không mở lệnh mới khi hết; dừng nhánh, lưu kết quả một phần và thử hủy lệnh đang chạy nếu hỗ trợ. |
| F8.N2 · Provider dự phòng | Đạt | [SP-030](https://github.com/nigPeter2503/Social_Pilot/issues/32) | Gây lỗi khả dụng ở provider chính: dùng provider phụ có key/model phù hợp và còn ngân sách; ghi log, cộng chi phí chung, không tạo kết quả/ảnh trùng. |
| F9.B1 · Giao diện VI và EN | Thiện | [SP-051](https://github.com/nigPeter2503/Social_Pilot/issues/53), [SP-052](https://github.com/nigPeter2503/Social_Pilot/issues/54) | Đổi ngôn ngữ trên toàn bộ luồng chính, trạng thái lỗi và thông báo; kiểm tra chuỗi thiếu và bố cục. |
| F9.B2 · Dùng offline | Thiện | [SP-051](https://github.com/nigPeter2503/Social_Pilot/issues/53), [SP-052](https://github.com/nigPeter2503/Social_Pilot/issues/54) | Sau đồng bộ, bật chế độ máy bay và khởi động lại: vẫn xem bản nháp, comment, số liệu đã lưu; nhận biết dữ liệu cũ và chức năng cần mạng. |

## Bàn giao

Ghi mã F, người xác nhận, ngày, SHA, thiết bị, bước thử, kỳ vọng, thực tế, nguồn và link đã che bí mật. Ghi rõ phần bị chặn cùng người cần xử lý và mốc kiểm lại. Nghị tổng hợp SP-056, cập nhật video. Đạt chốt báo cáo đóng góp SP-057. Thiện kiểm cài sạch, nâng cấp và đóng gói SP-058. Minh chạy demo SP-059 khi đủ 44/44 và tám nhóm sản phẩm theo mục 5.4.

Trong thời gian chờ, Minh đối chiếu SP-021/054/055 và biên bản sẵn có. Thiện chốt phạm vi SP-068, Minh tận dụng danh mục #136 đã đóng chưa merge cho SP-069. Nghị xác nhận bàn giao SP-066 để đóng theo phạm vi khảo sát. Chỉ rà đóng SP-002–008 sau khi kiểm đầu ra con và Project.
