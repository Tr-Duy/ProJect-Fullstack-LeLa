import React, { useState, useEffect, useMemo, useRef } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { Button, message, Checkbox } from 'antd';
import { Sparkles, Mic, Zap, Clock, ShieldCheck, ArrowRight } from 'lucide-react';
import { useAuth } from '../../../shared/providers/AuthProvider';
import { voiceConversationApi } from '../api/voice-conversation.api';
import { VoiceCallRoom } from '../components/VoiceCallRoom';
import { VoiceReportModal } from '../components/VoiceReportModal';
import { mergeSessionReview } from '../hooks/voiceReportReview';
import type { VoiceReportResponse, VoiceStartResponse, VoiceTurnResponse } from '../api/voice-conversation.api';

export const VoiceConversationPage: React.FC = () => {
  const queryClient = useQueryClient();
  const { refreshUser } = useAuth();
  // Mặc định luôn đồng ý Micro để người dùng không bị chặn
  const [micConsentAccepted, setMicConsentAccepted] = useState(true);
  const [selectedScenarioSlug, setSelectedScenarioSlug] = useState<string>('');
  const [activeSession, setActiveSession] = useState<VoiceStartResponse | null>(null);
  const [reportModalVisible, setReportModalVisible] = useState(false);
  const [finalReport, setFinalReport] = useState<VoiceReportResponse | null>(null);
  const sessionReviews = useRef<VoiceTurnResponse[]>([]);

  const invalidateAll = () => {
    queryClient.invalidateQueries({ queryKey: ['voice-conversation', 'status'] });
    queryClient.invalidateQueries({ queryKey: ['daily-activity', 'today'] });
    queryClient.invalidateQueries({ queryKey: ['daily-activity', 'history'] });
    queryClient.invalidateQueries({ queryKey: ['profile'] });
    queryClient.invalidateQueries({ queryKey: ['auth', 'me'] });
    refreshUser();
  };

  // Lấy trạng thái hội thoại
  const { data: statusResp, isLoading: isStatusLoading } = useQuery({
    queryKey: ['voice-conversation', 'status'],
    queryFn: voiceConversationApi.getStatus,
  });

  // Lấy danh sách kịch bản
  const { data: scenariosResp, isLoading: isScenariosLoading } = useQuery({
    queryKey: ['voice-conversation', 'scenarios'],
    queryFn: voiceConversationApi.getScenarios,
  });

  const status = (statusResp?.data as any)?.data || statusResp?.data;
  const scenarios = useMemo(() => {
    const raw = (scenariosResp?.data as any)?.data || scenariosResp?.data;
    return Array.isArray(raw) ? raw : [];
  }, [scenariosResp?.data]);

  const startBlockedReason = !status
    ? isStatusLoading ? 'Đang kiểm tra điều kiện bắt đầu...' : 'Không tải được trạng thái hội thoại.'
    : status.canStart === false
      ? status.canStartReason || status.quotaReason || 'Gói hiện tại chưa cho phép bắt đầu buổi hội thoại.'
      : status.unlocked === false
        ? 'Bạn cần học đủ 20 thẻ REVIEW để mở khóa hội thoại.'
        : status.hasInProgressSession
          ? 'Bạn đang có một buổi hội thoại chưa kết thúc.'
          : scenarios.length === 0
            ? 'Chưa có tình huống phù hợp với trình độ và chủ đề bộ thẻ đã học.'
            : !selectedScenarioSlug ? 'Hãy chọn một tình huống để tiếp tục.' : null;

  // Tự động chọn kịch bản đầu tiên ngay khi tải trang xong
  useEffect(() => {
    if (scenarios.length > 0 && !selectedScenarioSlug) {
      setSelectedScenarioSlug(scenarios[0].slug);
    }
  }, [scenarios, selectedScenarioSlug]);

  // Bắt đầu phiên hội thoại
  const startMutation = useMutation({
    mutationFn: (slugOverride?: string) =>
      voiceConversationApi.startSession(slugOverride || selectedScenarioSlug || undefined),
    onSuccess: (res: { data: VoiceStartResponse }) => {
      setActiveSession(res.data);
      sessionReviews.current = [];
      message.success('Đã kết nối cuộc gọi với AI thành công!');
      queryClient.invalidateQueries({ queryKey: ['voice-conversation', 'status'] });
    },
    onError: (err: any) => {
      message.error(err.response?.data?.message || 'Không thể bắt đầu phiên thoại.');
    },
  });

  // Kết thúc phiên và lấy báo cáo
  const finishMutation = useMutation({
    mutationFn: () => {
      if (!activeSession) return Promise.reject(new Error('No active session'));
      return voiceConversationApi.finishSession(activeSession.publicId);
    },
    onSuccess: (res: { data: VoiceReportResponse }) => {
      setFinalReport(mergeSessionReview(res.data, sessionReviews.current));
      setReportModalVisible(true);
      setActiveSession(null);
      invalidateAll();
    },
    onError: (err: any) => {
      console.error('[VoiceConversationPage] finishMutation error:', err);
      const msg =
        err.response?.data?.message ||
        (err.response ? `Lỗi máy chủ (${err.response.status})` : err.message) ||
        'Lỗi kết thúc phiên thoại.';
      message.error(msg);
    },
  });

  // Gửi đánh giá độ khó và cập nhật cấp độ
  const feedbackMutation = useMutation({
    mutationFn: (fb: 'HARD' | 'COMFORTABLE' | 'EASY') => {
      const publicId = finalReport?.publicId;
      if (!publicId) return Promise.reject(new Error('Không tìm thấy mã phiên báo cáo'));
      return voiceConversationApi.submitFeedback(publicId, fb);
    },
    onSuccess: (res: { data: VoiceReportResponse }) => {
      setFinalReport(res.data);
      invalidateAll();
      setReportModalVisible(false);
      message.success('Đã ghi nhận độ khó và cập nhật cấp độ!');
    },
    onError: (err: any) => {
      console.error('[VoiceConversationPage] feedbackMutation error:', err);
      const msg =
        err.response?.data?.message ||
        (err.response ? `Lỗi máy chủ (${err.response.status})` : err.message) ||
        'Lỗi ghi nhận độ khó.';
      message.error(msg);
    },
  });

  // Hủy phiên (Abandon)
  const abandonMutation = useMutation({
    mutationFn: () => {
      if (!activeSession) return Promise.reject(new Error('No active session'));
      return voiceConversationApi.abandonSession(activeSession.publicId);
    },
    onSuccess: () => {
      setActiveSession(null);
      message.info('Đã hủy phiên hội thoại.');
      invalidateAll();
    },
  });

  const handleStart = () => {
    // Tự động gán kịch bản đầu tiên nếu chưa chọn
    let slugToUse = selectedScenarioSlug;
    if (!slugToUse && scenarios.length > 0) {
      slugToUse = scenarios[0].slug;
      setSelectedScenarioSlug(slugToUse);
    }
    // Mặc định luôn bật quyền micro
    if (!micConsentAccepted) {
      setMicConsentAccepted(true);
    }
    startMutation.mutate(slugToUse || undefined);
  };

  const handleFinish = (reviews?: VoiceTurnResponse[]) => {
    sessionReviews.current = reviews || [];
    finishMutation.mutate();
  };

  const handleFeedback = (fb: 'HARD' | 'COMFORTABLE' | 'EASY') => {
    feedbackMutation.mutate(fb);
  };

  if (isStatusLoading) {
    return (
      <div className="min-h-[60vh] flex items-center justify-center">
        <div className="animate-spin rounded-full h-10 w-10 border-b-2 border-orange-500"></div>
      </div>
    );
  }

  // Màn hình cuộc gọi đang diễn ra
  if (activeSession) {
    return (
      <div className="py-6 px-4">
        <VoiceCallRoom
          sessionData={activeSession}
          onFinishSession={handleFinish}
          onAbandonSession={() => abandonMutation.mutate()}
        />
        <VoiceReportModal
          visible={reportModalVisible}
          report={finalReport}
          onFeedback={handleFeedback}
          onClose={() => setReportModalVisible(false)}
          isSubmitting={feedbackMutation.isPending}
        />
      </div>
    );
  }

  // Màn hình Lobby
  return (
    <div className="max-w-4xl mx-auto py-8 px-4 space-y-8">
      {/* Banner Giới Thiệu */}
      <div className="bg-gradient-to-r from-orange-500 via-amber-500 to-orange-600 border-2 border-orange-400 rounded-3xl p-8 text-white shadow-xl shadow-orange-500/20 relative overflow-hidden">
        <div className="relative z-10 max-w-xl space-y-3">
          <div className="inline-flex items-center gap-2 px-3 py-1 bg-white/20 text-white rounded-full text-xs font-black border border-white/30 backdrop-blur-sm">
            <Sparkles className="w-4 h-4 text-amber-200" />
            AI Voice Conversation
          </div>
          <h1 className="text-3xl md:text-4xl font-black text-white" style={{ color: '#ffffff' }}>
            Hội Thoại Giọng Nói Tương Tác Với AI
          </h1>
          <p className="text-orange-50 text-sm leading-relaxed font-medium">
            Luyện phản xạ đàm thoại thời gian thực bằng giọng nói tiếng Anh. AI sẽ đóng vai các tình huống đời sống thực tế, sửa lỗi ngữ pháp và tăng cấp độ theo năng lực của bạn.
          </p>
        </div>
      </div>

      {/* Trạng thái phòng hội thoại luôn mở khóa */}
      <div className="space-y-6">
        {/* Thông số Dashboard nhỏ */}
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
          <div className="bg-white p-5 rounded-2xl border-2 border-slate-200 shadow-sm flex items-center gap-4">
            <div className="w-12 h-12 bg-orange-50 text-orange-600 rounded-xl flex items-center justify-center flex-shrink-0">
              <Sparkles className="w-6 h-6" />
            </div>
            <div>
              <span className="text-xs font-bold text-slate-400 ">Level Hiện Tại</span>
              <div className="text-2xl font-black text-slate-800">{status?.currentLevel || 200}</div>
            </div>
          </div>

          <div className="bg-white p-5 rounded-2xl border-2 border-slate-200 shadow-sm flex items-center gap-4">
            <div className="w-12 h-12 bg-amber-50 text-amber-600 rounded-xl flex items-center justify-center flex-shrink-0">
              <Zap className="w-6 h-6 fill-amber-400" />
            </div>
            <div>
              <span className="text-xs font-bold text-slate-400 ">Lượt Còn Lại Hôm Nay</span>
              <div className="text-2xl font-black text-slate-800">
                {status?.remainingQuota === -1
                  ? 'Chưa cấu hình hạn mức'
                  : Number.isFinite(status?.remainingQuota)
                    ? `${status.remainingQuota} lượt`
                    : '—'}
              </div>
            </div>
          </div>

          <div className="bg-white p-5 rounded-2xl border-2 border-slate-200 shadow-sm flex items-center gap-4">
            <div className="w-12 h-12 bg-orange-50 text-orange-600 rounded-xl flex items-center justify-center flex-shrink-0">
              <Clock className="w-6 h-6" />
            </div>
            <div>
              <span className="text-xs font-bold text-slate-400 ">Phiên Đã Hoàn Thành</span>
              <div className="text-2xl font-black text-slate-800">{status?.totalSessions || 0} buổi</div>
            </div>
          </div>
        </div>

        {/* Chọn Kịch Bản */}
        <div className="bg-white border-2 border-slate-200 rounded-3xl p-6 shadow-sm space-y-4">
          <h2 className="text-lg font-black text-slate-800">Chọn Tình Huống Giao Tiếp</h2>
          {isScenariosLoading ? (
            <div className="py-8 text-center text-slate-400 text-sm">
              <div className="animate-spin rounded-full h-8 w-8 border-b-2 border-orange-500 mx-auto mb-2"></div>
              Đang tải danh sách tình huống...
            </div>
          ) : scenarios.length === 0 ? (
            <div className="p-6 text-center text-slate-500 bg-slate-50 rounded-2xl border border-dashed border-slate-300">
              Chưa có tình huống hội thoại nào khả dụng cho cấp độ này.
            </div>
          ) : (
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              {scenarios.map((sc: any) => {
                const isSelected = selectedScenarioSlug === sc.slug;
                return (
                  <button
                    type="button"
                    key={sc.id}
                    onClick={() => setSelectedScenarioSlug(sc.slug)}
                    aria-pressed={isSelected}
                    className={`w-full p-4 text-left rounded-2xl border-2 cursor-pointer transition-all ${
                      isSelected
                        ? 'border-orange-500 bg-orange-50/60 shadow-md ring-2 ring-orange-400/20'
                        : 'border-slate-200 hover:border-orange-200 bg-slate-50/30'
                    }`}
                  >
                    <div className="flex items-center justify-between mb-1">
                      <h3 className="font-bold text-slate-800 text-sm">{sc.title}</h3>
                      <span className="text-[10px] font-bold px-2 py-0.5 rounded-full bg-slate-200 text-slate-600">
                        Level {sc.levelMin}-{sc.levelMax}
                      </span>
                    </div>
                    <p className="text-xs text-slate-500 line-clamp-2">{sc.description}</p>
                    {sc.topicName && (
                      <span className="inline-flex mt-2 text-[11px] font-semibold px-2 py-0.5 rounded-full bg-amber-50 text-amber-800">
                        {sc.topicName}
                      </span>
                    )}
                    <div className="text-[11px] text-orange-600 font-semibold mt-2">
                      Vai của bạn: {sc.userRole}
                    </div>
                  </button>
                );
              })}
            </div>
          )}
        </div>

        {/* Quyền Riêng Tư & Micro */}
        <div className="bg-slate-50 border-2 border-slate-200 rounded-3xl p-5 space-y-3">
          <div className="flex items-start gap-3">
            <ShieldCheck className="w-5 h-5 text-orange-600 flex-shrink-0 mt-0.5" />
            <div className="text-xs text-slate-600 leading-relaxed space-y-1">
              <p className="font-bold text-slate-800">Cam kết bảo mật & Quyền riêng tư Micro:</p>
              <p>
                LeLa sử dụng công nghệ nhận diện giọng nói trực tiếp từ trình duyệt để hỗ trợ bạn luyện nói. Máy chủ LeLa cam kết <strong>không thu thập và không lưu lại file ghi âm giọng nói</strong> của bạn.
              </p>
              <p className="text-slate-400">
                Lưu ý: Dịch vụ nhận diện giọng nói của hãng trình duyệt (như Google trên Chrome) có thể xử lý âm thanh theo chính sách quyền riêng tư của họ.
              </p>
            </div>
          </div>

          <div className="pt-2 border-t border-slate-200">
            <Checkbox
              checked={micConsentAccepted}
              onChange={(e) => setMicConsentAccepted(e.target.checked)}
              className="font-bold text-xs text-slate-700"
            >
              Tôi đã hiểu và đồng ý cho phép sử dụng Micro cho buổi hội thoại này.
            </Checkbox>
          </div>
        </div>

        {/* Nút Bắt Đầu — Không bao giờ bị disabled */}
        <div className="sticky bottom-0 z-30 text-center pt-3 pb-3 bg-[var(--bg)]/95 backdrop-blur-sm">
          <Button
            type="primary"
            size="large"
            loading={startMutation.isPending}
            disabled={Boolean(startBlockedReason) || isStatusLoading || isScenariosLoading}
            onClick={handleStart}
            className="rounded-2xl font-black bg-orange-600 hover:bg-orange-700 h-14 px-10 text-lg shadow-lg shadow-orange-600/30 flex items-center gap-3 mx-auto text-white border-none cursor-pointer"
          >
            <Mic className="w-5 h-5" />
            Bắt Đầu Cuộc Gọi Với AI
            <ArrowRight className="w-5 h-5" />
          </Button>
          {startBlockedReason && (
            <p className="mt-2 text-sm font-semibold text-slate-600" role="status">
              {startBlockedReason}
            </p>
          )}
        </div>
      </div>

      {/* Modal Báo Cáo */}
      <VoiceReportModal
        visible={reportModalVisible}
        report={finalReport}
        onFeedback={handleFeedback}
        onClose={() => setReportModalVisible(false)}
        isSubmitting={feedbackMutation.isPending}
      />
    </div>
  );
};
