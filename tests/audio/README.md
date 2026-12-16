# Audio riêng tư cho Phase 0.2

Ở lần kiểm kê đầu 2026-11-13 chưa có mẫu; lượt tiếp theo đã có 5 MP3 và manifest.
Đặt đúng 5 bản thu ngắn (khoảng 5–15 giây), tên sample-01.wav … sample-05.wav
(cũng hỗ trợ .webm, .mp3, .m4a, .ogg). Giọng người học Việt thật, không dùng TTS thay thế.
Gợi ý câu: gọi cà phê; kể việc hôm qua; hỏi đường; nêu sở thích; đề nghị giúp đỡ.
Giữ cả câu đúng và lỗi tự nhiên. Không nói tên, số điện thoại hay thông tin riêng tư.

Manifest.json (file riêng tư, không commit) là mảng đúng 5 object:
`{"file":"sample-01.mp3","reference":"câu do người dùng sửa tay","referenceDraft":"bản chép lời nháp Gemini","referenceVerified":false}`.
`referenceDraft` chỉ là gợi ý, không dùng tính WER. Không chép draft sang `reference`
hoặc đặt true trước khi người dùng gửi lại câu đã sửa tay. Giữ nguyên lỗi ngữ pháp,
từ lặp, filler; không tự viết lại câu cho đẹp. Chỉ chạy `score_audio_wer.py` sau khi
cả 5 file có `referenceVerified=true` và reference thật không rỗng/placeholder.
Gate WER không ngăn chạy probe audio; có thể tính WER từ response đã lưu sau khi duyệt,
không cần gọi API lại. Không commit bất cứ thay đổi lượt tạo draft này.
Không sửa ngữ pháp trong reference. Web Speech phải dùng chính file đó qua audio track
nếu trình duyệt hỗ trợ, hoặc virtual microphone; không đọc lại câu và coi là cùng mẫu.
Ghi thêm phiên bản Chrome, OS, ngôn ngữ en-US, cách cấp audio và thời điểm đo.
Nếu chưa đo Web Speech, bỏ trường `webSpeechTranscript`; báo cáo ghi “chưa xác minh”.

Audio, manifest, transcript và kết quả thô bị gitignore mặc định.
