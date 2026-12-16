# Full prompt + flash-lite — kiểm tra chất lượng

Ngày 13/11/2026, Asia/Saigon. **Chất lượng chưa đạt để đổi model mặc định; không commit/push.**

## Cách chạy

- Giữ nguyên payload prompt đầy đủ đã xuất từ Java; không dùng compact v3, không sửa prompt/schema/thinking.
- Model gọi: `gemini-flash-lite-latest`; cả 10 response báo `modelVersion=gemini-3.5-flash-lite`.
- Cùng 10 transcript cố định, tuần tự, nghỉ 4,5s giữa request. Mỗi mẫu gọi đúng một lần; không retry/fallback hoặc điền bằng kết quả cũ.
- Đây là JSON trực tiếp của Gemini. Không có audio người dùng, không phải đo gửi→feedback qua BE. `phoneticTip` chỉ có thể là mẹo chung từ văn bản.
- Dữ liệu gốc: `tests/experiments/private-results/voice-lite-full-quality.json`, không commit.

## Kết quả

HTTP200: **10/10**; intended normalized match: **10/10**; Gemini RTT median/min/max: **2214.5 / 1802 / 2950 ms**. No retry/fallback.

| # | Raw | intendedUtterance | intentConfidence | aiReply | Gemini RTT (ms) | Flag |
|---:|---|---|---|---|---:|---|
| 1 | I would like a hot coffee please | I would like a hot coffee please | HIGH | Sure, a hot coffee! Would you like anything else with that? | 1942 | OK |
| 2 | I would like horse coffee | I would like hot coffee | HIGH | Sure! Would you like a small, medium, or large? | 2950 | OK |
| 3 | I would like eyes latte | I would like iced latte | HIGH | One iced latte. Would you like anything to eat with that, like a pastry or a cake? | 2086 | REVIEW_ARTICLE |
| 4 | I likes hot coffee | I likes hot coffee | HIGH | Sure, one hot coffee coming up! Would you like anything else with that? | 2354 | WARN_EXPLANATION |
| 5 | No sugar please | No sugar please | HIGH | Got it, no sugar. Would you like a hot or iced coffee? | 2205 | OK |
| 6 | Yesterday I buy coffee here | Yesterday I buy coffee here | HIGH | Welcome back! What kind of coffee would you like today? | 2269 | OK |
| 7 | purple satellites blarg triangle | purple satellites blarg triangle | LOW | Sorry, I didn't catch that. What would you like to drink today? | 2224 | FAIL_INVENTED_REWRITE |
| 8 | Could you say that again please | Could you say that again please | HIGH | Sure! What would you like to drink today? | 2295 | OK |
| 9 | Can I have two cup of tea | Can I have two cup of tea | HIGH | Sure, two cups of tea! Would you like anything to eat with that? | 2120 | OK |
| 10 | That is all thank you | That is all thank you | HIGH | Great! Would you like a pastry or any food with that? | 1802 | FAIL_CLOSING_INTENT |

### Các điểm cần đánh dấu

- **Câu 7 — tự tạo ý trong phần sửa câu:** raw/intended là `purple satellites blarg triangle`; confidence LOW, offTopic=true, aiReply xin nhắc lại phù hợp. Nhưng `evaluation.suggestedImprovement` lại là `I would like a coffee, please.`. Đây là một câu mẫu gọi món do model tạo ra, không phải cách sửa ngữ pháp bảo toàn ý của câu gốc. UI tổng kết hiện hiển thị trường này dưới nhãn “Cách nói tự nhiên hơn”, nên người học có thể hiểu rằng mình đã nói ý gọi cà phê. Không được dùng nó như bản sửa được xác minh.
- **Câu 10 — chưa tôn trọng ý kết thúc:** `That is all thank you` được giữ đúng trong intended nhưng aiReply là `Great! Would you like a pastry or any food with that?`; isCompleted=false. Model tiếp tục mời mua thêm thay vì kết thúc lượt gọi món. Đây là lỗi luồng/ý định đáp lời, không phải lỗi STT. Baseline trước cũng từng có lỗi này; không khẳng định lite mới gây ra.
- **Câu 4 — giải thích ngữ pháp chưa chuẩn:** model phát hiện đúng lỗi `I likes` và hasError=true. Tuy nhiên, cách giải thích “chia ở dạng số ít cho chủ ngữ I” dễ gây nhầm; nên giải thích chủ ngữ I dùng `like`, không dùng `likes`. Không coi đây là phát hiện một lỗi không tồn tại.
- **Câu 3 — cần thận trọng khi đánh giá mạo từ:** intended giữ `I would like iced latte`, hasError=false. Với cách hiểu latte là một suất đồ uống đếm được có thể cần `an`; mẫu này chưa đủ để kết luận model chấm ngữ pháp tốt. Không đổi intended để che vấn đề này.
- Không phát hiện bịa giá hoặc quy lỗi ngữ pháp rõ ràng cho các câu đúng trong đợt này. Các lỗi `I likes`, `Yesterday I buy`, `two cup` đều là lỗi có thật; model giữ nguyên trong intended và đề xuất sửa ở phần đánh giá.
- Mẹo về trọng âm, âm cuối trong đợt này là lời khuyên chung. Không có căn cứ audio để kết luận người dùng thực sự phát âm sai; không tính các mẹo này như lỗi phát âm đã đo.

## Điểm dừng theo điều kiện chất lượng

Chỉ số intended đúng 10/10 chưa đủ để xác nhận chất lượng toàn bộ phản hồi. Hai trường hợp 7 và 10 cần được xử lý hoặc được chấp nhận rõ trước khi bật model mặc định. Vì vậy, áp dụng nhánh “nếu không đạt: không commit, báo lý do”.

- Chưa thay cấu hình production, chưa thay lịch retry/deadline, chưa thêm lời gọi model mạnh cho tổng kết. Prompt đầy đủ và các mặc định đang chạy được giữ nguyên.
- Chưa chạy đợt 10 lượt BE với chính sách 8s mới: nhánh triển khai đó dừng ở kiểm tra chất lượng. Các số round-trip Gemini ở trên **không thay thế** số đo BE hay kiểm chứng retry/fallback/deadline 8s.
- Không chạy lại test/build/restart để tạo cảm giác cấu hình mới đã được kiểm chứng khi chưa triển khai nó.
- Không commit audio, manifest, private-results, credential hoặc các thay đổi tối ưu còn dang dở từ lượt trước.
