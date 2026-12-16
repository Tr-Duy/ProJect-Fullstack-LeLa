import { useState } from 'react';
import { Select, Spin } from 'antd';
import { useDeckOptions } from '../hooks/useDeckOptions';

const STATUS_LABELS: Record<string, string> = {
  DRAFT: 'Bản nháp',
  PENDING_REVIEW: 'Chờ duyệt',
  PUBLISHED: 'Đã xuất bản',
  REJECTED: 'Bị từ chối',
  ARCHIVED: 'Đã lưu trữ',
};

type DeckSelectProps = {
  value?: number;
  onChange?: (value?: number) => void;
  disabled?: boolean;
  placeholder?: string;
};

export function DeckSelect({ value, onChange, disabled, placeholder = 'Chọn bộ thẻ' }: DeckSelectProps) {
  const [search, setSearch] = useState('');
  const decksQuery = useDeckOptions(search);
  const options = decksQuery.decks.map(deck => ({
    value: deck.id,
    label: `${deck.title} (ID: ${deck.id}) · ${STATUS_LABELS[String(deck.status)] ?? deck.status}`,
  }));

  return (
    <Select<number>
      showSearch
      allowClear
      value={value}
      disabled={disabled}
      placeholder={placeholder}
      loading={decksQuery.isLoading}
      filterOption={false}
      onSearch={setSearch}
      onChange={next => onChange?.(next)}
      onPopupScroll={event => {
        const target = event.currentTarget;
        if (target.scrollTop + target.clientHeight >= target.scrollHeight - 24 && decksQuery.hasNextPage && !decksQuery.isFetchingNextPage) {
          void decksQuery.fetchNextPage();
        }
      }}
      notFoundContent={decksQuery.isLoading ? <Spin size="small" /> : 'Không tìm thấy bộ thẻ'}
      options={options}
      optionFilterProp="label"
      className="w-full"
    />
  );
}
