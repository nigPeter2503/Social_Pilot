# SP-031 — Kiểm chứng offline cho bộ 20 brief

Nguyễn Đức Đạt chạy ngày 01/12/2026 trên bản thay đổi từ `e87c84a` của [PR #112](https://github.com/nigPeter2503/Social_Pilot/pull/112) đã đồng bộ `main` tại `5fec758`. Môi trường Windows 11 build 26200, JDK 21.0.10, Gradle 8.13, AGP 8.13.2, compile SDK 36.

[Đầu vào TSV](../../android/app/src/test/resources/sp031/briefs.tsv) chứa 10 brief tiếng Việt và 10 tiếng Anh. Mỗi ngôn ngữ có 3 FB, 3 IG và 4 hai kênh. `VI-04` và `EN-04` tiêm lỗi ảnh Instagram. Chạy `gradlew.bat --offline :app:testDebugUnitTest --tests "*ChannelPipelineTest"` từ `android/` để tái lập. Dòng `SP031` trong `system-out` của JUnit XML ghi ID mẫu, session, channel, trạng thái, số bước đạt và cặp thời điểm theo từng bước.

Kết quả fixture gồm 20/20 mẫu đúng oracle. 12 lượt một kênh gửi 4 lượt text cho đúng kênh. Tám lượt hai kênh đều có khoảng chồng lấp dương ở OUTLINE, xác nhận bằng barrier và timestamp trên đồng hồ fixture dùng chung. Có 26 gói hoàn tất. Hai nhánh Instagram lỗi ở IMAGE giữ draft, trả 0 gói. Hai nhánh Facebook cùng phiên vẫn có gói riêng. Đồng hồ fixture cho biết thứ tự và chồng lấp, không dùng để báo độ trễ provider.

Dữ liệu và provider trong phép thử là giả, ảnh template dùng PNG header fixture. Chất lượng nội dung, chuẩn ảnh và chi phí thật nằm ngoài phép thử này. [Hợp đồng bàn giao](../agent-pipeline-text-stages.md)

<a id="main-recheck"></a>

## Kiểm lại trên main

Đạt kiểm lại mã tại [`b5dc95fe`](https://github.com/nigPeter2503/Social_Pilot/commit/b5dc95fee71c52e07222c64a8a8c05cc401e19b1), gồm pipeline đã merge qua [#112](https://github.com/nigPeter2503/Social_Pilot/pull/112) và consumer vào `main` qua [#129](https://github.com/nigPeter2503/Social_Pilot/pull/129). [`ChannelPackage.of`](../../android/app/src/main/java/com/socialpilot/app/domain/agent/ChannelPackage.java) chỉ xuất gói cho nhánh đã hoàn thành cả sáu bước và có ảnh cùng kênh/revision. [`AgentRunViewModel.persistCompleted`](../../android/app/src/main/java/com/socialpilot/app/ui/AgentRunViewModel.java) nhận gói, đối chiếu brief/kết nối và kiểm file ảnh còn đọc được. [`EditorDao.saveGeneratedVersion`](../../android/app/src/main/java/com/socialpilot/app/data/local/EditorDao.java) kiểm revision của kết nối, brief và bản cha trong transaction, rồi lưu phiên bản mới chưa duyệt.

Môi trường Windows 11 build 26300, JDK 21.0.10, Gradle 8.13, AGP 8.13.2, compile SDK 36 và emulator SocialPilotUiSmoke API 37 x86_64. `gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest --offline` đạt. Toàn bộ unit test đạt 749/749, gồm `ChannelPipelineTest` 35/35. Trace `SP031` có 20 brief, 28 nhánh, 26 gói đủ sáu bước và hai lỗi IMAGE của Instagram (`VI-04`, `EN-04`). Mỗi nhánh Facebook cùng phiên vẫn có gói.

`ChannelPackageHandoffDeviceTest` thực chạy 2/2 ca qua AndroidJUnitRunner. Ca đầu dùng provider text fixture, renderer Canvas và DAO trên Room in-memory. Facebook và Instagram có PNG, tham chiếu và phiên bản chưa duyệt riêng. Ca sau kiểm guard khi brief, bản cha hoặc revision kết nối đã đổi. Phép thử thiết bị đi từ pipeline đến DAO. [Ảnh UI và hồ sơ riêng của #129](sp-068-redesign-2026-12-02/README.md)

Lượt AI dùng provider thật và luồng hoàn chỉnh từ AI tới bài đăng thật hai kênh vẫn `NOT_RUN`. Thiện nhận đường lưu phiên bản để đối chiếu SP-036. Nghị nhận trace 20 brief và phạm vi kiểm thử offline để đối chiếu SP-056.

## Trace của lần chạy

```text
SP031 VI-01 3c80d5b3-c1e7-4a8b-8bec-c202788f9d4b page-1 COMPLETE 6/6 outline=1001-1002,draft=1003-1004,rule-check=1005-1006,image-prompt=1007-1008,image=1009-1010,package=1011-1012
SP031 VI-02 997b5ddd-3d76-4ad9-bf1c-127c04be84d1 ig-1 COMPLETE 6/6 outline=1013-1014,draft=1015-1016,rule-check=1017-1018,image-prompt=1019-1020,image=1021-1022,package=1023-1024
SP031 VI-03 44849cf5-4c0a-4c0c-b4ed-33e5fab26a12 page-1 COMPLETE 6/6 outline=1025-1027,draft=1030-1031,rule-check=1033-1035,image-prompt=1037-1039,image=1040-1044,package=1047-1048
SP031 VI-03 44849cf5-4c0a-4c0c-b4ed-33e5fab26a12 ig-1 COMPLETE 6/6 outline=1026-1028,draft=1029-1032,rule-check=1034-1036,image-prompt=1038-1041,image=1042-1043,package=1045-1046
SP031 VI-04 00aaed2b-4a1f-4603-960d-da72273d8e9e page-1 COMPLETE 6/6 outline=1050-1052,draft=1053-1055,rule-check=1057-1059,image-prompt=1060-1063,image=1064-1068,package=1069-1070
SP031 VI-04 00aaed2b-4a1f-4603-960d-da72273d8e9e ig-1 FAILED 4/6 outline=1049-1051,draft=1054-1056,rule-check=1058-1061,image-prompt=1062-1065,image=1066-1067,package=0-0
SP031 VI-05 1b8786f1-fabc-4307-8f46-fe27889c5aad ig-1 COMPLETE 6/6 outline=1071-1072,draft=1073-1074,rule-check=1075-1076,image-prompt=1077-1078,image=1079-1080,package=1081-1082
SP031 VI-06 1b670a5c-80ae-4238-8e63-c1ad394d28fc page-1 COMPLETE 6/6 outline=1083-1084,draft=1085-1086,rule-check=1087-1088,image-prompt=1089-1090,image=1091-1092,package=1093-1094
SP031 VI-07 e5333cf0-ca1c-4076-97ed-21875a988616 page-1 COMPLETE 6/6 outline=1096-1098,draft=1099-1101,rule-check=1103-1106,image-prompt=1108-1110,image=1111-1114,package=1115-1116
SP031 VI-07 e5333cf0-ca1c-4076-97ed-21875a988616 ig-1 COMPLETE 6/6 outline=1095-1097,draft=1100-1102,rule-check=1104-1105,image-prompt=1107-1109,image=1112-1113,package=1117-1118
SP031 VI-08 0ae05026-ffab-46c7-bc8b-09059c7a112e page-1 COMPLETE 6/6 outline=1119-1120,draft=1121-1122,rule-check=1123-1124,image-prompt=1125-1126,image=1127-1128,package=1129-1130
SP031 VI-09 299ff350-e142-43eb-a073-98d92b3afef5 ig-1 COMPLETE 6/6 outline=1131-1132,draft=1133-1134,rule-check=1135-1136,image-prompt=1137-1138,image=1139-1140,package=1141-1142
SP031 VI-10 ebe5a27f-2c6d-4010-b73b-860ff71dd39e page-1 COMPLETE 6/6 outline=1144-1146,draft=1147-1149,rule-check=1151-1153,image-prompt=1155-1157,image=1158-1161,package=1163-1164
SP031 VI-10 ebe5a27f-2c6d-4010-b73b-860ff71dd39e ig-1 COMPLETE 6/6 outline=1143-1145,draft=1148-1150,rule-check=1152-1154,image-prompt=1156-1159,image=1160-1162,package=1165-1166
SP031 EN-01 c3e3c7f8-c587-4f1a-b5cf-e63183db5aa3 page-1 COMPLETE 6/6 outline=1167-1168,draft=1169-1170,rule-check=1171-1172,image-prompt=1173-1174,image=1175-1176,package=1177-1178
SP031 EN-02 08aa2aeb-286b-4229-af70-9747e5704b5f ig-1 COMPLETE 6/6 outline=1179-1180,draft=1181-1182,rule-check=1183-1184,image-prompt=1185-1186,image=1187-1188,package=1189-1190
SP031 EN-03 164d9633-a94b-4ffc-b6e9-c0b1d7ddd43b page-1 COMPLETE 6/6 outline=1191-1194,draft=1196-1197,rule-check=1199-1201,image-prompt=1203-1205,image=1206-1212,package=1213-1214
SP031 EN-03 164d9633-a94b-4ffc-b6e9-c0b1d7ddd43b ig-1 COMPLETE 6/6 outline=1192-1193,draft=1195-1198,rule-check=1200-1202,image-prompt=1204-1207,image=1208-1209,package=1210-1211
SP031 EN-04 9d38609e-1f49-4395-916f-78d31f7a933a page-1 COMPLETE 6/6 outline=1216-1219,draft=1220-1222,rule-check=1223-1227,image-prompt=1228-1232,image=1233-1234,package=1235-1236
SP031 EN-04 9d38609e-1f49-4395-916f-78d31f7a933a ig-1 FAILED 4/6 outline=1215-1217,draft=1218-1221,rule-check=1224-1225,image-prompt=1226-1229,image=1230-1231,package=0-0
SP031 EN-05 44aaad8a-b898-42c0-994f-3db656f6287d page-1 COMPLETE 6/6 outline=1237-1238,draft=1239-1240,rule-check=1241-1242,image-prompt=1243-1244,image=1245-1246,package=1247-1248
SP031 EN-06 8e464838-7013-40ab-871b-584af9ae4dba ig-1 COMPLETE 6/6 outline=1249-1250,draft=1251-1252,rule-check=1253-1254,image-prompt=1255-1256,image=1257-1258,package=1259-1260
SP031 EN-07 9c5f32af-2f6e-4cb7-b66d-65aba192616e page-1 COMPLETE 6/6 outline=1261-1263,draft=1265-1267,rule-check=1268-1271,image-prompt=1272-1274,image=1276-1279,package=1280-1281
SP031 EN-07 9c5f32af-2f6e-4cb7-b66d-65aba192616e ig-1 COMPLETE 6/6 outline=1262-1264,draft=1266-1269,rule-check=1270-1273,image-prompt=1275-1277,image=1278-1282,package=1283-1284
SP031 EN-08 27a49cbd-8c47-4f91-99f1-0fefc95f2f8b page-1 COMPLETE 6/6 outline=1285-1286,draft=1287-1288,rule-check=1289-1290,image-prompt=1291-1292,image=1293-1294,package=1295-1296
SP031 EN-09 110aa55f-6ea8-4328-a52d-e14d41192b5e ig-1 COMPLETE 6/6 outline=1297-1298,draft=1299-1300,rule-check=1301-1302,image-prompt=1303-1304,image=1305-1306,package=1307-1308
SP031 EN-10 f1eb6d3d-6f35-4270-880a-49b7aa2de6d5 page-1 COMPLETE 6/6 outline=1309-1311,draft=1313-1316,rule-check=1318-1319,image-prompt=1321-1323,image=1324-1327,package=1328-1329
SP031 EN-10 f1eb6d3d-6f35-4270-880a-49b7aa2de6d5 ig-1 COMPLETE 6/6 outline=1310-1312,draft=1314-1315,rule-check=1317-1320,image-prompt=1322-1325,image=1326-1330,package=1331-1332
```
