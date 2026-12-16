import { useQuery } from '@tanstack/react-query';
import { Button, Card, Skeleton, Tag } from 'antd';
import { LockOutlined, CheckCircleOutlined } from '@ant-design/icons';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { quizzesApi } from '../api/quizzes.api';
import { useAuth } from '../../../shared/providers/AuthProvider';

type QuizCard = { id: number; title: string; quizCode?: string; totalQuestions?: number; isLocked?: boolean; attemptStatus?: string; lockReason?: string; passScore?: number; format?: string };
const GROUPS = [
  { key: 'placement', category: 'PLACEMENT', title: 'Bài kiểm tra đầu vào' },
  { key: 'levelUp', category: 'LEVEL_UP', title: 'Bài kiểm tra lên cấp' },
  { key: 'finalLevel', category: 'FINAL_LEVEL', title: 'Bài thi kết thúc cấp độ' },
  { key: 'deckTests', category: 'DECK_TEST', title: 'Bài thi theo bộ thẻ' },
] as const;

export function QuizzesPage() {
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const { user } = useAuth();
  const selectedCategory = params.get('category');
  const { data, isLoading, isError } = useQuery({
    queryKey: ['quiz-roadmap'], queryFn: quizzesApi.getRoadmap, staleTime: 30_000,
  });
  const roadmap = data?.data;
  const normalizedCategory = selectedCategory === 'FINAL' ? 'FINAL_LEVEL' : selectedCategory;
  const groups = GROUPS.filter(group => !normalizedCategory || group.category === normalizedCategory)
    .map(group => ({ ...group, items: (roadmap?.[group.key] || []) as QuizCard[] }));

  return <main className="mx-auto min-h-screen max-w-7xl bg-[#F4F3EE] p-4 md:p-8">
    <header className="mb-7 rounded-[var(--radius-card)] border-4 border-[var(--border)] bg-white p-6 shadow-[var(--shadow-md)]">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div><h1 className="text-3xl font-black text-[#2B1B0E] md:text-4xl">Lộ trình &amp; bài thi</h1>
          <p className="mt-2 text-base font-medium text-gray-600">Trình độ hiện tại: {roadmap?.currentLevel || user?.currentLevel?.name || 'Chưa xác định'}{roadmap?.nextLevel ? ` · Mục tiêu tiếp theo: ${roadmap.nextLevel}` : ''}</p>
          <p className="mt-2 text-sm font-semibold text-gray-600">Điều kiện lên cấp: {roadmap?.completedDecks ?? 0}/{roadmap?.requiredCompletedDecks ?? 0} bộ thẻ · {roadmap?.currentXp ?? user?.xpTotal ?? 0}/{roadmap?.requiredXp ?? 0} XP</p></div>
        <Button onClick={() => navigate('/my-quiz-attempts')} className="h-11 min-h-11 font-bold">Lịch sử bài thi</Button>
      </div>
    </header>
    {isError && <div role="alert" className="mb-5 rounded-xl bg-red-50 p-4 text-base text-red-700">Không tải được lộ trình bài thi.</div>}
    {isLoading ? <div className="grid gap-4 md:grid-cols-2">{[1,2,3,4].map(i => <Card key={i}><Skeleton active /></Card>)}</div> : <div className="space-y-8">
      {groups.map(group => <section key={group.key} aria-label={group.title}>
        <h2 className="mb-4 text-2xl font-black text-[#2B1B0E]">{group.title} <span className="text-base font-semibold text-gray-500">({group.items.length})</span></h2>
        {group.items.length === 0 ? <p className="rounded-xl bg-white p-5 text-base text-gray-600">Hiện chưa có bài thi trong mục này.</p> :
          <div className="grid gap-4 md:grid-cols-2 xl:grid-cols-3">{group.items.map((quiz, index) => {
            const locked = quiz.isLocked === true || quiz.attemptStatus === 'LOCKED';
            const label = group.category === 'FINAL_LEVEL' ? `Đề ${index + 1}` : group.category === 'LEVEL_UP' ? `Bài ${index + 1}` : quiz.title;
            return <Card key={quiz.id} className="rounded-[var(--radius-card)] border-2 border-[var(--border)]" title={<span className="font-black">{label}</span>}>
              <p className="min-h-12 text-base font-semibold text-gray-700">{quiz.title}</p>
              <div className="mt-3 flex flex-wrap gap-2"><Tag>{quiz.totalQuestions ?? 0} câu/thẻ</Tag>{quiz.passScore != null && <Tag>Điểm đạt: {quiz.passScore}</Tag>}{quiz.format && <Tag>{quiz.format}</Tag>}</div>
              {locked && <p className="mt-3 flex items-start gap-2 text-base text-gray-600"><LockOutlined className="mt-1" />{quiz.lockReason || 'Bài thi đang khóa.'}</p>}
              {!locked && quiz.attemptStatus === 'COMPLETED' && <p className="mt-3 text-base text-green-700"><CheckCircleOutlined /> Đã hoàn thành</p>}
              <Button type="primary" disabled={locked} className="mt-5 h-12 min-h-12 w-full rounded-full text-base font-bold" onClick={() => navigate(`/quiz/${quiz.id}/start`)}>{locked ? 'Đang khóa' : 'Bắt đầu'}</Button>
            </Card>;
          })}</div>}
      </section>)}
    </div>}
  </main>;
}
