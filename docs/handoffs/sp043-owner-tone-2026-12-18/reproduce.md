# Tái chạy prompt/context contract

JDK21 vàGson2.10.1 runtime. Compile existing `android/app/src/main/java/com/socialpilot/app/domain/commentai/CommentContext.java`, `CommentResponse.java` cùng `ApprovedTonePromptCheck.java` vào classes tạm. Chạy `java -cp "<classes>;<gson.jar>" ApprovedTonePromptCheck docs/handoffs/sp043-owner-tone-2026-12-18/policy.json` (Unix dùng dấu hai chấm). Expected17checks,0modelcall/dispatch.

VI/EN policy được đưa đúng vào prompt; correctresponse parse được, responsekháclang hoặccontextkeycũ bị từ chối; toneVersionđổi làmkeyđổi; unknownlanguage/emptytone bị chặn. Không chạy language detector/model hay claim nội dung gợi ý đã tuân thủ policy.
