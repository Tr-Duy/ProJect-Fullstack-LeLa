import { useState } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { Plus, Edit2, Trash2, Upload, Search, Filter } from 'lucide-react';
import { quizzesApi } from '../api/quizzes.api';
import { useDeckOptions } from '../../study-content/hooks/useDeckOptions';
import { examTypesApi } from '../../master-data/api/exam-types.api';
import { useNavigate } from 'react-router-dom';
import { message, Modal as AntdModal } from 'antd';
import { Button } from '../../../shared/components/ui/Button';

const QUIZ_CATEGORY_MAP: Record<string, string> = {
  NORMAL: 'ThĂ´ng thÆ°á»ng',
  PLACEMENT: 'Kiá»ƒm tra Ä‘áº§u vĂ o',
  FINAL: 'Kiá»ƒm tra káº¿t thĂºc',
  LEVEL_UP: 'Kiá»ƒm tra thÄƒng cáº¥p',
  FINAL_LEVEL: 'Thi káº¿t thĂºc trĂ¬nh Ä‘á»™',
  DECK_TEST: 'BĂ i thi chá»§ Ä‘á»',
};

export function QuizzesAdminPage() {
  const queryClient = useQueryClient();
  const navigate = useNavigate();

  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(20);
  const [selectedLevelId, setSelectedLevelId] = useState<string>('ALL');
  const [selectedDifficulty, setSelectedDifficulty] = useState<string>('ALL');
  const [searchQuery, setSearchQuery] = useState('');

  const { data: examTypesData } = useQuery({
    queryKey: ['admin-exam-types'],
    queryFn: () => examTypesApi.getAll(),
  });

  const toeicId = examTypesData?.[0]?.id;

  const { data: levelsData } = useQuery({
    queryKey: ['admin-levels', toeicId],
    queryFn: () => examTypesApi.getLevels(Number(toeicId)),
    enabled: !!toeicId,
  });

  const { decks } = useDeckOptions();

  const { data, isLoading } = useQuery({
    queryKey: ['admin-quizzes', page, pageSize, selectedLevelId, selectedDifficulty, searchQuery],
    queryFn: () => quizzesApi.getAll({
      page,
      size: pageSize,
      levelId: selectedLevelId !== 'ALL' ? Number(selectedLevelId) : undefined,
      difficulty: selectedDifficulty !== 'ALL' ? selectedDifficulty as any : undefined,
      search: searchQuery.trim() || undefined,
    }),
    placeholderData: (prev) => prev,
  });

  const pageData = data?.data;
  const totalElements = pageData?.totalElements ?? 0;
  const totalPages = pageData?.totalPages ?? 1;

  const deleteMutation = useMutation({
    mutationFn: (id: number) => quizzesApi.delete(id),
    onSuccess: () => {
      message.success('XĂ³a bĂ i kiá»ƒm tra thĂ nh cĂ´ng');
      queryClient.invalidateQueries({ queryKey: ['admin-quizzes'] });
    },
    onError: (err: any) => message.error(err.response?.data?.message || 'CĂ³ lá»—i xáº£y ra'),
  });

  const saveMutation = useMutation({
    mutationFn: (values: any) => quizzesApi.create(values),
    onSuccess: () => {
      message.success('Import JSON bĂ i kiá»ƒm tra thĂ nh cĂ´ng');
      queryClient.invalidateQueries({ queryKey: ['admin-quizzes'] });
    },
    onError: (err: any) => message.error(err.response?.data?.message || 'CĂ³ lá»—i xáº£y ra khi import'),
  });

  const handleImportJson = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;

    const reader = new FileReader();
    reader.onload = async (e) => {
      try {
        const json = JSON.parse(e.target?.result as string);
        saveMutation.mutate(json);
      } catch (err) {
        message.error('File JSON khĂ´ng há»£p lá»‡');
      }
    };
    reader.readAsText(file);
    e.target.value = '';
  };

  return (
    <div className="max-w-7xl">
      <div className="flex flex-col md:flex-row justify-between items-start md:items-center mb-6 gap-4">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-gray-900">Quáº£n LĂ½ BĂ i Kiá»ƒm Tra (Quizzes)</h1>
          <p className="text-sm text-gray-500 mt-1">
            Tá»•ng sá»‘: <span className="font-bold text-gray-800">{totalElements}</span> bĂ i kiá»ƒm tra trong há»‡ thá»‘ng
          </p>
        </div>
        <div className="flex gap-2">
          <div>
            <input 
              type="file" 
              accept=".json" 
              id="import-quiz-json" 
              className="hidden" 
              onChange={handleImportJson} 
            />
            <Button variant="outline" onClick={() => document.getElementById('import-quiz-json')?.click()}>
              <Upload className="w-4 h-4 mr-2" />
              Import JSON
            </Button>
          </div>
          <Button onClick={() => navigate('/admin/quizzes/new')}>
            <Plus className="w-4 h-4 mr-2" />
            ThĂªm bĂ i kiá»ƒm tra
          </Button>
        </div>
      </div>

      {/* FILTER TOOLBAR */}
      <div className="bg-white p-4 rounded-xl border border-gray-200 shadow-sm mb-6 flex flex-wrap items-center gap-4">
        {/* SEARCH */}
        <div className="relative flex-1 min-w-[240px]">
          <Search className="w-4 h-4 absolute left-3 top-1/2 -translate-y-1/2 text-gray-400" />
          <input
            type="text"
            placeholder="TĂ¬m kiáº¿m theo mĂ£ quiz, tiĂªu Ä‘á»..."
            value={searchQuery}
            onChange={(e) => {
              setSearchQuery(e.target.value);
              setPage(0);
            }}
            className="w-full pl-9 pr-4 py-2 border border-gray-300 rounded-lg text-sm focus:outline-none focus:ring-2 focus:ring-[var(--brand)]"
          />
        </div>

        {/* LEVEL FILTER */}
        <div className="flex items-center gap-2">
          <Filter className="w-4 h-4 text-gray-500" />
          <span className="text-sm font-medium text-gray-700">TrĂ¬nh Ä‘á»™:</span>
          <select
            value={selectedLevelId}
            onChange={(e) => {
              setSelectedLevelId(e.target.value);
              setPage(0);
            }}
            className="border border-gray-300 rounded-lg px-3 py-2 text-sm bg-white focus:outline-none focus:ring-2 focus:ring-[var(--brand)] font-medium"
          >
            <option value="ALL">Táº¥t cáº£ TrĂ¬nh Ä‘á»™ (Levels)</option>
            {levelsData?.map((lvl: any) => (
              <option key={lvl.id} value={lvl.id}>
                {lvl.name}
              </option>
            ))}
          </select>
        </div>

        {/* DIFFICULTY FILTER */}
        <div className="flex items-center gap-2">
          <span className="text-sm font-medium text-gray-700">Äá»™ khĂ³:</span>
          <select
            value={selectedDifficulty}
            onChange={(e) => {
              setSelectedDifficulty(e.target.value);
              setPage(0);
            }}
            className="border border-gray-300 rounded-lg px-3 py-2 text-sm bg-white focus:outline-none focus:ring-2 focus:ring-[var(--brand)] font-medium"
          >
            <option value="ALL">Táº¥t cáº£ Má»©c Ä‘á»™</option>
            <option value="EASY">đŸŸ¢ Dá»„ (5 cĂ¢u)</option>
            <option value="MEDIUM">đŸŸ¡ Vá»ªA (10 cĂ¢u)</option>
            <option value="HARD">đŸ”´ KHĂ“ (15 cĂ¢u)</option>
          </select>
        </div>

        {/* PAGE SIZE */}
        <div className="flex items-center gap-2">
          <span className="text-sm font-medium text-gray-700">Hiá»ƒn thá»‹:</span>
          <select
            value={pageSize}
            onChange={(e) => {
              setPageSize(Number(e.target.value));
              setPage(0);
            }}
            className="border border-gray-300 rounded-lg px-3 py-2 text-sm bg-white focus:outline-none focus:ring-2 focus:ring-[var(--brand)] font-medium"
          >
            <option value={20}>20 / trang</option>
            <option value={50}>50 / trang</option>
            <option value={100}>100 / trang</option>
          </select>
        </div>
      </div>

      {/* TABLE */}
      <div className="border border-gray-200 rounded-xl bg-white overflow-hidden shadow-sm">
        <div className="overflow-x-auto">
          <table className="w-full text-sm text-left">
            <thead className="bg-gray-50 text-gray-700 font-semibold border-b border-gray-200">
              <tr>
                <th className="px-4 py-3.5">MĂ£ Quiz</th>
                <th className="px-4 py-3.5">TiĂªu Ä‘á»</th>
                <th className="px-4 py-3.5">PhĂ¢n loáº¡i</th>
                <th className="px-4 py-3.5">Má»©c Ä‘á»™</th>
                <th className="px-4 py-3.5">Sá»‘ cĂ¢u</th>
                <th className="px-4 py-3.5">Äáº¡t</th>
                <th className="px-4 py-3.5">TrĂ¬nh Ä‘á»™ (Level)</th>
                <th className="px-4 py-3.5">Bá»™ tháº» (Deck)</th>
                <th className="px-4 py-3.5">Dạng bài</th>
                <th className="px-4 py-3.5">Tráº¡ng thĂ¡i</th>
                <th className="px-4 py-3.5 text-right">HĂ nh Ä‘á»™ng</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-200">
              {isLoading ? (
                <tr><td colSpan={10} className="px-4 py-12 text-center text-gray-500 font-medium">Äang táº£i dá»¯ liá»‡u bĂ i kiá»ƒm tra...</td></tr>
              ) : pageData?.content?.length === 0 ? (
                <tr><td colSpan={10} className="px-4 py-12 text-center text-gray-500 font-medium">KhĂ´ng tĂ¬m tháº¥y bĂ i kiá»ƒm tra nĂ o phĂ¹ há»£p vá»›i bá»™ lá»c.</td></tr>
              ) : pageData?.content?.map((quiz) => {
                const levelObj = levelsData?.find((l: any) => l.id === quiz.levelId);
                const isEasy = quiz.difficulty === 'EASY' || quiz.quizCode?.includes('EASY') || quiz.quizCode?.includes('QUICK');
                const isMedium = quiz.difficulty === 'MEDIUM' || quiz.quizCode?.includes('MEDIUM') || quiz.quizCode?.includes('STD');
                const isHard = quiz.difficulty === 'HARD' || quiz.quizCode?.includes('HARD') || quiz.quizCode?.includes('CHALLENGE');

                return (
                  <tr key={quiz.id} className="hover:bg-gray-50/80 transition-colors">
                    <td className="px-4 py-3 font-sans text-xs text-gray-900 font-semibold">{quiz.quizCode}</td>
                    <td className="px-4 py-3 text-gray-900 font-medium">
                      {quiz.title}
                      {quiz.deactivatedReason === 'NO_QUESTIONS' && <div className="mt-1 text-xs font-semibold text-amber-700">ChÆ°a cĂ³ cĂ¢u há»i, Ä‘ang áº©n vá»›i há»c viĂªn</div>}
                    </td>
                    <td className="px-4 py-3">
                      <span className="font-semibold text-xs px-2.5 py-1 rounded-md bg-[var(--brand-50)] text-[var(--brand-700)] border border-[var(--border)]">
                        {QUIZ_CATEGORY_MAP[quiz.quizCategory ?? ''] || quiz.quizCategory}
                      </span>
                    </td>
                    <td className="px-4 py-3">
                      {isEasy && <span className="font-bold text-xs px-2.5 py-1 rounded-md bg-emerald-100 text-emerald-800 border border-emerald-300">đŸŸ¢ Dá»„</span>}
                      {isMedium && <span className="font-bold text-xs px-2.5 py-1 rounded-md bg-amber-100 text-amber-800 border border-amber-300">đŸŸ¡ Vá»ªA</span>}
                      {isHard && <span className="font-bold text-xs px-2.5 py-1 rounded-md bg-rose-100 text-rose-800 border border-rose-300">đŸ”´ KHĂ“</span>}
                      {!isEasy && !isMedium && !isHard && <span className="text-gray-400 text-xs">--</span>}
                    </td>
                    <td className="px-4 py-3 font-bold text-xs text-gray-700">{quiz.totalQuestions || 0} cĂ¢u</td>
                    <td className="px-4 py-3 font-bold text-xs text-emerald-700">
                      {quiz.passScore != null ? `${Math.round(Number(quiz.passScore))}%` : '70%'}
                    </td>
                    <td className="px-4 py-3 text-gray-900 font-medium">
                      {levelObj ? (
                        <span className="font-bold text-xs px-2.5 py-1 rounded-md bg-emerald-50 text-emerald-700 border border-emerald-200">
                          {levelObj.name}
                        </span>
                      ) : (
                        <span className="text-gray-400 text-xs">ChÆ°a gĂ¡n</span>
                      )}
                    </td>
                    <td className="px-4 py-3 text-gray-800 text-xs font-medium">
                      {decks.find((deck) => deck.id === quiz.deckId)?.title || (quiz.deckId ? `Deck #${quiz.deckId}` : '--')}
                    </td>
                    <td className="px-4 py-3 text-xs font-semibold">{quiz.format || 'STANDARD'}{quiz.isSystemGenerated ? ' · Tự sinh' : ''}</td>
                    <td className="px-4 py-3">
                      <span className={`inline-flex items-center px-2 py-0.5 rounded-full text-xs font-semibold ${
                        quiz.isActive ? 'bg-green-100 text-green-800 border border-green-300' : 'bg-gray-200 text-gray-800 border border-gray-300'
                      }`}>
                        {quiz.isActive ? 'Hoáº¡t Ä‘á»™ng' : 'Ngá»«ng hoáº¡t Ä‘á»™ng'}
                      </span>
                    </td>
                    <td className="px-4 py-3">
                      <div className="flex items-center justify-end gap-1">
                        {quiz.deckId && <Button variant="outline" size="sm" onClick={() => navigate(`/decks/${quiz.deckId}`)} title="Xem như học viên">Xem như học viên</Button>}
                        <Button variant="ghost" size="icon" onClick={() => navigate(`/admin/quizzes/${quiz.id}/edit`)} title="Chá»‰nh sá»­a">
                          {quiz.deactivatedReason === 'NO_QUESTIONS' ? <span className="px-2 text-xs font-bold">Thêm câu hỏi</span> : <Edit2 className="w-4 h-4" />}
                        </Button>
                        <Button 
                          variant="ghost" 
                          size="icon" 
                          className="text-red-600 hover:text-red-700 hover:bg-red-50"
                          title="XĂ³a"
                          onClick={() => {
                            AntdModal.confirm({
                              title: 'XĂ¡c nháº­n xĂ³a',
                              content: 'HĂ nh Ä‘á»™ng nĂ y khĂ´ng thá»ƒ hoĂ n tĂ¡c. Báº¡n cĂ³ cháº¯c cháº¯n muá»‘n xĂ³a bĂ i kiá»ƒm tra vĂ  táº¥t cáº£ cĂ¢u há»i bĂªn trong?',
                              okText: 'XĂ³a',
                              okType: 'danger',
                              cancelText: 'Há»§y',
                              onOk: () => deleteMutation.mutate(quiz.id),
                            });
                          }}
                        >
                          <Trash2 className="w-4 h-4" />
                        </Button>
                      </div>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>

        {/* PAGINATION FOOTER */}
        <div className="px-6 py-4 border-t border-gray-200 bg-gray-50 flex flex-col sm:flex-row justify-between items-center gap-4">
          <div className="text-sm text-gray-600 font-medium">
            Hiá»ƒn thá»‹ <span className="font-bold text-gray-900">{totalElements > 0 ? page * pageSize + 1 : 0}</span> Ä‘áº¿n <span className="font-bold text-gray-900">{Math.min((page + 1) * pageSize, totalElements)}</span> trong tá»•ng sá»‘ <span className="font-bold text-gray-900">{totalElements}</span> BĂ i kiá»ƒm tra
          </div>
          <div className="flex items-center gap-2">
            <Button
              variant="outline"
              size="sm"
              disabled={page === 0}
              onClick={() => setPage((prev) => Math.max(0, prev - 1))}
            >
              Trang trÆ°á»›c
            </Button>
            <span className="text-sm font-semibold text-gray-700 px-3">
              Trang {page + 1} / {totalPages}
            </span>
            <Button
              variant="outline"
              size="sm"
              disabled={page >= totalPages - 1}
              onClick={() => setPage((prev) => Math.min(totalPages - 1, prev + 1))}
            >
              Trang sau
            </Button>
          </div>
        </div>
      </div>
    </div>
  );
}

