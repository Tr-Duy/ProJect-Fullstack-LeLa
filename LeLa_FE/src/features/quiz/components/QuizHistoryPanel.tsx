import { useState } from 'react';
import { Button, Drawer, Skeleton, Table, Tag } from 'antd';
import { useQuery } from '@tanstack/react-query';
import { useNavigate } from 'react-router-dom';
import { quizAttemptsApi } from '../api/quiz-attempts.api';

export function QuizHistoryPanel({ deckId }: { deckId?: number }) {
  const [open, setOpen] = useState(false);
  const navigate = useNavigate();
  const { data, isLoading } = useQuery({
    queryKey: ['my-quiz-attempts', { deckId }],
    queryFn: () => quizAttemptsApi.getMyAttempts({ deckId, size: 50, sort: 'startedAt,desc' }),
    enabled: open,
  });
  const rows = data?.data?.content || [];
  return <>
    <Button className="h-11 min-h-11 font-semibold" onClick={() => setOpen(true)}>Lịch sử lượt làm</Button>
    <Drawer title="Lịch sử bài thi" open={open} onClose={() => setOpen(false)} width={620}>
      {isLoading ? <Skeleton active /> : <Table size="small" rowKey="publicId" dataSource={rows} pagination={{ pageSize: 10 }} columns={[
        { title: 'Bài thi', dataIndex: 'quizTitle', render: (title: string, row: any) => title || `Quiz #${row.quizId}` },
        { title: 'Ngày', dataIndex: 'startedAt', render: (date: string) => date ? new Date(date).toLocaleDateString('vi-VN') : '—' },
        { title: 'Điểm', dataIndex: 'scorePercent', render: (score: number) => `${Math.round(Number(score || 0))}%` },
        { title: 'Trạng thái', dataIndex: 'passed', render: (passed: boolean) => <Tag color={passed ? 'green' : 'default'}>{passed ? 'Đạt' : 'Chưa đạt'}</Tag> },
        { title: '', render: (_: unknown, row: any) => <Button size="small" onClick={() => { setOpen(false); navigate(`/quiz-attempts/${row.publicId}/result`, { state: { quizId: row.quizId, review: true } }); }}>Xem lại</Button> },
      ]} locale={{ emptyText: 'Chưa có lượt làm bài.' }} />}
    </Drawer>
  </>;
}
