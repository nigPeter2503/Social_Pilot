# SP-038 — Gợi ý topic từ RSS/Atom

Đây là phần feed công khai của SP-038. Người dùng nhập URL RSS/Atom, bấm đọc và chọn một mục để điền **topic** cùng URL nguồn vào form brief. Chuyển gợi ý không tự lưu brief, gọi AI hoặc đăng bài. Bài trong feed chỉ được ghi là nguồn RSS/Atom; ứng dụng không suy ra xu hướng toàn mạng hay hiệu quả của bài từ một mục feed.

`FeedSuggestionRepository` giới hạn 512 KiB, 10 giây và ba redirect, kiểm URL nguồn và URL bài công khai, chặn DNS nội bộ, chỉ nhận XML feed. RSS 2.0 và Atom được đọc tối đa 20 mục, loại mục không có title/link công khai và lặp URL. Mỗi mục giữ feed URL, URL bài, thời điểm xuất bản nếu parse được và thời điểm lấy về. Màn hình định dạng giờ theo locale/múi giờ thiết bị. Cache một feed gần nhất trong SharedPreferences để xem khi offline; refresh thành công thay snapshot nên đọc lại cùng mục không nhân đôi. Lỗi refresh giữ cache cũ.

Ngày 30/11/2026: Android assembleDebug, unit test và lint đạt. `FeedSuggestionRepositoryTest` kiểm RSS, Atom, thời gian, nguồn, lặp, redirect về địa chỉ nội bộ, MIME sai và feed rỗng. `FeedSuggestionDeviceTest` trên AVD API 36 dùng cache từ feed fixture, chọn mục và xác nhận form nhận đúng topic/URL nhưng Room chưa tạo brief.

Phần còn thiếu để đóng SP-038: chưa chọn feed production và chưa có gợi ý từ bài hiệu quả của SP-046 với post ID, kỳ quan sát và tiêu chí. PR #89 của SP-046 vẫn chưa bàn giao repository Room production trên bản tích hợp. Chưa có ca feed thật và restart tiến trình offline trên thiết bị thật. Khi chọn feed, cần kiểm quyền truy cập, URL nguồn và dữ liệu sau hai lượt refresh trước khi coi đó là bằng chứng nghiệm thu.
