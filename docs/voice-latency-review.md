# Đo độ trễ hội thoại — 13/11/2026 (Asia/Saigon)

**Bản thử nghiệm để duyệt, chưa đổi cấu hình mặc định hoặc push.** Cùng 10 câu chữ tổng hợp, kịch bản quán cà phê, mỗi câu dùng phiên mới để giữ câu hỏi mở đầu/ngữ cảnh giống nhau. Không dùng audio cá nhân. Đây là 10 request cho mỗi điều kiện, không phải đánh giá một cuộc hội thoại 10 lượt liên tục.

## Kết quả FE → BE → Gemini thật → FE

Mốc chính: bấm dừng/gửi → câu AI hiện trên UI. Giữ cả retry/timeout/fallback trong độ trễ HTTP/UI. Không cộng cửa sổ im lặng 1.200ms của STT. API/STT/TTS adapter trong test FE; Gemini và DB thật. TTS native được phát lại riêng bằng Chrome, không gọi lại Gemini.

| Điều kiện | Số lượt | Median UI (ms) | Min / max UI (ms) | ≤3s | Degraded |
|---|---:|---:|---:|---:|---:|
| Trước: prompt cũ, primary flash + fallback lite | 10 | 12149.3 | 6032.7 / 14891.2 | 0/10 | 0 |
| Sau: compact v3, voice-only flash-lite, thinking mặc định | 10 | 2069.7 | 1678.6 / 4268.9 | 9/10 | 0 |

Số trước đo lại hôm nay khác 7,6–7,9s của ba lượt trước: có timeout/503 và fallback. Không dùng lại median 2,4s của Phase 1A làm baseline cho thử nghiệm mới.

## Phân rã từng lượt và token

Đơn vị ms. DB = tổng thời gian repository đọc, save và commit/flush (không gồm cả thời gian gọi AI trong transaction). Prompt/parse/service đo bằng monotonic clock Java. UI gồm HTTP, serialize, React render và overhead đo của Playwright. TTS dispatch đo từ log FE; TTS start/duration là phát lại native các câu trả lời đó trên Chrome/Windows, không phải TTS adapter 300ms.

`NR`: provider không trả token đó, đặc biệt thoughtsTokenCount của lite; **không coi NR là 0**. Token theo chuỗi các attempt (input / output / thinking); `→` là gọi tiếp/fallback. Nếu primary timeout ở bản đo đầu chưa trả usage thì ghi NR. Retry bị lỗi vẫn tính vào latency; không tự gán token cho chúng.

### Trước

| # | Prompt | Gemini + retry | Parse | DB R/W/commit | UI tổng | Input/output/thinking theo attempt | TTS dispatch từ SEND | Native start / nói |
|---:|---:|---:|---:|---|---:|---|---:|---|
| 1 | 19.1 | 13799.9 | 26.3 | 43.3/5.6/6.2 | 14050.0 | timeout NR/NR/NR → lite[200] 1211/290/NR | 14001.0 | 496.0 / 3219.0 |
| 2 | 0.8 | 10025.0 | 2.5 | 35.3/4.9/5.7 | 10206.0 | flash[503] NR/NR/NR → lite[200] 1226/313/NR | 10146.0 | 412.0 / 5246.0 |
| 3 | 0.7 | 14003.5 | 1.4 | 31.5/4.8/8.6 | 14154.6 | timeout NR/NR/NR → lite[200] 1224/303/NR | 14107.0 | 418.0 / 3718.0 |
| 4 | 0.9 | 10440.9 | 1.9 | 33.4/5.1/5.8 | 10583.7 | flash[200] 1200/236/1043 | 10550.0 | 421.0 / 4634.0 |
| 5 | 0.5 | 9304.7 | 1.9 | 29.3/4.1/4.2 | 9459.7 | flash[200] 1199/339/805 | 9406.0 | 400.0 / 4693.0 |
| 6 | 0.6 | 14208.3 | 0.7 | 24.6/2.9/2.4 | 14354.3 | timeout NR/NR/NR → lite[200] 1203/317/NR | 14295.0 | 418.0 / 5371.0 |
| 7 | 0.6 | 14745.2 | 1.2 | 27.1/4.0/6.0 | 14891.2 | timeout NR/NR/NR → lite[200] 1203/307/NR | 14832.0 | 426.0 / 4899.0 |
| 8 | 0.6 | 6123.8 | 1.2 | 26.7/3.2/6.9 | 6250.1 | flash[200] 1208/220/570 | 6205.0 | 392.0 / 5046.0 |
| 9 | 0.8 | 5852.4 | 1.6 | 42.0/3.5/6.3 | 6032.7 | flash[200] 1211/223/661 | 5970.0 | 437.0 / 3788.0 |
| 10 | 0.8 | 13535.4 | 4.6 | 35.0/4.1/6.0 | 13714.9 | flash[200] 1205/47/1471 → lite[200] 1205/303/NR | 13651.0 | 401.0 / 4997.0 |

Median các pha: promptMs=0.7ms; geminiMs=11988.2ms; parseMs=1.7ms; dbReadMs=32.4ms; dbWriteMs=4.1ms; commitMs=6.0ms.

### Sau

| # | Prompt | Gemini + retry | Parse | DB R/W/commit | UI tổng | Input/output/thinking theo attempt | TTS dispatch từ SEND | Native start / nói |
|---:|---:|---:|---:|---|---:|---|---:|---|
| 1 | 22.3 | 1781.4 | 31.3 | 34.9/5.6/4.5 | 2045.3 | lite[200] 544/271/NR | 1988.0 | 410.0 / 4208.0 |
| 2 | 0.9 | 1809.3 | 2.7 | 23.3/2.5/4.2 | 1949.0 | lite[200] 556/273/NR | 1896.0 | 420.0 / 4599.0 |
| 3 | 1.2 | 1972.4 | 1.3 | 24.1/3.3/3.4 | 2094.1 | lite[200] 555/288/NR | 2038.0 | 439.0 / 5001.0 |
| 4 | 0.7 | 1910.9 | 1.0 | 20.0/3.0/3.7 | 2024.1 | lite[200] 540/300/NR | 1972.0 | 423.0 / 6331.0 |
| 5 | 0.6 | 1533.5 | 1.6 | 25.4/4.6/5.5 | 1678.6 | lite[200] 540/268/NR | 1617.0 | 409.0 / 4820.0 |
| 6 | 1.0 | 1970.6 | 1.3 | 29.3/4.0/6.3 | 2106.4 | lite[200] 541/305/NR | 2052.0 | 427.0 / 4709.0 |
| 7 | 1.1 | 2227.0 | 1.4 | 21.4/3.4/3.8 | 2341.2 | lite[200] 541/298/NR | 2290.0 | 466.0 / 4621.0 |
| 8 | 0.7 | 4141.9 | 1.6 | 24.3/4.1/3.7 | 4268.9 | lite[503] NR/NR/NR → lite[200] 543/279/NR | 4213.0 | 446.0 / 3524.0 |
| 9 | 0.9 | 1683.1 | 0.9 | 21.8/2.9/6.1 | 1819.1 | lite[200] 544/300/NR | 1755.0 | 444.0 / 4410.0 |
| 10 | 0.9 | 2238.2 | 1.0 | 20.7/6.1/5.1 | 2355.9 | lite[200] 542/269/NR | 2305.0 | 427.0 / 2787.0 |

Median các pha: promptMs=0.9ms; geminiMs=1940.7ms; parseMs=1.4ms; dbReadMs=23.7ms; dbWriteMs=3.7ms; commitMs=4.3ms.

## Các thử nghiệm theo thứ tự

Các dòng probe dưới gọi payload xuất từ đúng Java request builder, cùng 10 input; dùng Python HTTPS trực tiếp, không có DB/UI. Median ở đây **chỉ trên các case HTTP200 có JSON thành công**, nên không thay thế median end-to-end ở trên. Mọi attempt lỗi được giữ trong số attempt/lỗi. Case thất bại được retry một lần bằng --resume và giữ nguyên record cũ.

| Probe | Thành công /10 case | Tổng attempt / lỗi | Median Gemini HTTPS thành công (ms) | Intended đúng nguyên từ / case thành công | Có bịa giá trong aiReply |
|---|---:|---:|---:|---:|---:|
| compact | 6 | 9 / 3 | 5600.0 | 5/6 | 0 |
| compact-budget128 | 0 | 1 / 1 | NR | 0/0 | 0 |
| lite-compact | 10 | 12 / 2 | 4062.5 | 7/10 | 1 |
| lite-compact-v2 | 10 | 10 / 0 | 1675.0 | 10/10 | 1 |
| lite-budget128 | 10 | 12 / 2 | 1981.0 | 10/10 | 1 |
| lite-compact-v3 | 10 | 11 / 1 | 1682.5 | 10/10 | 1 |

- Rút prompt v1 giảm input xuống ~400 token nhưng tự sửa ngữ pháp trong intended: **loại**. V2 thêm ví dụ giữ likes/buy/two cup; v3 thêm quy tắc đóng hội thoại và chọn 8 từ tình huống, input ~540–556 token (so với ~1.200 trước). Chỉ giữ 3 exchange gần nhất; không truy vấn whitelist toàn cục vốn không được request builder dùng.
- Primary `gemini-3.5-flash` thực trả `gemini-3.6-flash`; quota báo **20 request/ngày/model**. Compact dừng sau case 9; budget128 trên primary dừng ở request đầu do 429. **Chưa xác minh được 10 cặp budget trên model chính**, không tráo kết quả lite vào cột flash.
- Lite alias `gemini-flash-lite-latest` thực trả `gemini-3.5-flash-lite`. Đã so mặc định/budget128 trên cùng 10 input, compact v2. Budget128 không cải thiện tốc độ/chất lượng đủ để giữ; bỏ cấu hình thử này. Provider không báo thinking token cho các lượt lite này, nên không kết luận budget128 thực giảm số token suy nghĩ.

## Chất lượng trên 10 lượt end-to-end

So intended với input tổng hợp định trước, bỏ hoa/thường/dấu câu, không dùng output Gemini làm đáp án. Đánh giá aiReply theo giữ ý, không trái ngữ cảnh, không bịa thông tin và không hỏi lại điều đã rõ. Đây là tự kiểm tra kỹ thuật trên 10 mẫu, không phải tỷ lệ chính xác với giọng người thật.

| # | Raw | Intended trước | Intended sau | aiReply trước | aiReply sau |
|---:|---|---|---|---|---|
| 1 | I would like a hot coffee please | I would like a hot coffee please | I would like a hot coffee please | Sure! Would you like that hot or iced? | Sure! Would you like any milk or sugar with that? |
| 2 | I would like horse coffee | I would like hot coffee | I would like hot coffee | One hot coffee coming up! Would you like any milk or sugar with that? | Sure, one hot coffee! Would you like anything to eat with that? |
| 3 | I would like eyes latte | I would like iced latte | I would like iced latte | Sure! What size would you like for your iced latte? | Sure, one iced latte! Would you like anything to eat with that? |
| 4 | I likes hot coffee | I likes hot coffee | I likes hot coffee | Great choice! Would you like any pastry with your hot coffee? | Sure, one hot coffee coming up! Would you like anything else, maybe a pastry? |
| 5 | No sugar please | No sugar please | No sugar please | Got it, no sugar! What drink would you like to order today? | Sure, no sugar. What kind of drink would you like today? |
| 6 | Yesterday I buy coffee here | Yesterday I buy coffee here | Yesterday I buy coffee here | Oh, welcome back! Would you like a hot coffee or an iced coffee today? | Welcome back! What kind of coffee would you like to order today? |
| 7 | purple satellites blarg triangle | purple satellites blarg triangle | purple satellites blarg triangle | Sorry, I didn't catch that. What would you like to drink today? | Sorry, I didn't catch that. What would you like to drink today? |
| 8 | Could you say that again please | Could you say that again please | Could you say that again please | Sure! Welcome to LeLa Coffee. What would you like to drink today? | Sure! What would you like to drink today? |
| 9 | Can I have two cup of tea | Can I have two cup of tea | Can I have two cup of tea | Sure! Would you like hot tea or iced tea? | Sure! Would you like black tea, green tea, or herbal tea? |
| 10 | That is all thank you | That is all thank you | That is all thank you | Sure thing! Would you like anything else like a pastry or a cake? | Thank you! Have a great day. |

Trước: intended khớp 10/10.

Sau: intended khớp 10/10.

**Chưa duyệt chất lượng để bật mặc định:** vòng end-to-end cuối không bịa giá, nhưng probe độc lập compact v2/v3 đã bịa `$8.50` / `five dollars` ở câu kết thúc dù prompt cấm. V3 còn một câu hỏi hot/iced sau khi người học đã nói hot. Không che các lỗi này bằng một vòng 10 câu thuận lợi. Trước cũng có hỏi lại hot/iced và upsell sau câu chào kết thúc; lỗi bịa giá là rủi ro mới cần chặn/đo lại.

## TTS và ghi DB/feedback chi tiết

- TTS đã chuyển vào callback nhận aiReply, trước React render đánh giá; cùng một call site và speech-ID guard. Greeting vẫn defer để an toàn StrictMode; cleanup lượt cũ không hủy giọng lượt mới. Không đọc hai lần, không mở mic khi speaking/pending. Số dispatch trong bảng sau có thể sớm hơn log feedback vài ms.
- **Chưa tách ghi DB bất đồng bộ.** Đọc/save/commit chỉ vài chục ms; tách chỉ có thể tiết kiệm phần đó, không giải quyết chậm nhiều giây. Trả thành công trước commit tạo nguy cơ mất lượt/finish chốt XP trước khi lượt được lưu. Đề xuất giữ transaction. Đây là lựa chọn thiết kế cần duyệt, không tuyên bố đã làm async DB.
- **Feedback chi tiết vẫn được Gemini tạo trong cùng JSON**; compact bỏ nội dung mẹo phát âm không có audio và hướng dẫn thừa nhưng giữ evaluation để không đổi đường lưu lỗi/tính điểm. Chưa tách một job đánh giá sau phiên: khi đó phải bảo đảm assessment hoàn tất trước finalizer; model mạnh hiện hết quota nên chưa kiểm chứng được nhánh đó bằng model thật. Không thêm schema/queue hoặc giả điểm để đạt tốc độ.
- Report hiện tại tính điểm từ DB, không có lời gọi Gemini tổng kết riêng. Override mới chỉ áp dụng model lượt hội thoại; global primary vẫn mạnh. Việc thêm tổng kết AI bằng model mạnh là bước riêng cần duyệt, không thể mô tả là đã tồn tại/đã đo.

## Đề xuất và trạng thái

1. Giữ instrument opt-in và TTS phát ngay khi có reply; giữ dữ liệu lượt đồng bộ. Không thay XP/streak/độ khó.
2. Chọn compact + voice-only lite làm **ứng viên về hiệu năng**, chưa bật mặc định do hallucination trong probe. Cần guard cho thông tin không có trong kịch bản và một vòng xác nhận chất lượng mới trước khi bật.
3. Không giữ budget128. Khi quota primary được khôi phục mới đo đủ 10 cặp nếu vẫn muốn dùng flash cho mỗi lượt; không dùng dữ liệu thiếu để tuyên bố đạt.
4. Nếu mục tiêu 3s tính từ kết quả STT final chứ không phải nút gửi, phải cộng cửa sổ im lặng 1.200ms. Median đo này chưa chứng minh đạt mục tiêu đó. Nếu tính đến tiếng AI phát ra, startup TTS native là một khoản riêng, không đồng nhất với feedback hiện chữ.
5. Dừng chờ duyệt; không commit/push hoặc đổi default model/thinking trong đợt thử này. Không commit private-results/audio/manifest/credentials.

Cấu hình thử: `APP_VOICE_LATENCY_DIAGNOSTICS=true`, `APP_VOICE_COMPACT_PROMPT=true`, `APP_VOICE_TURN_MODEL=gemini-flash-lite-latest`; thinking để trống. Mặc định trong source vẫn compact=false, turnModel=null, thinkingBudget=null, diagnostics=false.

## Tái chạy và kiểm tra

- Bộ câu: `tests/experiments/voice_latency_cases.json`. Export request: `VoiceLatencyRequestExportTest` (opt-in VOICE_LATENCY_EXPORT=1, VOICE_LATENCY_CONDITION). Probe: `voice_latency_probe.py`; bảng: `voice_latency_report.py`.
- FE real-call test: VOICE_LATENCY_REVIEW=1, VOICE_LATENCY_CONDITION=before/after, PLAYWRIGHT_BASE_URL=http://localhost:5173, chạy latency-review.spec.ts. VOICE_LATENCY_RESUME=1 chỉ tiếp tục case chưa có HTTP200; sáu case đầu after giữ nguyên khi fixture bị HMR, bốn case còn lại chạy tiếp, không chọn lại kết quả thuận lợi.
- Native replay: VOICE_TTS_REPLAY=1, native-tts-probe.spec.ts -g replays. Windows Chrome phát bằng native speechSynthesis; không phải Gemini server TTS. Đây là timing event của engine, chưa có loopback microphone đo âm thanh ra vật lý.
- BE package: 400 case, 368 đạt/32 bỏ qua/0 fail/error. FE tsc/build PASS; Chrome StrictMode room 12/12 PASS, bao gồm đọc/gửi một lần và chờ mic an toàn.

Tham khảo chính thức: [Google thinking configuration](https://firebase.google.com/docs/ai-logic/thinking) (3.x hỗ trợ thinkingBudget để tương thích; không suy ra hiệu quả từ việc request được chấp nhận), [usage metadata](https://firebase.google.com/docs/reference/js/ai.usagemetadata). Các số trong báo cáo lấy từ request thật, không lấy từ thông số quảng cáo.
