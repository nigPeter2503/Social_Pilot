Task **SP-046**, Refs #48 · Owner **Tô Lãng Nghị (TV4)**. Draft tiếp nối, chưa nghiệm thu toàn ticket.

Candidate sửa hai P2: durable UUID thiếu/hỏng plan không được thay latest; background mixed job được chiếu theo từng query/cohort và giữ exact collection identity. Source **71845d6981fa81daf0ef58b606de9ff2718c2267**, baseline ee716c1; production AppDatabase vẫn v5, main pin b5dc95fee71c52e07222c64a8a8c05cc401e19b1/v6.

- 3 reproductions đỏ→xanh; replay committed không cần plan cũ/không promote, valid-plan provider failure vẫn commit lỗi+retained-good; unbound mapper fail-closed.
- Resolve current ownership trong transaction; skip irrelevant targets/no empty plan, independent query failures; không nới cohort/window/ownership guards.
- Build app/test APK, JVM735/735, lint0/8; API23/API36 mỗi 37 candidate cases+6 offline/restart phases PASS, analytics75/75. Toàn provider FAKE/MO_PHONG.
- Evidence: docs/sp-046-p2-continuation-2026-12-08.md, docs/evidence/sp-046/p2-2026-12-08/. Không dùng số candidate làm production/live acceptance.
- Production7→8/fresh/1–7 upgrades/combined wiring/consumer NOT_RUN_WAIT_MAIN_V7_SHA. AppContainer và handoff phải hòa giải giữ cả hai phía sau gate; không tự merge #119. SP-045 real follower source076a16f706350ea03e9b0a220d0380f521fe172c có6 GET/two points ở authorized clone; calculator replay không là production8 consumer. Review ee716c1 và CI cũ không cover source mới.
