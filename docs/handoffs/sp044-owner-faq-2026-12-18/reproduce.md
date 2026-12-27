# Tái chạy kiểm tra policy offline

Dùng JDK21, Gson2.10.1 runtime có trong Gradle cache. Compile AutoReplyPolicy.java từ sourceBaseSha trong receipt cùng OwnerFaqPolicyCheck.java: `javac -encoding UTF-8 -cp <gson.jar> -d <classes> android/app/src/main/java/com/socialpilot/app/domain/autoreply/AutoReplyPolicy.java docs/handoffs/sp044-owner-faq-2026-12-18/OwnerFaqPolicyCheck.java`. Chạy `java -cp <classes>;<gson.jar> OwnerFaqPolicyCheck docs/handoffs/sp044-owner-faq-2026-12-18/owner-faq-draft.json` trên Windows (đặt classpath trong dấu ngoặc kép; Unix dùng dấu hai chấm). Expected:132checks,12FAQanswers,0realApprovedFAQ/dispatch/modelcalls.

Fixture cấp synthetic config/flags cho pure policy để kiểm exacttext/gates; không có NLP matcher hay model evaluation và không đăng ký fixture vào production. Nội dung ownerdraft vẫn PENDING_OWNER_REVIEW.
