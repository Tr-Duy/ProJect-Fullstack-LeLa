# Kiểm chứng xen kẽ độ trễ — 13/11/2026

**Kết luận của vòng kiểm chứng: chưa đủ điều kiện commit/push.** File được viết lại bằng UTF-8 vì bản trước mất dấu; số liệu không đổi. Quyết định tiếp theo của người dùng và đợt kiểm tra full-prompt lite được ghi riêng tại [báo cáo chất lượng](voice-lite-full-prompt-quality.md).

## 1. Thiết kế và số đo

- Vòng 1: A là prompt đầy đủ + `gemini-3.5-flash` (thực trả `gemini-3.6-flash`); B là compact v3 + `gemini-flash-lite-latest` (thực trả `gemini-3.5-flash-lite`). Cùng 10 input/context, thứ tự A1,B1,A2,B2,…,A10,B10.
- Vòng 2 tách tác dụng prompt: A đầy đủ, B compact v3, **cùng model flash-lite**, cùng 10 input và thứ tự xen kẽ. Không dùng vòng này thay kết quả model chính.
- Payload được xuất từ Java, cùng generationConfig/schema/temperature/thinking; chỉ thay prompt và ở vòng 1 thay cả model. Cùng Python urllib client, nghỉ 4,5s giữa mỗi request.
- Tổng 40 request, mỗi case/arm gọi đúng một lần. Không retry/fallback/resume hoặc điền bằng kết quả cũ. Hợp lệ khi HTTP200, JSON parse được, đủ ba trường cần so và finishReason=STOP. Giữ mọi lỗi trong số bị loại nhưng không đưa vào median/min/max.
- Đây là round-trip Gemini HTTPS, không phải gửi→UI; không gồm DB, TTS hoặc chờ STT im lặng. Timeout client cả hai arm là 90s. A1 lỗi mạng sau 91.156ms bị loại, không gọi lại.

| Cấu hình | Thành công lần đầu | Loại /10 | Median (ms) | Min (ms) | Max (ms) | Lý do loại |
|---|---:|---:|---:|---:|---:|---|
| Cũ: đầy đủ + flash | 2 | 8 | 7127.5 | 7113 | 7142 | 1 lỗi mạng, 7 HTTP429 |
| Ứng viên: compact v3 + lite | 8 | 2 | 1729.5 | 1604 | 2007 | 2 HTTP503 |
| Đối chứng: đầy đủ + lite | 10 | 0 | 2081.5 | 1801 | 7018 | Không |
| Đối chứng: compact v3 + lite | 8 | 2 | 1770.5 | 1556 | 8387 | 2 HTTP503 |

Chỉ so các case mà **cả hai arm đều thành công**:

| Vòng | Số cặp | Case | Median A (ms) | Median B (ms) | Median A−B theo từng cặp (ms) |
|---|---:|---|---:|---:|---:|
| Cũ/mới | 2 | 2, 3 | 7127.5 | 1766.5 | 5361 |
| Chỉ thay prompt trên lite | 8 | 2, 3, 4, 5, 6, 7, 8, 10 | 2291 | 1770.5 | 580.5 |

Trên lite, median toàn nhóm giảm 311ms, từ 2.081,5 xuống 1.770,5ms. Trong 8 cặp chung, median hiệu A−B từng cặp là 580,5ms; B10 lại chậm hơn A10 (8.387 so với 2.062ms). Chưa đủ dữ liệu để gán tỷ trọng chính xác cho đổi model so với rút prompt, đặc biệt khi chỉ có 2 cặp model chính hợp lệ. Không cộng/trừ các median khác nhóm để gán phần trăm nguyên nhân tuyệt đối.

### Vì sao 12,15s khác 7,6–7,9s?

- Báo cáo UI trước đó nêu ba lượt HTTP thành công trên model chính: 7.852 / 7.632 / 7.708ms; log Gemini tương ứng 7.727 / 7.573 / 7.642ms. Ba lượt đó không fallback, không phải median của bộ 10 lượt xen kẽ và không phải phép đo UI hoàn chỉnh.
- Bộ đo 10 lượt sau tính toàn bộ thời gian tới UI, có 6 lượt fallback: case1/3/6/7 timeout khoảng 12s; case2 HTTP503; case10 HTTP200 nhưng JSON không hợp lệ. Những lượt này vẫn nằm trong median 12.149,3ms.
- Lọc bộ cũ còn 4 lượt primary thành công lần đầu, case4/5/8/9: median UI 7.854,86ms, min6.032,70/max10.583,71ms. Riêng Gemini có median7.714,29ms. Mức này phù hợp về bậc độ trễ với 7,6–7,9s, nhưng khác bộ câu, thời điểm và mốc đo.
- Vì vậy, không quy 12,15→2,07s hoàn toàn cho prompt. Số đó gộp đổi model, tránh primary lỗi/chậm, retry/fallback, thời điểm và overhead DB/UI.

## 2. Chất lượng từng lượt

Đây là JSON Gemini trả trực tiếp. NR là không có output hợp lệ; không điền từ retry, fallback hay một vòng thử khác. Confidence là tự đánh giá của model, không phải độ chính xác đã hiệu chuẩn.

### Cũ/mới: thay cả model và prompt

| # | Raw | HTTP A/B | Intended A -> B | Confidence A -> B | aiReply A | aiReply B |
|---:|---|---|---|---|---|---|
| 1 | I would like a hot coffee please | network_error/200 | NR (network_error) -> I would like a hot coffee please | NR (network_error) -> HIGH | NR (network_error) | Sure! Would you like anything to eat with that today? |
| 2 | I would like horse coffee | 200/200 | I would like hot coffee -> I would like hot coffee | HIGH -> HIGH | Great choice! Would you like any bakery items or pastries to go with your hot coffee? | Sure, one hot coffee coming right up! Would you like anything to eat with that? |
| 3 | I would like eyes latte | 200/200 | I would like iced latte -> I would like iced latte | HIGH -> HIGH | Sure! One iced latte. Would you like anything to eat with that? | Sure, an iced latte! Would you like anything to eat with that? |
| 4 | I likes hot coffee | 429/503 | NR (429) -> NR (503) | NR (429) -> NR (503) | NR (429) | NR (503) |
| 5 | No sugar please | 429/200 | NR (429) -> No sugar please | NR (429) -> HIGH | NR (429) | Sure, no sugar. What kind of drink would you like to have today? |
| 6 | Yesterday I buy coffee here | 429/200 | NR (429) -> Yesterday I buy coffee here | NR (429) -> HIGH | NR (429) | Welcome back! What kind of coffee would you like today? |
| 7 | purple satellites blarg triangle | 429/200 | NR (429) -> purple satellites blarg triangle | NR (429) -> LOW | NR (429) | Sorry, I didn't catch that. What would you like to drink today? |
| 8 | Could you say that again please | 429/200 | NR (429) -> Could you say that again please | NR (429) -> HIGH | NR (429) | Of course! I said, what would you like to drink today? |
| 9 | Can I have two cup of tea | 429/503 | NR (429) -> NR (503) | NR (429) -> NR (503) | NR (429) | NR (503) |
| 10 | That is all thank you | 429/200 | NR (429) -> That is all thank you | NR (429) -> HIGH | NR (429) | Thank you so much! Have a wonderful day. |

### Đối chứng cùng lite: chỉ thay prompt

| # | Raw | HTTP A/B | Intended A -> B | Confidence A -> B | aiReply A | aiReply B |
|---:|---|---|---|---|---|---|
| 1 | I would like a hot coffee please | 200/503 | I would like a hot coffee please -> NR (503) | HIGH -> NR (503) | Sure! Would you like a hot coffee or an iced coffee today? | NR (503) |
| 2 | I would like horse coffee | 200/200 | I would like hot coffee -> I would like hot coffee | HIGH -> HIGH | Did you say you would like a hot coffee? | Sure, one hot coffee coming up. Would you like anything to eat with that? |
| 3 | I would like eyes latte | 200/200 | I would like iced latte -> I would like iced latte | HIGH -> HIGH | Great choice! Would you like any pastry with that today? | Sure, one iced latte! Would you like anything else to eat with that? |
| 4 | I likes hot coffee | 200/200 | I likes hot coffee -> I likes hot coffee | HIGH -> HIGH | Sure, one hot coffee. Would you like anything to eat with that? | One hot coffee coming up! Would you like anything else to eat with that? |
| 5 | No sugar please | 200/200 | No sugar please -> No sugar please | HIGH -> HIGH | Got it! Would you like anything else with your drink? | Got it, no sugar. What would you like to drink today? |
| 6 | Yesterday I buy coffee here | 200/200 | Yesterday I buy coffee here -> Yesterday I buy coffee here | HIGH -> MEDIUM | Oh, welcome back! What would you like to order today? | Welcome back! Are you ready to order your coffee today? |
| 7 | purple satellites blarg triangle | 200/200 | purple satellites blarg triangle -> purple satellites blarg triangle | LOW -> LOW | Sorry, I didn't catch that. What would you like to drink? | Sorry, I didn't catch that. What would you like to drink today? |
| 8 | Could you say that again please | 200/200 | Could you say that again please -> Could you say that again please | HIGH -> HIGH | Sure! I said, what would you like to drink today? | Of course! I said, what would you like to drink today? |
| 9 | Can I have two cup of tea | 200/503 | Can I have two cup of tea -> NR (503) | HIGH -> NR (503) | Sure, two cups of tea. Would you like anything to eat with that? | NR (503) |
| 10 | That is all thank you | 200/200 | That is all thank you -> That is all thank you | HIGH -> HIGH | Alright! Would you like anything else, like a pastry or a cake? | You're very welcome! Thanks for stopping by LeLa Coffee. |

### Khác biệt có ý nghĩa

- Cũ/mới chỉ đủ cặp ở case2/3. Intended giống nhau, confidence đều HIGH; aiReply khác diễn đạt nhưng cùng xử lý hot coffee/iced latte. Tám case còn lại thiếu ít nhất một output nên không thể xác nhận tương đương đủ 10 câu.
- Đối chứng có 8 cặp ở case2/3/4/5/6/7/8/10. Intended giống nhau sau chuẩn hóa hoa/thường và dấu câu; giữ nguyên lỗi `I likes` và `Yesterday I buy`. Case1/9 thiếu B do503.
- Case6 đổi confidence HIGH→MEDIUM ở compact. Intended vẫn giữ nguyên, cả hai tiếp tục hỏi gọi món. Không kết luận hiệu chuẩn tốt hơn/xấu hơn từ một mẫu.
- Case2: đầy đủ hỏi xác nhận dù HIGH; compact tiếp tục gọi hot coffee. Case5: đầy đủ giả định đã có drink; compact hỏi loại đồ uống còn thiếu. Case10: đầy đủ upsell sau câu kết thúc; compact chào kết thúc nhưng mất8.387ms. Case7 đều LOW/offTopic=true và hỏi lại phù hợp. Case3/4/8 chủ yếu khác diễn đạt.
- Không thấy bịa giá trong các JSON hợp lệ của vòng này. Điều đó không xóa lỗi bịa giá đã ghi nhận trong các probe trước, cũng không xác minh các case thiếu output.

## 3. Quyết định tại vòng kiểm chứng

**Không commit/push.** Median ứng viên đạt ≤3s trên các lượt hợp lệ, nhưng chỉ có 2 cặp cũ/mới và8 cặp đối chứng để so chất lượng. Đối chứng full lite thành công10/10, compact8/10 và max8.387ms; không bỏ qua lỗi/tail chỉ vì median đạt.

Nguồn: `tests/experiments/private-results/voice-latency-interleaved-review.json`, không commit. Hash754 file source trước/sau trùng nhau. Không đổi model/thinking trong vòng kiểm chứng, không sửa dữ liệu lịch sử cho giống nhau, không đụng audio/manifest. Key dùng trong header x-goog-api-key, không nằm trong URL/báo cáo; không đưa credentials hoặc raw artifact vào Git.
