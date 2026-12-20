Minh ơi, mình **APPROVE** phần mã của head `75dd4833d2d3dc6e5892f7aebbaa32fc0610fe9f`. Không thấy lỗi chặn trong phạm vi xin quyền reply Facebook, cấu hình và Dockerfile.

Cờ reply mặc định tắt; khi bật chỉ thêm `pages_manage_engagement` và prerequisite `pages_read_user_content` cho Facebook. Bật đồng thời read/reply không lặp scope; Instagram vẫn đi theo cờ đọc riêng. Đã đối chiếu điểm gọi từ OAuth session và property môi trường. [Scope builder](https://github.com/nigPeter2503/Social_Pilot/blob/75dd4833d2d3dc6e5892f7aebbaa32fc0610fe9f/backend/src/main/java/com/socialpilot/oauth/facebook/FacebookOAuthUrlBuilder.java#L14) · [Cấu hình](https://github.com/nigPeter2503/Social_Pilot/blob/75dd4833d2d3dc6e5892f7aebbaa32fc0610fe9f/backend/src/main/resources/application.properties#L9).

**Kiểm chứng:** tự chạy toàn bộ backend `test bootJar`: 54/54 PASS, 0 lỗi/bỏ qua; Gradle 9.3/JDK25 với `--release 21`. CI push/PR được đối chiếu theo head trước khi gửi review. Dockerfile đã rà tĩnh đường COPY/wrapper/JAR; chưa build image Docker hay chạy lại OAuth callback/grant thật từ lượt review này.

Ca QA gửi reply trên #149 vẫn cần current capability/revision/ROOT ownership cả Facebook và Instagram trên đúng APK tích hợp. Scope Samsung đã nhận; approval tối đa một reply/kênh và exact text giữ nguyên. Review này không thay thế biên nhận deploy/OAuth hoặc nghiệm thu live.
