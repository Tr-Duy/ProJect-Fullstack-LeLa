import unittest
from unittest.mock import MagicMock
import sys
import os
import sqlite3

# Thêm đường dẫn gốc của repository để import trực tiếp từ scripts
sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), '..')))
from scripts.apply_card_meaning_drafts import sync_deck_total_cards


class TestApplyCardMeaningDrafts(unittest.TestCase):

    def test_sync_empty_deck_ids(self):
        mock_cur = MagicMock()
        result = sync_deck_total_cards(mock_cur, [])
        self.assertEqual(result, 0)
        mock_cur.execute.assert_not_called()

    def test_sync_calls_correct_query_for_each_deck(self):
        mock_cur = MagicMock()
        # Truyền danh sách có deck trùng lặp để kiểm tra tính năng loại trừ trùng (set/dedup)
        deck_ids = [8, 9, 10, 8, 9]
        result = sync_deck_total_cards(mock_cur, deck_ids)

        # Mong đợi cập nhật đúng 3 bộ (8, 9, 10)
        self.assertEqual(result, 3)
        self.assertEqual(mock_cur.execute.call_count, 3)

        # Kiểm tra từng lệnh gọi query và tham số
        expected_deck_ids = [8, 9, 10]
        for idx, did in enumerate(expected_deck_ids):
            call_args = mock_cur.execute.call_args_list[idx]
            query, params = call_args[0]
            self.assertIn("UPDATE `decks`", query)
            self.assertIn("SET `total_cards` =", query)
            self.assertIn("SELECT COUNT(*) FROM `flashcards`", query)
            self.assertIn("`flashcards`.`deck_id` = `decks`.`id`", query)
            self.assertIn("`flashcards`.`is_active` = 1", query)
            self.assertIn("`flashcards`.`deleted_at` IS NULL", query)
            self.assertIn("WHERE `decks`.`id` = %s", query)
            self.assertEqual(params, (did,))

    def test_sync_with_custom_tables(self):
        mock_cur = MagicMock()
        result = sync_deck_total_cards(
            mock_cur,
            [42],
            flashcards_table='custom_cards_table',
            decks_table='custom_decks_table'
        )
        self.assertEqual(result, 1)
        query, params = mock_cur.execute.call_args[0]
        self.assertIn("UPDATE `custom_decks_table`", query)
        self.assertIn("FROM `custom_cards_table`", query)
        self.assertEqual(params, (42,))

    def test_sync_isolated_sqlite_execution(self):
        """Kiểm thử tính toán thực tế trên cơ sở dữ liệu cô lập in-memory SQLite"""
        conn = sqlite3.connect(':memory:')
        cur = conn.cursor()

        cur.execute('''
        CREATE TABLE decks (
            id INTEGER PRIMARY KEY,
            title TEXT,
            total_cards INTEGER DEFAULT 0
        )
        ''')
        cur.execute('''
        CREATE TABLE flashcards (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            deck_id INTEGER,
            front_text TEXT,
            back_text TEXT,
            is_active INTEGER DEFAULT 1,
            deleted_at TEXT
        )
        ''')

        # Khởi tạo bộ 11 với total_cards = 5 (sai lệch so với thực tế 0 thẻ)
        cur.execute("INSERT INTO decks (id, title, total_cards) VALUES (11, 'Weather', 5)")
        # Khởi tạo bộ 12 với total_cards = 0
        cur.execute("INSERT INTO decks (id, title, total_cards) VALUES (12, 'Body', 0)")

        # Chèn thẻ vào bộ 11: 3 thẻ hoạt động, 1 thẻ bị xóa (deleted_at), 1 thẻ không hoạt động (is_active=0)
        cur.execute("INSERT INTO flashcards (deck_id, front_text, back_text, is_active, deleted_at) VALUES (11, 'rain', 'Mưa', 1, NULL)")
        cur.execute("INSERT INTO flashcards (deck_id, front_text, back_text, is_active, deleted_at) VALUES (11, 'snow', 'Tuyết', 1, NULL)")
        cur.execute("INSERT INTO flashcards (deck_id, front_text, back_text, is_active, deleted_at) VALUES (11, 'wind', 'Gió', 1, NULL)")
        cur.execute("INSERT INTO flashcards (deck_id, front_text, back_text, is_active, deleted_at) VALUES (11, 'fog', 'Sương mù', 0, NULL)")
        cur.execute("INSERT INTO flashcards (deck_id, front_text, back_text, is_active, deleted_at) VALUES (11, 'storm', 'Bão', 1, '2026-11-19 00:00:00')")

        # Chèn 2 thẻ hoạt động vào bộ 12
        cur.execute("INSERT INTO flashcards (deck_id, front_text, back_text, is_active, deleted_at) VALUES (12, 'head', 'Đầu', 1, NULL)")
        cur.execute("INSERT INTO flashcards (deck_id, front_text, back_text, is_active, deleted_at) VALUES (12, 'eye', 'Mắt', 1, NULL)")

        # Tạo cursor wrapper để adapter %s sang ? cho SQLite
        class SqliteAdapterCursor:
            def __init__(self, raw_cur):
                self.raw_cur = raw_cur

            def execute(self, query, params=None):
                sqlite_query = query.replace('%s', '?')
                return self.raw_cur.execute(sqlite_query, params or ())

        adapter_cur = SqliteAdapterCursor(cur)

        # Gọi trực tiếp hàm sync_deck_total_cards của script
        updated = sync_deck_total_cards(adapter_cur, [11, 12])
        self.assertEqual(updated, 2)
        conn.commit()

        # Kiểm tra kết quả sau khi đồng bộ
        cur.execute("SELECT total_cards FROM decks WHERE id = 11")
        total_11 = cur.fetchone()[0]
        # Bộ 11 có 3 thẻ hợp lệ (bỏ qua thẻ is_active=0 và deleted_at IS NOT NULL)
        self.assertEqual(total_11, 3)

        cur.execute("SELECT total_cards FROM decks WHERE id = 12")
        total_12 = cur.fetchone()[0]
        self.assertEqual(total_12, 2)

        conn.close()


if __name__ == '__main__':
    unittest.main()
