# Tái chạy registry đã duyệt qua pure policy

Dùng JDK21 và Gson2.10.1 runtime. Compile `AutoReplyPolicy.java` cùng `ApprovedFaqPolicyCheck.java` vào thư mục classes tạm. Chạy `java -cp "<classes>;<gson.jar>" ApprovedFaqPolicyCheck docs/handoffs/sp044-owner-faq-2026-12-18/approved-content.json docs/handoffs/sp044-owner-faq-2026-12-18/owner-faq-draft.json` (Unix dùng dấu hai chấm trong classpath).

Expected132checks,12exactanswers,0runtimeRegisteredFAQ/dispatch/modelcalls. Candidatefile được giữ nguyênPENDING như snapshot trước phê duyệt; bản ownerapproval/registry riêng là trạng thái mới. Các denycase/inputflags là test bằng tay, không phải NLP/modelprediction hoặc ownergoldadjudication.
