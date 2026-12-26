# Đã nhận quyền dùng dữ liệu demo cho báo cáo/AI

[Quyết định nguyên văn](approval.json), [policy](policy.json), [binding đã chuẩn bị](binding-ready.json). Version `demo-fb-ig-report-ai-consent-v1`, policySha256 `32af8ffae309d451e80821a7890e49e32f03109336e101e2c15abeb088741389`. Sourcebase `fee515dd02016887e8225f634b5161bb86168b00`.

Owner đồng ý demoFB/IG data cho report/AI, lưu đến disconnect thì xóa. Đây là consent nội dung/mục đích/retention; chưa thay current grant/provider restrictions, chưa cung cấp datasetP1/P2/coverage, không chọn model hoặc cấp budget. Candidate deleteRetired mapping đã có, chưa phải production disconnect lifecycle đã nối. MarkerTTL không được dùng giữ coveredcontent sau disconnect; nếu thiếu history sau xóa phải giữ autoOFF/UNKNOWN, không coi là chưa từng gửi.

Nhờ Minh/Đạt trả đúng receipt kỹ thuật còn thiếu theo binding-ready; không xin lại ownerpolicy. Source/schema/defaultregistry/transport không đổi, runtime vẫnunavailable/OFF cho đến khi đủ prerequisites.
