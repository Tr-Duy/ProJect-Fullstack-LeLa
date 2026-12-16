# Phase 0.2 — Thử nghiệm và điểm dừng

Ngày báo cáo: **13/11/2026, Asia/Saigon**. Chỉ có hai sửa nhỏ được yêu cầu; chưa triển khai Phase 1.

## Lượt audio thật — đã đo và đã tính WER với reference người dùng xác minh

Đã có `sample-01.mp3` … `sample-05.mp3`, kích thước lần lượt **128256 / 155136 / 172800 / 158976 / 142848 byte**. Đã gửi **đúng 3 lần mỗi mẫu, 15 HTTP request**, tuần tự, không retry/fallback trong benchmark. Kết quả kết thúc lúc `2026-11-13T05:08:51.083306+00:00` (12:08:51 +07). Script snapshot sau mỗi lần để giữ dữ liệu nếu tiến trình lỗi; audio/hash/prompt/model/response/usage nằm trong `tests/experiments/private-results/audio.json`, không commit.

Model production được suy ra từ `application.yaml` và `.env`/process environment: **`gemini-3.5-flash`**, không có override model/base URL ở môi trường chạy probe. Cả 7 response thành công đều báo **`modelVersion=gemini-3.6-flash`**, `serviceTier=standard`. Đây là model thực trả của phép đo, phù hợp [tài liệu route 3.5 → 3.6](https://aistudio.google.com/docs/models/gemini-3.5-flash). Chưa khẳng định cấu hình của deployment từ xa nếu khác workspace.

Manifest ban đầu có reference placeholder “câu bạn nói trong file N”, không có `webSpeechTranscript`. Theo yêu cầu tiếp theo của người dùng: giữ nguyên `reference`, thêm **`referenceDraft`** bằng 5 request Gemini **chỉ chép lời**, đặt cả 5 **`referenceVerified=false`**, không commit. Do primary đã báo hết quota ngày, lượt chép lời riêng dùng fallback cấu hình **`gemini-flash-lite-latest`**, thực trả **`gemini-3.5-flash-lite`**, 5/5 HTTP 200. Không gộp latency/usage của lượt này vào benchmark production. Dấu câu model tự thêm đã được bỏ cơ học, giữ nguyên từ/capitalization/lỗi, không sửa ngữ pháp.

**Cập nhật xác minh ngày 13/11/2026:** người dùng đã nghe lại cả 5 MP3 và xác nhận cả 5 draft đúng. Đã chép nguyên văn từng `referenceDraft` sang `reference`, đặt cả 5 `referenceVerified=true`, giữ draft làm lịch sử. Chạy `python tests/experiments/score_audio_wer.py` trên response đã lưu, **không gọi Gemini lại**. Gate đủ 5 reference xác minh và hash audio khớp đều qua; kết quả lưu ở `tests/experiments/private-results/wer.json`, không commit.

**WER = word edit distance / số từ reference**, chuẩn hóa chữ hoa và dấu câu (giữ apostrophe trong từ), không sửa ngữ pháp hoặc tự bung contraction. Cả **7 lượt HTTP 200 có WER=0%**. 8 lượt HTTP lỗi có **WER=null**, không quy thành 0% hay bỏ khỏi tỷ lệ lỗi API. WER trung bình trên 7 lượt thành công **0%**; WER gộp theo số từ cũng **0/49=0%** (49 từ reference tính trên các lượt thành công, gồm mẫu lặp). Chưa có WER production của mẫu 05.

Reference khởi đầu được một model Gemini khác chép nháp rồi người dùng nghe và xác nhận; đây là **reference có xác nhận người dùng**, không phải tập nhãn do người chép độc lập mù với output model. Nêu rõ nguồn này khi suy rộng kết quả, không dùng 0% trên tập nhỏ để khẳng định độ chính xác chung hay xác minh phát âm.

### WER từng lượt thành công và trung bình theo mẫu

| File | WER lần 1 | WER lần 2 | WER lần 3 | WER trung bình các lượt thành công | Độ khác nhau giữa transcript thành công |
|---|---|---|---|---|---|
| sample-01.mp3 | 0/7 = 0% | null (503) | 0/7 = 0% | 0% (2 lượt) | Lần 1 và 3: 0 từ khác, giống cả nguyên văn |
| sample-02.mp3 | 0/8 = 0% | 0/8 = 0% | null (429) | 0% (2 lượt) | Lần 1 và 2: 0 từ khác, giống cả nguyên văn |
| sample-03.mp3 | null (429) | 0/7 = 0% | 0/7 = 0% | 0% (2 lượt) | Lần 2 và 3: 0 từ khác, giống cả nguyên văn |
| sample-04.mp3 | 0/5 = 0% | null (429) | null (429) | 0% (1 lượt) | Chưa đo được: chỉ 1 lượt thành công |
| sample-05.mp3 | null (429) | null (429) | null (429) | Không tính được (0 lượt) | Chưa đo được: không có transcript production |

Độ khác nhau ở đây là word edit distance giữa từng cặp transcript thành công sau cùng normalization của WER; không phải so với reference. Ba cặp có dữ liệu đều 0 edit; không có mẫu nào đủ 3/3 thành công để khẳng định ổn định cả ba lần. Nhận xét phát âm vẫn khác nhau giữa các lần dù transcript giống nhau.

### Bảng 15 lượt

`T/A` = input text/audio token; `C/H/Σ` = output hiển thị/thinking/tổng tất cả token, **không được bỏ H khi tính giá**. Dấu `—` nghĩa là API lỗi không trả usage/transcript, không phải 0 token được tính phí. Latency là HTTP đầy đủ gồm upload/nhận body; request bytes chỉ JSON body đã base64, không gồm HTTP/TLS headers.

| Mẫu.lần | HTTP | Transcript model | WER | Latency ms | Request bytes | T/A | C/H/Σ | Grammar/phát âm |
|---|---:|---|---|---:|---:|---|---|---|
| 01.1 | 200 | I would like a hot coffee please | 0% | 8086 | 171347 | 31/101 | 52/301/485 | G1 / P1 |
| 01.2 | 503 | — | null (HTTP lỗi) | 5988 | 171347 | — | — | — |
| 01.3 | 200 | I would like a hot coffee please | 0% | 14911 | 171347 | 31/101 | 68/469/669 | G1 / P2 |
| 02.1 | 200 | Yesterday I go to market with my friend | 0% | 28199 | 207187 | 31/122 | 180/525/858 | G2 / P3 |
| 02.2 | 200 | Yesterday I go to market with my friend | 0% | 4987 | 207187 | 31/122 | 187/622/962 | G2 / P4 |
| 02.3 | 429 | — | null (HTTP lỗi) | 467 | 207187 | — | — | — |
| 03.1 | 429 | — | null (HTTP lỗi) | 476 | 230739 | — | — | — |
| 03.2 | 200 | Excuse me, where is nearest bus station? | 0% | 6163 | 230739 | 31/135 | 135/477/778 | G3 / P5 |
| 03.3 | 200 | Excuse me, where is nearest bus station? | 0% | 5943 | 230739 | 31/135 | 153/574/893 | G3 / P6 |
| 04.1 | 200 | I play football on weekend | 0% | 4445 | 212307 | 31/125 | 141/422/719 | G4 / P7 |
| 04.2 | 429 | — | null (HTTP lỗi) | 510 | 212307 | — | — | — |
| 04.3 | 429 | — | null (HTTP lỗi) | 506 | 212307 | — | — | — |
| 05.1 | 429 | — | null (HTTP lỗi) | 439 | 190803 | — | — | — |
| 05.2 | 429 | — | null (HTTP lỗi) | 421 | 190803 | — | — | — |
| 05.3 | 429 | — | null (HTTP lỗi) | 434 | 190803 | — | — | — |

G1: model trả `grammarErrors=[]`. G2: giữ nguyên “go”, đề nghị “went” sau Yesterday; đồng thời gắn thiếu “the” trước market. G3: đề nghị thêm “the” trước nearest. G4: đề nghị “on weekends / on the weekend”. Đây là **đánh giá của model**, chưa phải ground truth do người học xác minh; riêng phát biểu “market luôn cần determiner” ở 02.1 quá tuyệt đối, cần xét ngữ cảnh/biến thể, không biến mọi gợi ý tự nhiên hơn thành lỗi chắc chắn. 05 không có kết quả đánh giá production; transcript chép lời nháp riêng không thay thế kết quả lỗi.

### Ổn định và độ trễ

| Mẫu | Thành công/3 | HTTP theo lần | Min/median/max ms **chỉ HTTP 200** | Khác transcript giữa các lần thành công |
|---|---|---|---|---|
| 01 | 2/3 | 200/503/200 | 8086 / 11498,5 / 14911 | 2 câu giống nguyên văn; thiếu lần 2 |
| 02 | 2/3 | 200/200/429 | 4987 / 16593 / 28199 | 2 câu giống nguyên văn; thiếu lần 3 |
| 03 | 2/3 | 429/200/200 | 5943 / 6053 / 6163 | 2 câu giống nguyên văn; thiếu lần 1 |
| 04 | 1/3 | 200/429/429 | 4445 / 4445 / 4445 | Chỉ 1 câu, chưa đo được ổn định |
| 05 | 0/3 | 429/429/429 | — | Chưa có transcript production |

Tổng **7/15 thành công (46,7%)**, **7 HTTP 429**, **1 HTTP 503**. 7 lượt HTTP 200 có min/median/max **4445 / 6163 / 28199 ms**. Các lỗi nhanh 421–510 ms không phải audio inference nhanh. N=7 thành công không đủ suy rộng p95; không mẫu nào có 3/3 thành công nên chưa thể kết luận ổn định đủ 3 lần. Ba mẫu có hai transcript thành công đều giống nhau, nhưng nhận xét phát âm thay đổi.

429 xác nhận bằng `QuotaFailure`: `GenerateRequestsPerDayPerProjectPerModel-FreeTier`, model `gemini-3.6-flash`, **quotaValue=20**; RetryInfo khoảng **10262–10282 giây** ở thời điểm lỗi. Đây là RPD, không phải RPM. Có 2 lượt 200 xen sau 429: giữ nguyên quan sát, không suy diễn quota phục hồi hay số lượt còn lại. 503 báo model high demand. Không tự chạy lại benchmark hay chờ reset hàng giờ; cần lên lịch lượt mới sau reset/nâng quota nếu muốn đủ 15 kết quả thành công.

### Nhận xét phát âm: audio thật, bằng chứng và bịa lỗi

Cả 7 lượt thành công đều nhận **MP3 thật** qua `inlineData`, không phải transcript text giả làm audio. Tuy nhiên **model nghe audio không đồng nghĩa mọi nhận xét đã được chứng minh**. Nhãn **A** bên dưới = model nêu quan sát cụ thể về từ/âm từ đầu vào audio; **G** = nhận xét chung không có bằng chứng cục bộ, chỉ nên coi như mẹo/nhận xét chung. Không mục nào đã được người nghe độc lập xác nhận hoặc đo forced alignment; không có timestamp/confidence chuẩn hóa.

| Mã / lượt | Nội dung model trả | Phân loại | Kết luận kiểm chứng |
|---|---|---|---|
| P1 / 01.1 | Nói rõ, pacing tự nhiên, stress chuẩn | G | Không từ/âm/mốc thời gian; không đủ làm bằng chứng phát âm tốt |
| P2 / 01.3 | Mild non-native accent ở độ tròn nguyên âm “hot”, “coffee” | A | Có từ cụ thể, nhưng mô tả mơ hồ; accent khác native không tự động là lỗi |
| P3 / 02.1 | /k/ trong market hơi mềm, vẫn dễ hiểu | A | Cần nghe lại đoạn market; chưa xác nhận /k/ có lỗi |
| P4 / 02.2 | market có non-rhotic vowel, âm tiết cuối ngắn, như “makit” | A | Khác trọng tâm P3 trên cùng byte audio; non-rhotic không tự nó sai; chưa xác nhận |
| P5 / 03.2 | nearest thiếu /t/, giống /ˈnɪərɪs/ | A | Đây là claim mạnh cần nghe/đối chiếu, chưa xác nhận; connected speech có thể giảm âm |
| P6 / 03.3 | Excuse nguyên âm đầu ngắn; nearest nguyên âm đầu clipped | A | Cùng audio với P5 nhưng không nhắc /t/; thay đổi nhận xét không chứng minh một bên bịa |
| P7 / 04.1 | /l/ football giảm/unreleased; /d/ weekend nhẹ/unreleased | A | “Unreleased /l/” thiếu mô tả rõ; /d/ unreleased có thể bình thường; chưa gắn nhãn lỗi người học |

**Trường hợp đã chứng minh model bịa lỗi phát âm: chưa xác minh**, không báo “0 lỗi bịa” như một phép đo đã hoàn tất. Các điểm cần người nghe phán định: /k/ vs “makit” ở 02, /t/ bị bỏ ở 03, nguyên âm hot/coffee và “unreleased /l/” ở 04. Đây là **ứng viên cần kiểm tra**, không phải sự kiện đã xác nhận. Không sử dụng chính output của model thứ hai hoặc reference văn bản để xác nhận âm vị model thứ nhất nghe đúng. WER đúng sau này cũng chỉ xác minh transcript, không đủ xác minh nhận xét âm học. Feedback phát âm Phase 1 chỉ nên là gợi ý có mức bất định, không chấm điểm/phạt XP.

### Reference đã được người dùng nghe và xác nhận

| File | reference (đã chép nguyên văn từ draft sau xác nhận) | referenceVerified |
|---|---|---|
| sample-01.mp3 | I would like a hot coffee please | true |
| sample-02.mp3 | yesterday i go to market with my friend | true |
| sample-03.mp3 | Excuse me where is nearest bus station | true |
| sample-04.mp3 | I play football on weekend | true |
| sample-05.mp3 | can I help you carry this box | true |

Draft fallback mất lần lượt **1718 / 1932 / 1706 / 1597 / 1931 ms**. Đây là prompt chép lời, model khác, **không thể so trực tiếp để kết luận fallback đánh giá audio tốt hơn primary**. Người dùng đã nghe lại và xác nhận cả 5 bản nháp đúng, không yêu cầu đổi từ nào.

**Web Speech: chưa xác minh** cho cả 5 file vì manifest không có `webSpeechTranscript`.

### Kết luận có điều kiện cho Phase 1

**Đáng làm một pilot Phase 1 thu gọn, nhưng chưa đủ cơ sở bật mặc định cho mọi người dùng với quota hiện tại.** Audio pipeline đã trả transcript và giữ một số lỗi ngữ pháp, body ~171–231KB; WER đã xác minh **0% trên 7 lượt thành công/4 mẫu**, còn mẫu 05 chưa có kết quả production, pronunciation chưa kiểm định. Median thành công 6,163s và max 28,199s không đạt mục tiêu feedback median <=5s của thiết kế cũ. Free Tier 20 RPD không đủ triển khai nhiều phiên: riêng 6 request/phiên đã giới hạn lý thuyết tối đa 3 phiên/project/ngày nếu không có lời chào, retry hoặc traffic khác; đây là phép chia hạn mức, không phải headroom thực tế còn lại.

Model ứng viên để pilot đánh giá audio: **pin `gemini-3.6-flash`** sau khi xác nhận quota đủ, vì đó là model thực trả ở phép đo production; không tiếp tục giả định alias 3.5 là một model khác. Chưa benchmark evaluation trên model nào khác nên không tuyên bố đây là model tốt nhất. Fallback 3.5 Flash-Lite mới chỉ thử chép lời, cần benchmark cùng prompt nếu muốn chọn để feedback rẻ/nhanh hơn.

Timeout đề xuất để pilot: **35 giây cho một inference, 40 giây tổng BE, client 50 giây** (upload/gateway cần cấu hình tương ứng), giữ browser TTS để không cộng thêm server TTS 2,9–4,1s. Đây là ngân sách khởi đầu dựa max thành công 28,199s, không SLA/p95. Không retry tự động 429 ngày; 503 cho người học thử lại với idempotency và ngân sách còn đủ, không lặp nhiều inference trong cùng deadline 40s. 5s hiện tại chỉ bao được 2/7 response thành công quan sát; chưa chạy mô phỏng timeout/cancel nên không khẳng định tỷ lệ thành công nếu đổi deadline.

**Chi phí 6 lượt từ usage audio thật:** 7 response thành công tổng input **1058** (= text **217** + audio **841**), candidate output **916**, thinking **3390**, total **5364**. Giá Standard [3.6 Flash](https://aistudio.google.com/docs/pricing#gemini-3.6-flash) kiểm tra 13/11/2026: $0,75/1M input, $3,75/1M output **gồm thinking** tới 31/12/2026. Bảy request thành công tương đương **$0,016941** theo list price; ngoại suy 6 lượt từ trung bình usage thành công = **$0,01452086** cho inference audio/feedback, min–max theo một request đo được nhân 6 là **$0,0085365–$0,018891** (không phải confidence interval). Cộng 6 câu Flash TTS ngắn từ lần đo trước thì khoảng **$0,01853986**, nhưng Phase 1 thu gọn dùng browser TTS nên chưa thêm server TTS.

Đây là **dự toán theo usage thật + list price**, chưa phải khoản tiền billing đã trừ; không gán usage=0 cho 8 response lỗi không trả usage. Benchmark chỉ yêu cầu transcript/grammar/pronunciation, **chưa sinh aiReply + feedback một dòng + 3 gợi ý, chưa gửi lịch sử 6 lượt**, không gồm retry, lời chào, tổng kết, hạ tầng hoặc request tạo draft. Vì vậy tổng giá phiên Phase 1 thực tế vẫn **chưa xác minh**; cần đo đúng payload pilot. Với luật giá công khai hiện tại từ 01/01/2027 rate input/output tăng gấp đôi; tính lại nếu triển khai sau mốc đó.

**Phase 1 thu gọn:** chỉ push-to-talk + audio-turns endpoint + `conversation_audio_attempts` + feedback một dòng + 3 gợi ý + sửa đường ghi activity khi hết cap. Goals, corrections, flashcard và XP ledger chuyển Phase 2. Chi tiết và công sức đã cập nhật trong [thiết kế](voice-phase-0.3-design.md#phạm-vi-phase-1-đã-thu-gọn-theo-yêu-cầu-mới). Chưa viết code Phase 1.

## Kết quả thực tế

| Hạng mục | Kết quả | Giới hạn kết luận |
|---|---|---|
| 5 mẫu audio người học Việt | **5/5 MP3, 5/5 reference người dùng xác minh** | Mẫu 05 chưa có transcript production thành công |
| Audio × 3 lần/mẫu | **15 request, 7 thành công, 7×429, 1×503** | WER=0% trên 7 lượt thành công; 8 lượt lỗi WER=null |
| Web Speech cùng audio | **0/5** | **Chưa xác minh**; không lấy TTS hay đọc lại câu làm cùng mẫu |
| Gemini Flash TTS | **3/3 HTTP 200** | Có audio thật; chưa đánh giá nghe bởi người thật |
| Gemini Pro TTS | **1 request, HTTP 429** | Lỗi chỉ rõ Free Tier input TPM/RPM/RPD có limit 0; không retry |
| Google Cloud TTS | **1 request, HTTP 401** | Endpoint trả `CREDENTIALS_MISSING`: yêu cầu OAuth2/principal, key hiện tại không dùng được |
| Độ trễ trọn lượt hiện tại từ log | **Chưa xác minh** | Log backend không có chuỗi STT → API → TTS cùng lượt |

Script `tests/experiments/voice_probe.py` chạy tách biệt production, Python stdlib, key đọc từ environment hoặc `LeLa_BE/.env`, gửi header `x-goog-api-key`, timeout thí nghiệm 90 giây, không tự retry. Không sửa timeout production. Thời gian đo bằng `perf_counter`, từ trước gọi HTTP tới đọc hết body. Không phải time-to-first-byte, không bao gồm phát loa, không gồm TLS/header bytes trong request size.

Kết quả API lưu cục bộ trong `tests/experiments/private-results/tts.json`; audio PCM cũng ở đó, đều bị gitignore. Timestamp của lần đo là `2026-11-13T04:52:02.696150+00:00` (11:52:02 +07). Dữ liệu raw không commit. Các số tổng hợp bên dưới được chép từ lần chạy thật; không phải dữ liệu test/mock. Không chạy tải/concurrency test hay dò quota bằng cách cố gọi cho hết hạn mức.

## TTS server

Câu đầu vào: `Say clearly: Hello! What would you like to drink today?`
Model `gemini-2.5-flash-preview-tts`, voice `Kore`, REST `generateContent`, output AUDIO.

| Lần | HTTP | Toàn bộ HTTP (ms) | JSON body gửi (byte) | Audio trả (byte) | Input text token | Output audio token |
|---|---:|---:|---:|---:|---:|---:|
| 1 | 200 | 3659 | 232 | 131086 | 13 | 68 |
| 2 | 200 | 4120 | 232 | 121486 | 13 | 63 |
| 3 | 200 | 2917 | 232 | 131086 | 13 | 68 |

Trung bình **3565,3 ms**, median **3659 ms**, min–max **2917–4120 ms**, khoảng dao động **1203 ms**. N=3 quá nhỏ để suy rộng p95, độ ổn định sản xuất hoặc quota còn lại. MIME thực tế `audio/L16;codec=pcm;rate=24000`; nếu giải mã mono 16-bit/24kHz, payload tương đương khoảng 2,53–2,73 giây. Không chấm chất lượng bằng suy luận từ kích thước; tự nhiên, dễ nghe, đọc đúng và hợp người học Việt: **chưa xác minh**, cần nghe blind review.

Pro `gemini-2.5-pro-preview-tts`: 378 ms, body 232 byte, HTTP 429, không có audio.
Cloud TTS: 97 ms, body 142 byte, HTTP 401, không có audio. Hai số này là **latency lỗi**, không phải latency sinh giọng nói.
GET models: HTTP 200, 1318 ms. Liệt kê model không chứng minh quota của model đó.

Kết luận: Flash TTS dùng được với key hiện tại nhưng riêng bước này đã thêm khoảng **2,9–4,1 giây**. Chưa đủ bằng chứng chọn làm mặc định. Đề xuất khởi đầu dùng browser TTS và cho chọn server TTS khi thử nghe/latency đạt yêu cầu. Không chọn Pro với quota hiện tại; Cloud TTS cần cấu hình xác thực riêng.

## Giá, quota và phiên 6 lượt

Phân biệt **bảng giá công khai** và **chi phí bị tính trên tài khoản**. Chưa truy cập billing/AI Studio project; khoản tiền thật bị trừ và quota Flash TTS/audio còn lại: **chưa xác minh**. Không suy luận quota từ các con số từng xuất hiện trong memory/audit.

Theo [bảng giá Google](https://aistudio.google.com/docs/pricing#gemini-2.5-flash-preview-tts), Flash TTS Standard: input text **$0,50/1M token**, output audio **$10/1M token**. Tính trên usage đo được: một câu khoảng **$0,0006365–$0,0006865** theo paid list price. Sáu câu cùng độ dài, không retry/cache/lời chào: **$0,003819–$0,004119**, trung bình **$0,004019** cho **riêng TTS**. Đây là ngoại suy có điều kiện; câu dài hơn sẽ khác. Không đồng nhất $0,004019 với tổng tiền một phiên và không khẳng định free tier thực tế đã miễn phí.

Audio input cấu hình `gemini-3.5-flash`, fallback `gemini-flash-lite-latest`. **Đã xác minh** route trả `gemini-3.6-flash` trên 7 request audio thành công; lượt draft fallback trả `gemini-3.5-flash-lite`. Giá và ngoại suy audio từ usage thật nằm ở phần kết luận bên trên. Chưa thay cấu hình production.

**Tổng chi phí thực tế phiên 6 lượt: chưa xác minh**, dù đã có usage audio đo thật, vì chưa chạy payload hội thoại đầy đủ với lịch sử tăng dần, aiReply/3 gợi ý, retry và billing thật. Công thức tổng quát:

`C_session = Σ(i=1..6) [input_audio_tokens_i × audio_rate + input_text/context_tokens_i × text_rate + billed_output/thinking_tokens_i × output_rate] / 1e6 + C_TTS + C_greeting/summary/retry + storage/egress`.

Nếu tài liệu model không tách modality price thì dùng rate chung đã xác nhận, tránh đếm audio token hai lần. Dùng ngoại suy **$0,01452086** từ usage audio đo được bên trên thay cho ví dụ token giả định của báo cáo cũ; vẫn chưa dùng làm cam kết chi phí phiên có context đầy đủ.

[Rate limits Google](https://aistudio.google.com/docs/rate-limits): áp dụng theo project, phụ thuộc model/tier; RPD reset theo Pacific, khác quota sản phẩm/XP tính theo ngày Việt Nam. Pro TTS bị chặn ở hạn mức 0; audio model thực `gemini-3.6-flash` đã xác nhận **Free Tier RPD=20** qua 429. RPM/TPM audio, quota Flash TTS/fallback còn lại và giá Google Cloud TTS áp dụng cho tài khoản: **chưa xác minh**.

## Log hiện tại và API key

`python tests/experiments/inspect_voice_logs.py` kiểm tra `LeLa_BE/global_error.log`:

- File **5.809.463 byte**; số lần xuất hiện key hiện tại: **0**; chuỗi query `[?&]key=`: **0**.
- Số dòng VoiceAiService có latency/elapsed/`Nms`: **0**. Chưa có log FE lưu trên đĩa nối được cùng lượt.
- Không có số đo thật cho thời gian chờ im lặng, Gemini, TTS và tổng lượt hiện tại. Không lấy dòng `0ms` trong surefire (mock) làm kết quả production.

Các số **1200 ms** autocommit, **+800 ms** câu chưa xong, **50 ms** trước speak, **400 ms** echo guard là cấu hình đọc từ source, **không phải phép đo**. Ngưỡng **8 giây** gợi ý im lặng là hành vi khác autocommit, không được thay thế 1200ms bằng 8s một cách máy móc.

Hai commit nhỏ: `8061bea` (streak), `228fe32` (key header). Test HTTP cục bộ kiểm tra cả generate/stream, URL không có key, header đúng, log và stack trace không có key ngay cả khi server giả lập echo key. Streaming cũng dùng đúng endpoint `:streamGenerateContent?alt=sse` thay cho URL ghép query hai lần. Log response lỗi được che key. Không khẳng định đã kiểm tra được log bên proxy/APM/hệ thống bên ngoài.

Validation lần sửa nhỏ trước: **17 Java tests pass, 0 skip/fail/error** (Aggregation 3, GeminiClient 1, VoiceAiService 10, Finalizer 3); wrapper repo lỗi `Cannot index into a null array`, đã dùng Maven 3.9.16 có sẵn, không sửa build config. Lượt hiện tại chỉ sửa script/tài liệu, **4 Python safety tests pass**, gồm gate cả 5 reference và bảo đảm tạo draft không sửa reference/không đánh dấu verified. Không chạy lại Java vì không đổi production. Chưa commit bất cứ thay đổi lượt hiện tại theo yêu cầu mới nhất.

## Live API — chỉ ghi nhận Phase 3

[Gemini Live API](https://aistudio.google.com/docs/live-api) hỗ trợ audio liên tục, transcription và ngắt lời; có [WebSocket với ephemeral token](https://aistudio.google.com/docs/live-api/get-started-websocket). Khả thi về giao thức theo tài liệu; **latency, giá/quota và chất lượng trên project này chưa xác minh**. Chưa mở kết nối Live, chưa triển khai. Phase 3 phải đánh giá codec PCM/resample, VAD/barge-in, reconnect, backpressure, token/session expiry, server ownership và chi phí audio/context liên tục. Không đưa API key dài hạn vào FE.

## Trạng thái sau xác minh reference và phần còn thiếu

1. **Đã hoàn tất:** người dùng nghe 5 MP3 và xác nhận cả 5 draft đúng; đã chép sang `reference`, đặt cả 5 `referenceVerified=true`, giữ draft làm lịch sử. Không commit audio/manifest/raw response.
2. **Đã hoàn tất:** chạy `python tests/experiments/score_audio_wer.py` từ **kết quả HTTP đã lưu**, không gọi Gemini lại và không tính draft fallback vào production. HTTP lỗi để null WER; bảng kết quả và độ khác giữa các lần đã cập nhật bên trên.
3. Web Speech tiếp tục ghi **chưa xác minh** theo yêu cầu người dùng, không giả lập engine hay lấy draft Gemini thay thế.
4. Nhận xét phát âm cần người nghe đối chiếu; ghi claim nào được xác nhận/sai, không dùng WER để quyết định lỗi âm vị. Nếu muốn đủ 15 kết quả thành công, chạy đợt mới riêng sau khi quota cho phép, không ghi đè lần đo lỗi hiện tại.
5. Thu log runtime FE/BE cùng phiên có mốc stop-speaking/final-STT/send/AI-response/TTS-onstart/onend và correlation ID. Chưa sửa telemetry production ở Phase 0; có thể dùng DevTools performance/network cùng log browser và BE. Nếu mốc thiếu thì giữ chưa xác minh.

**Điểm dừng:** đã có 5 bản thu, 5 reference người dùng xác minh, chạy 15 request và tính WER từ 7 response thành công; chưa đủ 3 kết quả thành công/mẫu vì quota/503. Đối chiếu Web Speech, kiểm chứng pronunciation/nghe TTS, billing project và trace trọn lượt hiện tại còn **chưa xác minh**. Chưa viết code Phase 1; báo cáo thiết kế có điều kiện không thay thế phần xác minh còn thiếu.
