# Đã nhận quy ước giọng trả lời

[Quyết định nguyên văn](approval.json), [policy](policy.json), [binding đã chuẩn bị](binding-ready.json). Version `socialpilot-demo-reply-tone-v1`, policySha256 `e6c44a63476675aa4c32a304a51cb12070d6b64aa43a4f4ba05621a7aee381b3`. Sourcebase `b02bcac508536bd7c6fe75bcd4dce82dbd0d3059`.

ToneVersion/toneByLanguage đã có thể điền vào Stamps khi currentFacts/source/content và commentlanguage có attestation. Không giả source/contentversion từ hashcache/timestamp; ngôn ngữ chưa xác định chuyển humanreview, không mặc địnhVI. Existing context key chứa toneVersion/tone/language để loại response/approval cũ khi config thay đổi. Promptcontract kiểm được offline, không chứng minh model tuân thủ giọng khi chưa chạy evaluation.

Nhờ Minh/Đạt trả đúng receipt kỹ thuật còn thiếu theo binding-ready; không xin lại ownerpolicy. Source/schema/defaultregistry/transport không đổi, runtime vẫnunavailable/OFF cho đến khi đủ prerequisites.
