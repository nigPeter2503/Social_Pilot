# SP-037 — URL và Sharesheet

Android `ACTION_SEND` + `text/plain` tìm URL http/https trong văn bản được chia sẻ và đưa vào ô nguồn của brief. Link nội bộ, link có userinfo, URL sai và MIME khác không được nhập. Nếu form đang có nguồn, người dùng phải xác nhận trước khi thay. Mở form, hủy, hoặc quay lại không tự lưu brief hay gửi nội dung. Khi Activity được tái tạo, nguồn đang nhập được giữ; intent cũ không được xử lý lại.

URL `http` vẫn có thể làm nguồn ghi tay; cấu hình Android hiện chặn cleartext nên bước đọc metadata của các URL này có thể thất bại. Dùng `https` để đọc tự động.

Nút **Đọc thông tin bài công khai** là thao tác chủ động. Repository chỉ tải HTML tối đa 128 KiB, giới hạn 10 giây, tối đa ba redirect; DNS và redirect không được trỏ đến địa chỉ nội bộ. Nó đọc `title` và `description` công khai, không lấy toàn bộ bài, không đi qua login/paywall. HTTP 401/403/402, giới hạn tần suất, trang không phải HTML và lỗi mạng có lý do riêng; URL vẫn nằm trong form để nhập tay. Sau redirect, nguồn dùng URL cuối đã truy cập. Tiêu đề/mô tả chỉ gợi ý vào topic khi ô này còn trống; người dùng phải kiểm tra và tự lưu. Nguồn URL lưu dưới `Brief.Source(URL, url)` như dữ liệu, không tự chạy AI, duyệt, enqueue hay publish.

Khi không có kết nối mạng đã xác thực, nút đọc link báo lỗi ngay và không tạo request; nguồn và brief vẫn nhập/lưu local được.

Kiểm chứng với MockWebServer: chuyển hướng, metadata, login, HTML không có metadata và chặn URL nội bộ. UI instrumentation: Sharesheet điền nguồn và giữ qua tái tạo Activity. Build/JVM/lint và emulator được ghi trên PR. Chưa thử link có login/paywall thực tế, nhiều kiểu charset hoặc mọi site công khai; không tuyên bố trích toàn văn hay vượt hạn chế nguồn.

Ngày 26/11/2026: đồng bộ SP-035 với ChannelRepository SP-022; giữ cả import URL và picker kênh trong MainActivity/MainViewModel. Android assemble/unit/lint/APK test đạt; 4/4 ca Sharesheet và brief trên AVD API 36 đạt. Bằng chứng site thật còn thiếu như giới hạn phía trên.

Ngày 27/11/2026: sau khi đồng bộ `main` và bản sửa review SP-035, thêm ca thiết bị đi từ `ACTION_SEND` chứa URL công khai tới `brief_sources` đã lưu, so đúng loại `URL` và nguyên link; ca đóng form chưa lưu xác nhận không có brief. `SharedUrlInstrumentedTest` đạt 5/5 trên AVD API 36. Bằng chứng chia sẻ từ ứng dụng khác và site login/paywall thật vẫn cần ghi nhận riêng.

Ngày 11/12/2026: đồng bộ main `b5dc95f` (redesign #129), giữ form/điều hướng/AI mới và mở phần nguồn khi nhận Sharesheet. Sửa hai P2: giữ ngoặc cân bằng trong URL Wikipedia và parse HTML từ bytes đã giới hạn, ưu tiên charset HTTP, đọc meta/BOM khi thiếu charset. Unit hồi quy URL và ba kiểu charset đạt; assembleDebug/unit/lint/APK test đạt, API36 Sharesheet + brief 8/8 đạt. Chưa có clip chia sẻ từ app ngoài hoặc thử login/paywall thật trong lượt này; không coi fixture là nghiệm thu hai mục đó.

Bổ sung nghiệm thu 11/12: [video và packet external Sharesheet](evidence/sp-037/README.md). APK kiểm thử riêng → Android chooser → SocialPilot, lưu nguyên URL Wikipedia, hủy không tạo brief/job và trang GitHub login thật vẫn cho nhập tay/lưu nguồn: 3/3 đạt. Không phải clip Chrome và chưa thử trang 402 thật/thiết bị vật lý. Helper chỉ ở androidTest; không thêm màn thử vào app chính. Hai gate bằng chứng external app và trang hạn chế truy cập trước đây đã có packet để reviewer đối chiếu.
