# SP-035/SP-037 — current main integration

Tôi ghép main `a026f683` tại executable/test source `5bc2ff22aaf704c7668c53a7f772abffb174064f`. Không có conflict; giữ new-save paging fix `f9564aae`, URL prefix/title handling và toàn bộ Inbox/OAuth delta từ main.

[Wrapper log](build.txt): app/testAPK, 1.148 JVM (0 fail/error/skip) và lint PASS. [API23 device log](device-api23.txt): 7 PASS, 0 fail/skip, gồm paging2/history2/migration3. New-save quay về trang đầu; assignment vẫn giữ trang, 300 rows có thể tới brief cũ và chỉ render 20 card. Receipt API36 trước đó giữ đúng source f9564aae; không cộng các selection.

[APK hashes](apk-hashes.json), package com.socialpilot.app.qa.thienbrief. Synthetic fixture, không gọi AI/Meta hay nhận là common RC. Log lịch sử giữ nguyên bytes; source/Markdown whitespace kiểm riêng.
