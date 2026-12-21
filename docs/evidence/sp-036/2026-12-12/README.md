# SP-036 — đối chiếu preview và profile đăng ảnh

Thiện kiểm ngày 12/12/2026, source `6304b7a`, main nền `45cb2f9`, AVD API36. Fixture JPEG/PNG sao chép nguyên bytes từ bàn giao Minh tại #142 `fbfb9b6`; không có lệnh gọi Meta/provider thật.

Build app/APK test, 785 JVM tests và lint đạt. [VI: 23/23](api36-vi.txt) gồm 6 ca profile, 11 editor và 6 persistence. [EN: 6/6 profile](api36-en.txt) đạt; locale máy ảo đã trả về giá trị trước khi thử.

| Fixture | MIME thực | Bytes | Kích thước | SHA-256 |
| --- | --- | ---: | --- | --- |
| JPEG | image/jpeg | 5.050 | 512 × 512 | af29d1b6271ce443646b47ca9bb00894c3c19dc992def9d8fe65d325d2e2aa6a |
| PNG | image/png | 3.156 | 512 × 512 | f0bf94e598b8941b9461ed8438aae8709932cde903f6c5573ee660cf1a23a15f |

Caption fixture giữ đúng hai dòng `Ảnh đã duyệt 📸` và `Dòng 2 & dấu +`. Log ghi approvedVersionId, briefId và channelId của mỗi lần chạy; fixture được dọn sau kiểm thử. Hash tính từ cùng mảng bytes được giải mã thành preview. [JPEG VI](preview-jpeg-vi.png), [PNG VI](preview-png-vi.png), [JPEG EN](preview-jpeg-en.png), [PNG EN](preview-png-en.png).

Bộ test JVM kiểm 1/2.199/2.200/2.201 code point, emoji, dấu tổ hợp, khoảng trắng theo từng kênh; biên byte FB 10.000.000 và IG 8.000.000; biên rộng 320–1.440, tỷ lệ 4:5–1,91:1. Các biên dung lượng/hình học là kiểm policy thuần; không gắn nhãn thành request ảnh thật ở mọi biên. Device kiểm draft quá dài được lưu nhưng không duyệt/gửi, Facebook giữ khoảng trắng, Instagram preview/lưu sau trim, hai fixture hợp lệ duyệt đúng version và ảnh đổi bytes trong dialog không được duyệt.

Phạm vi: guard editor và đối chiếu preview. Caption rỗng vẫn không tạo ContentVersion rỗng theo contract hiện hành; bản nhập chưa lưu không tự mất khi điều hướng. Profile IG ở đây cho ảnh private đã có, không thay kiểm JPEG HTTPS trong form URL. Chưa nghiệm thu URL bất biến/bytes ở dispatch, request mock đầy đủ mọi biên, Meta/permalink thật, thiết bị vật lý hoặc toàn bộ màn hình nhỏ. Publisher phải lặp lại guard/approval theo contract; UI không thay kiểm tra dispatch. Không đổi Room/schema/capability và không đánh F4.B2 hoàn tất từ fixture.
